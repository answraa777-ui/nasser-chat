import http from 'node:http';
import path from 'node:path';
import express from 'express';
import cors from 'cors';
import multer from 'multer';
import { v4 as uuidv4 } from 'uuid';
import { WebSocketServer } from 'ws';
import { ChatStore } from './store.js';
import { ApiError, normalizePhone, normalizeUsername, sendError } from './validation.js';

export function createChatServer({ dataDir }) {
  const store = new ChatStore(dataDir);
  const app = express();
  const server = http.createServer(app);
  const wss = new WebSocketServer({ server, path: '/ws' });

  // userId -> Set<WebSocket>
  const connections = new Map();

  app.use(cors());
  app.use(express.json({ limit: '5mb' }));
  app.use('/uploads', express.static(store.uploadsDir));

  const storage = multer.diskStorage({
    destination: (_req, _file, cb) => cb(null, store.uploadsDir),
    filename: (_req, file, cb) => {
      const ext = path.extname(file.originalname || '') || '.bin';
      cb(null, `${uuidv4()}${ext}`);
    },
  });
  const upload = multer({
    storage,
    limits: { fileSize: 25 * 1024 * 1024 },
  });

  function sendToUser(userId, payload) {
    const sockets = connections.get(userId);
    if (!sockets || sockets.size === 0) return false;
    const data = JSON.stringify(payload);
    let sent = false;
    for (const ws of sockets) {
      if (ws.readyState === 1) {
        ws.send(data);
        sent = true;
      }
    }
    return sent;
  }

  function isUserOnline(userId) {
    const sockets = connections.get(userId);
    return Boolean(sockets && sockets.size > 0);
  }

  function broadcastPresence(userId, online) {
    const user = store.getUserById(userId);
    if (!user) return;
    const hideLastSeen = user.hideLastSeen === 'nobody';
    const payload = {
      type: 'presence',
      userId,
      online: hideLastSeen ? false : online,
      lastSeen: hideLastSeen ? null : user.lastSeen,
    };
    for (const [uid] of connections.entries()) {
      if (uid !== userId) {
        sendToUser(uid, payload);
      }
    }
  }

  function requireAuth(req, res, next) {
    const authHeader = req.headers.authorization || '';
    const token = authHeader.startsWith('Bearer ')
      ? authHeader.slice(7).trim()
      : req.headers['x-auth-token'];
    const user = store.getUserByToken(token);
    if (!user) {
      return res.status(401).json({ error: 'غير مصرح، يرجى تسجيل الدخول' });
    }
    req.user = user;
    req.token = token;
    next();
  }

  app.get('/health', (_req, res) => {
    res.json({
      status: 'ok',
      app: 'دردشة ناصر',
      version: '1.0.0',
      onlineUsers: connections.size,
      timestamp: Date.now(),
    });
  });

  app.post('/api/auth/register', (req, res) => {
    try {
      const result = store.registerUser(req.body || {});
      res.status(201).json(result);
    } catch (err) {
      sendError(res, err);
    }
  });

  app.post('/api/auth/login', (req, res) => {
    try {
      const result = store.loginUser(req.body || {});
      if (!result) {
        return res.status(404).json({
          error: 'لا يوجد حساب بهذا الرقم. أنشئ حساباً جديداً أولاً',
          code: 'NOT_FOUND',
        });
      }
      res.json(result);
    } catch (err) {
      sendError(res, err);
    }
  });

  // Public: the sign-up and settings screens ask before the user saves a username.
  app.get('/api/auth/check-username', (req, res) => {
    res.json(store.checkUsername(req.query.username));
  });

  app.get('/api/users', requireAuth, (req, res) => {
    const users = store.listUsers(req.user.id, req.query.q || '').map((u) => ({
      ...u,
      online: u.hideLastSeen === 'nobody' ? false : isUserOnline(u.id),
    }));
    res.json({ users });
  });

  app.get('/api/users/me', requireAuth, (req, res) => {
    res.json({ user: store.sanitizeUser(req.user, { isSelf: true }) });
  });

  app.put('/api/users/me', requireAuth, (req, res) => {
    try {
      const updated = store.updateUser(req.user.id, req.body || {});
      res.json({ user: updated });
    } catch (err) {
      sendError(res, err);
    }
  });

  app.get('/api/chats', requireAuth, (req, res) => {
    const chats = store.listChatsForUser(req.user.id).map((chat) => {
      if (!chat.isGroup) {
        const other = chat.participants.find((p) => p.id !== req.user.id);
        if (other) {
          other.online = other.hideLastSeen === 'nobody' ? false : isUserOnline(other.id);
        }
      }
      return chat;
    });
    res.json({ chats });
  });

  // Start a chat with someone by user id, @username or phone number.
  app.post('/api/chats/direct', requireAuth, (req, res) => {
    try {
      const { userId, username, phone } = req.body || {};
      let target = null;
      if (userId) {
        target = store.getUserById(String(userId));
      } else if (username) {
        target = store.findUserByUsername(normalizeUsername(username));
      } else if (phone) {
        target = store.findUserByPhone(normalizePhone(phone));
      }
      if (!target) {
        throw new ApiError('المستخدم غير موجود', 404, 'NOT_FOUND');
      }
      const chat = store.getOrCreateDirectChat(req.user.id, target.id);
      res.status(201).json({ chat });
    } catch (err) {
      sendError(res, err);
    }
  });

  app.post('/api/chats/group', requireAuth, (req, res) => {
    try {
      const { name, participantIds, avatarColor } = req.body || {};
      const chat = store.createGroupChat(req.user.id, {
        name,
        participantIds,
        avatarColor,
      });
      for (const pid of chat.participantIds) {
        if (pid !== req.user.id) {
          sendToUser(pid, { type: 'chat:created', chat: store.enrichChat(store.getChatById(chat.id), pid) });
        }
      }
      res.status(201).json({ chat });
    } catch (err) {
      res.status(400).json({ error: err.message });
    }
  });

  app.get('/api/chats/:chatId/messages', requireAuth, (req, res) => {
    const messages = store.getChatMessages(req.params.chatId, req.user.id);
    if (!messages) {
      return res.status(404).json({ error: 'المحادثة غير موجودة' });
    }
    res.json({ messages });
  });

  app.post('/api/media/upload', requireAuth, upload.single('file'), (req, res) => {
    if (!req.file) {
      return res.status(400).json({ error: 'لم يتم إرفاق ملف' });
    }
    const urlPath = `/uploads/${req.file.filename}`;
    res.status(201).json({
      url: urlPath,
      filename: req.file.filename,
      mimeType: req.file.mimetype,
      size: req.file.size,
    });
  });

  app.get('/api/statuses', requireAuth, (_req, res) => {
    res.json({ statuses: store.listStatuses() });
  });

  app.post('/api/statuses', requireAuth, (req, res) => {
    try {
      const { type, text, mediaUrl, backgroundColor } = req.body || {};
      const status = store.addStatus(req.user.id, {
        type,
        text,
        mediaUrl,
        backgroundColor,
      });
      for (const [uid] of connections.entries()) {
        if (uid !== req.user.id) {
          sendToUser(uid, { type: 'status:new', status });
        }
      }
      res.status(201).json({ status });
    } catch (err) {
      res.status(400).json({ error: err.message });
    }
  });

  app.post('/api/statuses/:statusId/view', requireAuth, (req, res) => {
    const status = store.markStatusViewed(req.params.statusId, req.user.id);
    if (!status) return res.status(404).json({ error: 'الحالة غير موجودة' });
    res.json({ status });
  });

  app.get('/api/calls', requireAuth, (req, res) => {
    res.json({ calls: store.listCallsForUser(req.user.id) });
  });

  // WebSocket real-time hub
  wss.on('connection', (ws, req) => {
    const reqUrl = new URL(req.url || '/ws', 'http://localhost');
    const token = reqUrl.searchParams.get('token');
    const user = store.getUserByToken(token);
    if (!user) {
      ws.close(4001, 'Unauthorized');
      return;
    }

    const userId = user.id;
    if (!connections.has(userId)) {
      connections.set(userId, new Set());
    }
    connections.get(userId).add(ws);
    user.lastSeen = Date.now();
    broadcastPresence(userId, true);

    ws.send(
      JSON.stringify({
        type: 'connected',
        user: store.sanitizeUser(user, { isSelf: true }),
      })
    );

    ws.on('message', (raw) => {
      let msg;
      try {
        msg = JSON.parse(raw.toString('utf8'));
      } catch {
        return;
      }

      const currentUser = store.getUserById(userId);
      if (!currentUser) return;

      switch (msg.type) {
        case 'message:send': {
          try {
            const chat = store.getChatById(msg.chatId);
            if (!chat || !chat.participantIds.includes(userId)) {
              ws.send(JSON.stringify({ type: 'error', error: 'المحادثة غير متاحة' }));
              return;
            }
            const saved = store.addMessage({
              id: msg.clientMessageId || uuidv4(),
              chatId: msg.chatId,
              senderId: userId,
              type: msg.messageType || 'TEXT',
              text: msg.text || '',
              mediaUrl: msg.mediaUrl || null,
              audioDurationMs: msg.audioDurationMs || 0,
              replyToMessageId: msg.replyToMessageId || null,
              status: 'SENT',
            });

            let deliveredToSomeone = false;
            for (const pid of chat.participantIds) {
              if (pid !== userId) {
                const ok = sendToUser(pid, { type: 'message:new', message: saved });
                if (ok) deliveredToSomeone = true;
              }
            }
            if (deliveredToSomeone) {
              store.markMessagesDelivered([saved.id]);
              saved.status = 'DELIVERED';
            }
            ws.send(
              JSON.stringify({
                type: 'message:ack',
                clientMessageId: msg.clientMessageId || saved.id,
                message: saved,
              })
            );
          } catch (err) {
            ws.send(JSON.stringify({ type: 'error', error: err.message }));
          }
          break;
        }

        case 'message:read': {
          const chat = store.getChatById(msg.chatId);
          if (!chat || !chat.participantIds.includes(userId)) return;
          const updatedIds = store.markChatRead(msg.chatId, userId);
          if (updatedIds.length > 0 && currentUser.readReceiptsEnabled !== false) {
            for (const pid of chat.participantIds) {
              if (pid !== userId) {
                sendToUser(pid, {
                  type: 'message:status',
                  chatId: msg.chatId,
                  messageIds: updatedIds,
                  status: 'READ',
                  readerId: userId,
                });
              }
            }
          }
          break;
        }

        case 'message:react': {
          const updated = store.reactToMessage(msg.messageId, userId, msg.emoji);
          if (!updated) return;
          const chat = store.getChatById(updated.chatId);
          if (!chat) return;
          for (const pid of chat.participantIds) {
            sendToUser(pid, {
              type: 'message:reaction',
              chatId: updated.chatId,
              messageId: updated.id,
              reactions: updated.reactions,
            });
          }
          break;
        }

        case 'message:delete': {
          const deleted = store.deleteMessageForEveryone(msg.messageId, userId);
          if (!deleted) return;
          const chat = store.getChatById(deleted.chatId);
          if (!chat) return;
          for (const pid of chat.participantIds) {
            sendToUser(pid, {
              type: 'message:deleted',
              chatId: deleted.chatId,
              messageId: deleted.id,
            });
          }
          break;
        }

        case 'typing': {
          const chat = store.getChatById(msg.chatId);
          if (!chat || !chat.participantIds.includes(userId)) return;
          for (const pid of chat.participantIds) {
            if (pid !== userId) {
              sendToUser(pid, {
                type: 'typing',
                chatId: msg.chatId,
                userId,
                userName: currentUser.name,
                isTyping: Boolean(msg.isTyping),
              });
            }
          }
          break;
        }

        case 'call:invite': {
          const callId = msg.callId || uuidv4();
          const targetOnline = sendToUser(msg.targetUserId, {
            type: 'call:incoming',
            callId,
            callerId: userId,
            callerName: currentUser.name,
            callerAvatarColor: currentUser.avatarColor,
            callType: msg.callType || 'VOICE',
          });
          ws.send(
            JSON.stringify({
              type: 'call:ringing',
              callId,
              targetUserId: msg.targetUserId,
              targetOnline,
            })
          );
          if (!targetOnline) {
            store.addCallRecord({
              id: callId,
              callerId: userId,
              calleeId: msg.targetUserId,
              callType: msg.callType || 'VOICE',
              outcome: 'MISSED',
              durationSec: 0,
            });
          }
          break;
        }

        case 'call:accept': {
          sendToUser(msg.targetUserId, {
            type: 'call:accepted',
            callId: msg.callId,
            byUserId: userId,
          });
          break;
        }

        case 'call:reject': {
          sendToUser(msg.targetUserId, {
            type: 'call:rejected',
            callId: msg.callId,
            byUserId: userId,
          });
          store.addCallRecord({
            id: msg.callId,
            callerId: msg.targetUserId,
            calleeId: userId,
            callType: msg.callType || 'VOICE',
            outcome: 'REJECTED',
            durationSec: 0,
          });
          break;
        }

        case 'call:end': {
          sendToUser(msg.targetUserId, {
            type: 'call:ended',
            callId: msg.callId,
            byUserId: userId,
            durationSec: msg.durationSec || 0,
          });
          store.addCallRecord({
            id: msg.callId,
            callerId: msg.isCaller ? userId : msg.targetUserId,
            calleeId: msg.isCaller ? msg.targetUserId : userId,
            callType: msg.callType || 'VOICE',
            outcome: (msg.durationSec || 0) > 0 ? 'COMPLETED' : 'MISSED',
            durationSec: msg.durationSec || 0,
          });
          break;
        }

        default:
          break;
      }
    });

    ws.on('close', () => {
      const set = connections.get(userId);
      if (set) {
        set.delete(ws);
        if (set.size === 0) {
          connections.delete(userId);
          const u = store.getUserById(userId);
          if (u) {
            u.lastSeen = Date.now();
            store.scheduleSave();
          }
          broadcastPresence(userId, false);
        }
      }
    });
  });

  function close() {
    store.dispose();
    for (const client of wss.clients) {
      client.terminate();
    }
    return new Promise((resolve) => {
      wss.close(() => {
        server.closeAllConnections?.();
        server.close(() => resolve());
      });
    });
  }

  return { app, server, wss, store, close };
}
