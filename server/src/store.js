import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { v4 as uuidv4 } from 'uuid';

const DEFAULT_AVATAR_COLORS = [
  '#7C3AED',
  '#9333EA',
  '#6366F1',
  '#EC4899',
  '#0EA5E9',
  '#10B981',
  '#F59E0B',
];

export class ChatStore {
  constructor(dataDir) {
    this.dataDir = dataDir;
    this.dataFile = path.join(dataDir, 'db.json');
    this.uploadsDir = path.join(dataDir, 'uploads');
    fs.mkdirSync(this.dataDir, { recursive: true });
    fs.mkdirSync(this.uploadsDir, { recursive: true });
    this.state = this._load();
    this._saveTimer = null;
    this._closed = false;
  }

  _load() {
    if (fs.existsSync(this.dataFile)) {
      try {
        const raw = fs.readFileSync(this.dataFile, 'utf8');
        const parsed = JSON.parse(raw);
        return {
          users: parsed.users || [],
          tokens: parsed.tokens || {},
          chats: parsed.chats || [],
          messages: parsed.messages || [],
          statuses: parsed.statuses || [],
          calls: parsed.calls || [],
        };
      } catch {
        // Fallback to fresh store if file is corrupt
      }
    }
    return {
      users: [],
      tokens: {},
      chats: [],
      messages: [],
      statuses: [],
      calls: [],
    };
  }

  saveNow() {
    if (this._saveTimer) {
      clearTimeout(this._saveTimer);
      this._saveTimer = null;
    }
    if (this._closed || !fs.existsSync(this.dataDir)) return;
    const tmpFile = `${this.dataFile}.tmp`;
    fs.writeFileSync(tmpFile, JSON.stringify(this.state, null, 2), 'utf8');
    fs.renameSync(tmpFile, this.dataFile);
  }

  scheduleSave() {
    if (this._closed || this._saveTimer) return;
    this._saveTimer = setTimeout(() => {
      this._saveTimer = null;
      this.saveNow();
    }, 100);
  }

  dispose() {
    this.saveNow();
    this._closed = true;
    if (this._saveTimer) {
      clearTimeout(this._saveTimer);
      this._saveTimer = null;
    }
  }

  _hashPin(pin) {
    if (!pin) return null;
    return crypto.createHash('sha256').update(String(pin)).digest('hex');
  }

  sanitizeUser(user, { isSelf = false } = {}) {
    if (!user) return null;
    const hideLastSeen = user.hideLastSeen === 'nobody' || (!isSelf && user.hideLastSeen === 'nobody');
    return {
      id: user.id,
      phone: user.phone,
      name: user.name,
      about: user.about || 'متاح على دردشة ناصر',
      avatarColor: user.avatarColor || '#7C3AED',
      avatarUrl: user.avatarUrl || null,
      lastSeen: isSelf ? user.lastSeen : (hideLastSeen ? null : user.lastSeen),
      hideLastSeen: user.hideLastSeen || 'everyone',
      readReceiptsEnabled: user.readReceiptsEnabled !== false,
      createdAt: user.createdAt,
    };
  }

  registerUser({ phone, name, about, avatarColor, pin }) {
    const cleanPhone = String(phone || '').trim();
    const cleanName = String(name || '').trim();
    if (!cleanPhone || !cleanName) {
      throw new Error('رقم الهاتف والاسم مطلوبان');
    }

    let user = this.state.users.find((u) => u.phone === cleanPhone);
    if (user) {
      user.name = cleanName;
      if (about !== undefined) user.about = String(about).trim() || user.about;
      if (avatarColor) user.avatarColor = avatarColor;
      if (pin) user.pinHash = this._hashPin(pin);
      user.lastSeen = Date.now();
    } else {
      user = {
        id: uuidv4(),
        phone: cleanPhone,
        name: cleanName,
        about: String(about || 'متاح على دردشة ناصر').trim(),
        avatarColor:
          avatarColor ||
          DEFAULT_AVATAR_COLORS[this.state.users.length % DEFAULT_AVATAR_COLORS.length],
        avatarUrl: null,
        pinHash: this._hashPin(pin),
        hideLastSeen: 'everyone',
        readReceiptsEnabled: true,
        lastSeen: Date.now(),
        createdAt: Date.now(),
      };
      this.state.users.push(user);
    }

    const token = uuidv4();
    this.state.tokens[token] = user.id;
    this.scheduleSave();
    return { token, user: this.sanitizeUser(user, { isSelf: true }) };
  }

  loginUser({ phone, pin }) {
    const cleanPhone = String(phone || '').trim();
    const user = this.state.users.find((u) => u.phone === cleanPhone);
    if (!user) {
      return null;
    }
    if (user.pinHash && this._hashPin(pin) !== user.pinHash) {
      return { error: 'رمز التحقق غير صحيح' };
    }
    user.lastSeen = Date.now();
    const token = uuidv4();
    this.state.tokens[token] = user.id;
    this.scheduleSave();
    return { token, user: this.sanitizeUser(user, { isSelf: true }) };
  }

