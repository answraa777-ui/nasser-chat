import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { WebSocket } from 'ws';
import { createChatServer } from '../src/server.js';

function createTempDir() {
  return fs.mkdtempSync(path.join(os.tmpdir(), 'nasser-chat-test-'));
}

async function startServer(dataDir = createTempDir()) {
  const instance = createChatServer({ dataDir });
  await new Promise((resolve) => instance.server.listen(0, '127.0.0.1', resolve));
  const { port } = instance.server.address();
  return { instance, dataDir, baseUrl: `http://127.0.0.1:${port}` };
}

async function stopServer({ instance, dataDir }) {
  await instance.close();
  fs.rmSync(dataDir, { recursive: true, force: true });
}

async function api(baseUrl, method, route, { token, body } = {}) {
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(`${baseUrl}${route}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  return { status: res.status, body: await res.json() };
}

function register(baseUrl, fields) {
  return api(baseUrl, 'POST', '/api/auth/register', {
    body: { pin: '1234', ...fields },
  });
}

function connectWs(baseUrl, token) {
  const wsUrl = baseUrl.replace('http://', 'ws://') + `/ws?token=${token}`;
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(wsUrl);
    ws.once('message', (data) => {
      const parsed = JSON.parse(data.toString('utf8'));
      if (parsed.type === 'connected') resolve(ws);
      else reject(new Error('Unexpected initial WS payload'));
    });
    ws.once('error', reject);
  });
}

function waitForEvent(ws, type) {
  return new Promise((resolve) => {
    const handler = (raw) => {
      const msg = JSON.parse(raw.toString('utf8'));
      if (msg.type === type) {
        ws.off('message', handler);
        resolve(msg);
      }
    };
    ws.on('message', handler);
  });
}

test('messaging, privacy, status and call signaling flow', async (t) => {
  const server = await startServer();
  const { baseUrl } = server;
  t.after(() => stopServer(server));

  // 1. Health check
  const health = await api(baseUrl, 'GET', '/health');
  assert.equal(health.status, 200);
  assert.equal(health.body.app, 'دردشة ناصر');

  // 2. Register Nasser and Ahmed with phone, username and PIN
  const regNasser = await register(baseUrl, {
    phone: '+218911111111',
    name: 'ناصر',
    username: '@Nasser_Chat',
    about: 'مؤسس التطبيق',
  });
  assert.equal(regNasser.status, 201);
  const nasser = regNasser.body;
  assert.equal(nasser.user.username, 'nasser_chat');

  const regAhmed = await register(baseUrl, {
    phone: '+218922222222',
    name: 'أحمد',
    username: 'ahmed_ali',
  });
  assert.equal(regAhmed.status, 201);
  const ahmed = regAhmed.body;

  // 3. Create direct chat
  const chatRes = await api(baseUrl, 'POST', '/api/chats/direct', {
    token: nasser.token,
    body: { userId: ahmed.user.id },
  });
  assert.equal(chatRes.status, 201);
  const { chat } = chatRes.body;
  assert.equal(chat.name, 'أحمد');

  // 4. Connect WebSockets
  const wsNasser = await connectWs(baseUrl, nasser.token);
  const wsAhmed = await connectWs(baseUrl, ahmed.token);
  t.after(() => {
    wsNasser.close();
    wsAhmed.close();
  });

  // 5. Real-time message delivery + ack + read receipt
  const ahmedGetsMsg = waitForEvent(wsAhmed, 'message:new');
  const nasserGetsAck = waitForEvent(wsNasser, 'message:ack');
  wsNasser.send(
    JSON.stringify({
      type: 'message:send',
      chatId: chat.id,
      clientMessageId: 'local-1',
      messageType: 'TEXT',
      text: 'السلام عليكم يا أحمد!',
    })
  );

  const [incoming, ack] = await Promise.all([ahmedGetsMsg, nasserGetsAck]);
  assert.equal(incoming.message.text, 'السلام عليكم يا أحمد!');
  assert.equal(ack.message.status, 'DELIVERED');

  const nasserGetsRead = waitForEvent(wsNasser, 'message:status');
  wsAhmed.send(JSON.stringify({ type: 'message:read', chatId: chat.id }));
  const readEvent = await nasserGetsRead;
  assert.equal(readEvent.status, 'READ');
  assert.ok(readEvent.messageIds.includes(incoming.message.id));

  // 6. Privacy: hideLastSeen hides lastSeen from other users
  await api(baseUrl, 'PUT', '/api/users/me', {
    token: ahmed.token,
    body: { hideLastSeen: 'nobody' },
  });
  const usersRes = await api(baseUrl, 'GET', '/api/users?q=أحمد', { token: nasser.token });
  const ahmedView = usersRes.body.users.find((u) => u.id === ahmed.user.id);
  assert.equal(ahmedView.lastSeen, null);
  assert.equal(ahmedView.online, false);

  // 7. Status story
  const statusRes = await api(baseUrl, 'POST', '/api/statuses', {
    token: nasser.token,
    body: { type: 'TEXT', text: 'أهلاً بكم في دردشة ناصر', backgroundColor: '#6D28D9' },
  });
  assert.equal(statusRes.status, 201);
  const statusesRes = await api(baseUrl, 'GET', '/api/statuses', { token: ahmed.token });
  assert.equal(statusesRes.body.statuses.length, 1);
  assert.equal(statusesRes.body.statuses[0].text, 'أهلاً بكم في دردشة ناصر');

  // 8. Call signaling
  const ahmedIncomingCall = waitForEvent(wsAhmed, 'call:incoming');
  wsNasser.send(
    JSON.stringify({
      type: 'call:invite',
      callId: 'call-99',
      targetUserId: ahmed.user.id,
      callType: 'VIDEO',
    })
  );
  const callData = await ahmedIncomingCall;
  assert.equal(callData.callType, 'VIDEO');
  assert.equal(callData.callerName, 'ناصر');
});

test('registration checks phone, username and PIN and rejects duplicates', async (t) => {
  const server = await startServer();
  t.after(() => stopServer(server));
  const { baseUrl } = server;

  const badPhone = await register(baseUrl, { phone: '0912345678', name: 'سالم', username: 'salem' });
  assert.equal(badPhone.status, 400);
  assert.equal(badPhone.body.code, 'INVALID_PHONE');

  const missingUsername = await register(baseUrl, { phone: '+218930000001', name: 'سالم' });
  assert.equal(missingUsername.status, 400);
  assert.equal(missingUsername.body.code, 'INVALID_USERNAME');

  const reserved = await register(baseUrl, { phone: '+218930000001', name: 'سالم', username: 'admin' });
  assert.equal(reserved.status, 400);
  assert.equal(reserved.body.code, 'RESERVED_USERNAME');

  const shortPin = await register(baseUrl, {
    phone: '+218930000001',
    name: 'سالم',
    username: 'salem',
    pin: '12',
  });
  assert.equal(shortPin.status, 400);
  assert.equal(shortPin.body.code, 'INVALID_PIN');

  const missingName = await register(baseUrl, { phone: '+218930000001', username: 'salem' });
  assert.equal(missingName.status, 400);
  assert.equal(missingName.body.code, 'NAME_REQUIRED');

  const first = await register(baseUrl, { phone: '+218930000001', name: 'سالم', username: 'salem' });
  assert.equal(first.status, 201);

  // The same person written differently is still the same phone number
  const samePhone = await register(baseUrl, {
    phone: '00218 93 000 0001',
    name: 'سالم مرة أخرى',
    username: 'salem2',
  });
  assert.equal(samePhone.status, 409);
  assert.equal(samePhone.body.code, 'PHONE_TAKEN');

  // Usernames are case-insensitive
  const sameUsername = await register(baseUrl, {
    phone: '+218930000002',
    name: 'سالم ثان',
    username: 'SALEM',
  });
  assert.equal(sameUsername.status, 409);
  assert.equal(sameUsername.body.code, 'USERNAME_TAKEN');
});

test('username availability and search by username, name or phone', async (t) => {
  const server = await startServer();
  t.after(() => stopServer(server));
  const { baseUrl } = server;

  const before = await api(baseUrl, 'GET', '/api/auth/check-username?username=ahmed_ali');
  assert.equal(before.body.available, true);

  const ahmed = (
    await register(baseUrl, { phone: '+218922222222', name: 'أحمد علي', username: 'ahmed_ali' })
  ).body;
  const nasser = (
    await register(baseUrl, { phone: '+218911111111', name: 'ناصر', username: 'nasser_dev' })
  ).body;

  const taken = await api(baseUrl, 'GET', '/api/auth/check-username?username=@AHMED_ALI');
  assert.equal(taken.body.available, false);

  const invalid = await api(baseUrl, 'GET', '/api/auth/check-username?username=a%20b');
  assert.equal(invalid.body.available, false);
  assert.ok(invalid.body.reason.length > 0);

  // An empty search returns nothing instead of the whole directory
  const empty = await api(baseUrl, 'GET', '/api/users?q=', { token: nasser.token });
  assert.deepEqual(empty.body.users, []);

  const byUsername = await api(baseUrl, 'GET', '/api/users?q=@ahmed', { token: nasser.token });
  assert.deepEqual(byUsername.body.users.map((u) => u.id), [ahmed.user.id]);
  assert.equal(byUsername.body.users[0].username, 'ahmed_ali');

  const byName = await api(baseUrl, 'GET', '/api/users?q=ناصر', { token: ahmed.token });
  assert.deepEqual(byName.body.users.map((u) => u.id), [nasser.user.id]);

  // Phone numbers match only as a complete number: a partial number finds nobody
  const partialPhone = await api(baseUrl, 'GET', '/api/users?q=%2B21892', { token: nasser.token });
  assert.deepEqual(partialPhone.body.users, []);

  const byPhone = await api(baseUrl, 'GET', '/api/users?q=%2B218%20922%20222%20222', { token: nasser.token });
  assert.deepEqual(byPhone.body.users.map((u) => u.id), [ahmed.user.id]);

  const byPlainPhone = await api(baseUrl, 'GET', '/api/users?q=218922222222', { token: nasser.token });
  assert.deepEqual(byPlainPhone.body.users.map((u) => u.id), [ahmed.user.id]);
});

test('login needs the PIN and pauses after repeated wrong guesses', async (t) => {
  const server = await startServer();
  t.after(() => stopServer(server));
  const { baseUrl } = server;

  await register(baseUrl, {
    phone: '+218911111111',
    name: 'ناصر',
    username: 'nasser_dev',
    pin: '4821',
  });

  const unknown = await api(baseUrl, 'POST', '/api/auth/login', {
    body: { phone: '+218900000000', pin: '4821' },
  });
  assert.equal(unknown.status, 404);

  const wrong = await api(baseUrl, 'POST', '/api/auth/login', {
    body: { phone: '+218911111111', pin: '0000' },
  });
  assert.equal(wrong.status, 401);
  assert.equal(wrong.body.code, 'WRONG_PIN');

  const ok = await api(baseUrl, 'POST', '/api/auth/login', {
    body: { phone: '+218 911 111 111', pin: '4821' },
  });
  assert.equal(ok.status, 200);
  assert.equal(ok.body.user.username, 'nasser_dev');

  // A successful login clears the counter, so five wrong guesses in a row pause the account
  for (let i = 0; i < 5; i += 1) {
    const res = await api(baseUrl, 'POST', '/api/auth/login', {
      body: { phone: '+218911111111', pin: '1111' },
    });
    assert.equal(res.status, 401);
  }
  const paused = await api(baseUrl, 'POST', '/api/auth/login', {
    body: { phone: '+218911111111', pin: '4821' },
  });
  assert.equal(paused.status, 429);
  assert.equal(paused.body.code, 'TOO_MANY_ATTEMPTS');
});

test('users can change their username but not take someone else’s', async (t) => {
  const server = await startServer();
  t.after(() => stopServer(server));
  const { baseUrl } = server;

  const nasser = (
    await register(baseUrl, { phone: '+218911111111', name: 'ناصر', username: 'nasser_dev' })
  ).body;
  await register(baseUrl, { phone: '+218922222222', name: 'أحمد', username: 'ahmed_ali' });

  const renamed = await api(baseUrl, 'PUT', '/api/users/me', {
    token: nasser.token,
    body: { username: 'nasser_new' },
  });
  assert.equal(renamed.status, 200);
  assert.equal(renamed.body.user.username, 'nasser_new');

  const sameAsOwn = await api(baseUrl, 'PUT', '/api/users/me', {
    token: nasser.token,
    body: { username: 'NASSER_NEW' },
  });
  assert.equal(sameAsOwn.status, 200);

  const stolen = await api(baseUrl, 'PUT', '/api/users/me', {
    token: nasser.token,
    body: { username: 'ahmed_ali' },
  });
  assert.equal(stolen.status, 409);
  assert.equal(stolen.body.code, 'USERNAME_TAKEN');

  const invalid = await api(baseUrl, 'PUT', '/api/users/me', {
    token: nasser.token,
    body: { username: 'x' },
  });
  assert.equal(invalid.status, 400);

  const me = await api(baseUrl, 'GET', '/api/users/me', { token: nasser.token });
  assert.equal(me.body.user.username, 'nasser_new');
});

test('direct chats can be started by username or phone number', async (t) => {
  const server = await startServer();
  t.after(() => stopServer(server));
  const { baseUrl } = server;

  const nasser = (
    await register(baseUrl, { phone: '+218911111111', name: 'ناصر', username: 'nasser_dev' })
  ).body;
  await register(baseUrl, { phone: '+218922222222', name: 'أحمد', username: 'ahmed_ali' });

  const byUsername = await api(baseUrl, 'POST', '/api/chats/direct', {
    token: nasser.token,
    body: { username: '@ahmed_ali' },
  });
  assert.equal(byUsername.status, 201);
  assert.equal(byUsername.body.chat.name, 'أحمد');
  assert.equal(byUsername.body.chat.username, 'ahmed_ali');

  const byPhone = await api(baseUrl, 'POST', '/api/chats/direct', {
    token: nasser.token,
    body: { phone: '+218 92 222 2222' },
  });
  assert.equal(byPhone.status, 201);
  assert.equal(byPhone.body.chat.id, byUsername.body.chat.id);

  const missing = await api(baseUrl, 'POST', '/api/chats/direct', {
    token: nasser.token,
    body: { username: 'nobody_here' },
  });
  assert.equal(missing.status, 404);

  const self = await api(baseUrl, 'POST', '/api/chats/direct', {
    token: nasser.token,
    body: { userId: nasser.user.id },
  });
  assert.equal(self.status, 400);
});

test('accounts saved before usernames existed get one on startup', async (t) => {
  const dataDir = createTempDir();
  fs.writeFileSync(
    path.join(dataDir, 'db.json'),
    JSON.stringify({
      users: [
        {
          id: 'legacy-1',
          phone: '+218 91 000 0000',
          name: 'حساب قديم',
          about: '',
          avatarColor: '#7C3AED',
          pinHash: null,
          hideLastSeen: 'everyone',
          readReceiptsEnabled: true,
          lastSeen: 0,
          createdAt: 0,
        },
      ],
      tokens: {},
      chats: [],
      messages: [],
      statuses: [],
      calls: [],
    }),
    'utf8'
  );
  const server = await startServer(dataDir);
  t.after(() => stopServer(server));

  const login = await api(server.baseUrl, 'POST', '/api/auth/login', {
    body: { phone: '+218910000000' },
  });
  assert.equal(login.status, 200);
  assert.equal(login.body.user.phone, '+218910000000');
  assert.equal(login.body.user.username, 'user10000000');
});
