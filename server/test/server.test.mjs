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

test('Nasser Chat Server full messaging, privacy, status, and call signaling flow', async (t) => {
  const dataDir = createTempDir();
  const instance = createChatServer({ dataDir });
  await new Promise((resolve) => instance.server.listen(0, '127.0.0.1', resolve));
  const { port } = instance.server.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  t.after(async () => {
    await instance.close();
    fs.rmSync(dataDir, { recursive: true, force: true });
  });

  // 1. Health check
  const healthRes = await fetch(`${baseUrl}/health`);
  assert.equal(healthRes.status, 200);
  const health = await healthRes.json();
  assert.equal(health.app, 'دردشة ناصر');

  // 2. Register Nasser and Ahmed
  const regNasser = await fetch(`${baseUrl}/api/auth/register`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ phone: '+218911111111', name: 'ناصر', about: 'مؤسس التطبيق' }),
  });
  assert.equal(regNasser.status, 201);
  const nasser = await regNasser.json();

  const regAhmed = await fetch(`${baseUrl}/api/auth/register`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ phone: '+218922222222', name: 'أحمد' }),
  });
  assert.equal(regAhmed.status, 201);
  const ahmed = await regAhmed.json();

  // 3. Create direct chat
  const chatRes = await fetch(`${baseUrl}/api/chats/direct`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${nasser.token}`,
    },
    body: JSON.stringify({ userId: ahmed.user.id }),
  });
  assert.equal(chatRes.status, 201);
  const { chat } = await chatRes.json();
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
  await fetch(`${baseUrl}/api/users/me`, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${ahmed.token}`,
    },
    body: JSON.stringify({ hideLastSeen: 'nobody' }),
  });
  const usersRes = await fetch(`${baseUrl}/api/users`, {
    headers: { Authorization: `Bearer ${nasser.token}` },
  });
  const { users } = await usersRes.json();
  const ahmedView = users.find((u) => u.id === ahmed.user.id);
  assert.equal(ahmedView.lastSeen, null);
  assert.equal(ahmedView.online, false);

  // 7. Status story
  const statusRes = await fetch(`${baseUrl}/api/statuses`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${nasser.token}`,
    },
    body: JSON.stringify({ type: 'TEXT', text: 'أهلاً بكم في دردشة ناصر', backgroundColor: '#6D28D9' }),
  });
  assert.equal(statusRes.status, 201);
  const statusesRes = await fetch(`${baseUrl}/api/statuses`, {
    headers: { Authorization: `Bearer ${ahmed.token}` },
  });
  const { statuses } = await statusesRes.json();
  assert.equal(statuses.length, 1);
  assert.equal(statuses[0].text, 'أهلاً بكم في دردشة ناصر');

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