  getUserByToken(token) {
    if (!token) return null;
    const userId = this.state.tokens[token];
    if (!userId) return null;
    return this.state.users.find((u) => u.id === userId) || null;
  }

  getUserById(userId) {
    return this.state.users.find((u) => u.id === userId) || null;
  }

  updateUser(userId, patch) {
    const user = this.getUserById(userId);
    if (!user) return null;
    if (patch.name !== undefined && String(patch.name).trim()) {
      user.name = String(patch.name).trim();
    }
    if (patch.about !== undefined) {
      user.about = String(patch.about).trim();
    }
    if (patch.avatarColor !== undefined) {
      user.avatarColor = patch.avatarColor;
    }
    if (patch.avatarUrl !== undefined) {
      user.avatarUrl = patch.avatarUrl;
    }
    if (patch.hideLastSeen !== undefined) {
      user.hideLastSeen = patch.hideLastSeen;
    }
    if (patch.readReceiptsEnabled !== undefined) {
      user.readReceiptsEnabled = Boolean(patch.readReceiptsEnabled);
    }
    this.scheduleSave();
    return this.sanitizeUser(user, { isSelf: true });
  }

  listUsers(excludeUserId, query = '') {
    const q = String(query || '').trim().toLowerCase();
    return this.state.users
      .filter((u) => u.id !== excludeUserId)
      .filter(
        (u) =>
          !q ||
          u.name.toLowerCase().includes(q) ||
          u.phone.toLowerCase().includes(q)
      )
      .map((u) => this.sanitizeUser(u));
  }

  getOrCreateDirectChat(userId, targetUserId) {
    if (userId === targetUserId) {
      throw new Error('لا يمكن إنشاء محادثة مع نفسك بهذه الطريقة');
    }
    const target = this.getUserById(targetUserId);
    if (!target) {
      throw new Error('المستخدم غير موجود');
    }
    let chat = this.state.chats.find(
      (c) =>
        !c.isGroup &&
        c.participantIds.length === 2 &&
        c.participantIds.includes(userId) &&
        c.participantIds.includes(targetUserId)
    );
    if (!chat) {
      chat = {
        id: uuidv4(),
        isGroup: false,
        name: null,
        avatarColor: target.avatarColor,
        participantIds: [userId, targetUserId],
        adminIds: [],
        createdAt: Date.now(),
        updatedAt: Date.now(),
      };
      this.state.chats.push(chat);
      this.scheduleSave();
    }
    return this.enrichChat(chat, userId);
  }

  createGroupChat(creatorId, { name, participantIds, avatarColor }) {
    const cleanName = String(name || '').trim();
    if (!cleanName) {
      throw new Error('اسم المجموعة مطلوب');
    }
    const uniqueParticipants = Array.from(
      new Set([creatorId, ...(participantIds || [])])
    ).filter((id) => this.getUserById(id));

    if (uniqueParticipants.length < 2) {
      throw new Error('يجب اختيار مشارك واحد على الأقل');
    }

    const chat = {
      id: uuidv4(),
      isGroup: true,
      name: cleanName,
      avatarColor: avatarColor || '#7C3AED',
      participantIds: uniqueParticipants,
      adminIds: [creatorId],
      createdAt: Date.now(),
      updatedAt: Date.now(),
    };
    this.state.chats.push(chat);
    this.scheduleSave();
    return this.enrichChat(chat, creatorId);
  }

  getChatById(chatId) {
    return this.state.chats.find((c) => c.id === chatId) || null;
  }

  enrichChat(chat, viewerId) {
    const participants = chat.participantIds
      .map((id) => this.getUserById(id))
      .filter(Boolean)
      .map((u) => this.sanitizeUser(u, { isSelf: u.id === viewerId }));

    const chatMessages = this.state.messages
      .filter((m) => m.chatId === chat.id)
      .sort((a, b) => a.timestamp - b.timestamp);

    const lastMessage = chatMessages.length
      ? chatMessages[chatMessages.length - 1]
      : null;

    const unreadCount = chatMessages.filter(
      (m) =>
        m.senderId !== viewerId &&
        !(m.readBy || []).includes(viewerId)
    ).length;

    const otherUser = !chat.isGroup
      ? participants.find((p) => p.id !== viewerId) || participants[0]
      : null;

    return {
      id: chat.id,
      isGroup: chat.isGroup,
      name: chat.isGroup ? chat.name : otherUser?.name || 'مستخدم',
      phone: otherUser?.phone || null,
      about: otherUser?.about || `${participants.length} مشاركين`,
      avatarColor: chat.isGroup
        ? chat.avatarColor
        : otherUser?.avatarColor || '#7C3AED',
      participantIds: chat.participantIds,
      participants,
      lastMessage,
      unreadCount,
      updatedAt: lastMessage ? lastMessage.timestamp : chat.updatedAt,
    };
  }

  listChatsForUser(userId) {
    return this.state.chats
      .filter((c) => c.participantIds.includes(userId))
      .map((c) => this.enrichChat(c, userId))
      .sort((a, b) => b.updatedAt - a.updatedAt);
  }

  getChatMessages(chatId, viewerId) {
    const chat = this.getChatById(chatId);
    if (!chat || !chat.participantIds.includes(viewerId)) {
      return null;
    }
    return this.state.messages
      .filter((m) => m.chatId === chatId)
      .sort((a, b) => a.timestamp - b.timestamp);
  }

  addMessage({
    id,
    chatId,
    senderId,
    type = 'TEXT',
    text = '',
    mediaUrl = null,
    audioDurationMs = 0,
    replyToMessageId = null,
    status = 'SENT',
  }) {
    const chat = this.getChatById(chatId);
    if (!chat || !chat.participantIds.includes(senderId)) {
      throw new Error('المحادثة غير متاحة');
    }
    const sender = this.getUserById(senderId);
    const msg = {
      id: id || uuidv4(),
      chatId,
      senderId,
      senderName: sender?.name || 'مستخدم',
      type,
      text,
      mediaUrl,
      audioDurationMs,
      replyToMessageId,
      status,
      reactions: {},
      readBy: [senderId],
      isDeletedForEveryone: false,
      timestamp: Date.now(),
    };
    this.state.messages.push(msg);
    chat.updatedAt = msg.timestamp;
    this.scheduleSave();
    return msg;
  }

  markMessagesDelivered(messageIds) {
    let changed = false;
    for (const m of this.state.messages) {
      if (messageIds.includes(m.id) && m.status === 'SENT') {
        m.status = 'DELIVERED';
        changed = true;
      }
    }
    if (changed) this.scheduleSave();
  }

  markChatRead(chatId, readerId) {
    const updated = [];
    for (const m of this.state.messages) {
      if (m.chatId === chatId && m.senderId !== readerId) {
        if (!m.readBy) m.readBy = [m.senderId];
        if (!m.readBy.includes(readerId)) {
          m.readBy.push(readerId);
          m.status = 'READ';
          updated.push(m.id);
        }
      }
    }
    if (updated.length > 0) this.scheduleSave();
    return updated;
  }

  reactToMessage(messageId, userId, emoji) {
    const msg = this.state.messages.find((m) => m.id === messageId);
    if (!msg) return null;
    if (!msg.reactions) msg.reactions = {};
    if (!emoji) {
      delete msg.reactions[userId];
    } else {
      msg.reactions[userId] = emoji;
    }
    this.scheduleSave();
    return msg;
  }

  deleteMessageForEveryone(messageId, requesterId) {
    const msg = this.state.messages.find((m) => m.id === messageId);
    if (!msg || msg.senderId !== requesterId) return null;
    msg.isDeletedForEveryone = true;
    msg.text = '';
    msg.mediaUrl = null;
    this.scheduleSave();
    return msg;
  }

  addStatus(userId, { type = 'TEXT', text = '', mediaUrl = null, backgroundColor = '#5B21B6' }) {
    const user = this.getUserById(userId);
    if (!user) throw new Error('المستخدم غير موجود');
    const status = {
      id: uuidv4(),
      userId,
      userName: user.name,
      avatarColor: user.avatarColor,
      type,
      text,
      mediaUrl,
      backgroundColor,
      viewedBy: [userId],
      createdAt: Date.now(),
      expiresAt: Date.now() + 24 * 60 * 60 * 1000,
    };
    this.state.statuses.push(status);
    this.scheduleSave();
    return status;
  }

  listStatuses() {
    const now = Date.now();
    this.state.statuses = this.state.statuses.filter((s) => s.expiresAt > now);
    return this.state.statuses.sort((a, b) => b.createdAt - a.createdAt);
  }

  markStatusViewed(statusId, viewerId) {
    const status = this.state.statuses.find((s) => s.id === statusId);
    if (!status) return null;
    if (!status.viewedBy.includes(viewerId)) {
      status.viewedBy.push(viewerId);
      this.scheduleSave();
    }
    return status;
  }

  addCallRecord({ id, callerId, calleeId, callType = 'VOICE', outcome = 'MISSED', durationSec = 0 }) {
    const caller = this.getUserById(callerId);
    const callee = this.getUserById(calleeId);
    const record = {
      id: id || uuidv4(),
      callerId,
      callerName: caller?.name || 'مستخدم',
      calleeId,
      calleeName: callee?.name || 'مستخدم',
      callType,
      outcome,
      durationSec,
      timestamp: Date.now(),
    };
    this.state.calls.push(record);
    this.scheduleSave();
    return record;
  }

  listCallsForUser(userId) {
    return this.state.calls
      .filter((c) => c.callerId === userId || c.calleeId === userId)
      .sort((a, b) => b.timestamp - a.timestamp);
  }
}
