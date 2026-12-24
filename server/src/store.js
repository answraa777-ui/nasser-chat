import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { v4 as uuidv4 } from 'uuid';
import {
  ApiError,
  normalizeName,
  normalizePhone,
  normalizePin,
  normalizeSearchText,
  normalizeUsername,
} from './validation.js';

// Returns the normalized phone if the query is a complete number, otherwise null.
// A number without "+" is treated as international, e.g. 218922222222.
function completePhoneQuery(q) {
  const digits = q.replace(/[\s\-().]/g, '');
  if (!/^\+?\d{7,}$/.test(digits) && !/^00\d{7,}$/.test(digits)) return null;
  const candidate = digits.startsWith('+') || digits.startsWith('00') ? digits : `+${digits}`;
  try {
    return normalizePhone(candidate);
  } catch {
    return null;
  }
}

const DEFAULT_AVATAR_COLORS = [
  '#7C3AED',
  '#9333EA',
  '#6366F1',
  '#EC4899',
  '#0EA5E9',
  '#10B981',
  '#F59E0B',
];

// Wrong PIN guesses per phone number before login is paused for a while.
const MAX_FAILED_LOGINS = 5;
const LOGIN_LOCK_MS = 10 * 60 * 1000;
const SEARCH_RESULT_LIMIT = 30;

// Accounts created before usernames existed get one derived from their phone number,
// and their phone number is brought to the canonical +country format.
function migrateLegacyUsers(users) {
  const taken = new Set(users.map((u) => u.username).filter(Boolean));
  for (const user of users) {
    try {
      user.phone = normalizePhone(user.phone);
    } catch {
      // Keep the stored value; it simply will not match new lookups
    }
    if (user.username) continue;
    const digits = String(user.phone || '').replace(/\D/g, '');
    const base = `user${digits.slice(-8) || crypto.randomBytes(4).toString('hex')}`;
    let candidate = base;
    let n = 1;
    while (taken.has(candidate)) candidate = `${base}_${n++}`;
    user.username = candidate;
    taken.add(candidate);
  }
}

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
    this.loginAttempts = new Map(); // phone -> { failures, lockedUntil }
  }

  _load() {
    const empty = {
      users: [],
      tokens: {},
      chats: [],
      messages: [],
      statuses: [],
      calls: [],
    };
    if (!fs.existsSync(this.dataFile)) return empty;
    try {
      const parsed = JSON.parse(fs.readFileSync(this.dataFile, 'utf8'));
      const users = parsed.users || [];
      migrateLegacyUsers(users);
      return {
        users,
        tokens: parsed.tokens || {},
        chats: parsed.chats || [],
        messages: parsed.messages || [],
        statuses: parsed.statuses || [],
        calls: parsed.calls || [],
      };
    } catch {
      // Fall back to a fresh store if the file is corrupt
      return empty;
    }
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

  // PINs are stored as salted scrypt hashes.
  _hashPin(pin) {
    const salt = crypto.randomBytes(16).toString('hex');
    const hash = crypto.scryptSync(String(pin), salt, 32).toString('hex');
    return `scrypt$${salt}$${hash}`;
  }

  _verifyPin(pin, stored) {
    if (!stored) return true; // legacy accounts created without a PIN
    const given = String(pin ?? '');
    if (stored.startsWith('scrypt$')) {
      const [, salt, hash] = stored.split('$');
      const candidate = crypto.scryptSync(given, salt, 32);
      const expected = Buffer.from(hash, 'hex');
      return candidate.length === expected.length && crypto.timingSafeEqual(candidate, expected);
    }
    // Older accounts stored an unsalted SHA-256 hash
    return crypto.createHash('sha256').update(given).digest('hex') === stored;
  }

  _issueToken(userId) {
    const token = uuidv4();
    this.state.tokens[token] = userId;
    return token;
  }

  _assertNotLocked(phone) {
    const entry = this.loginAttempts.get(phone);
    if (entry && entry.lockedUntil > Date.now()) {
      throw new ApiError('محاولات خاطئة كثيرة. حاول مرة أخرى بعد بضع دقائق', 429, 'TOO_MANY_ATTEMPTS');
    }
  }

  _recordFailedLogin(phone) {
    const entry = this.loginAttempts.get(phone) || { failures: 0, lockedUntil: 0 };
    entry.failures += 1;
    if (entry.failures >= MAX_FAILED_LOGINS) {
      entry.failures = 0;
      entry.lockedUntil = Date.now() + LOGIN_LOCK_MS;
    }
    this.loginAttempts.set(phone, entry);
  }

  sanitizeUser(user, { isSelf = false } = {}) {
    if (!user) return null;
    const hideLastSeen = user.hideLastSeen === 'nobody' || (!isSelf && user.hideLastSeen === 'nobody');
    return {
      id: user.id,
      phone: user.phone,
      username: user.username || null,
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

  registerUser(payload = {}) {
    const cleanPhone = normalizePhone(payload.phone);
    const cleanName = normalizeName(payload.name);
    const cleanUsername = normalizeUsername(payload.username);
    const cleanPin = normalizePin(payload.pin);

    if (this.findUserByPhone(cleanPhone)) {
      throw new ApiError('هذا الرقم مسجل بالفعل. سجّل الدخول بدلاً من إنشاء حساب جديد', 409, 'PHONE_TAKEN');
    }
    if (this.findUserByUsername(cleanUsername)) {
      throw new ApiError('اسم المستخدم هذا مستخدم بالفعل، جرّب اسماً آخر', 409, 'USERNAME_TAKEN');
    }

    const user = {
      id: uuidv4(),
      phone: cleanPhone,
      username: cleanUsername,
      name: cleanName,
      about: String(payload.about || 'متاح على دردشة ناصر').trim(),
      avatarColor:
        payload.avatarColor ||
        DEFAULT_AVATAR_COLORS[this.state.users.length % DEFAULT_AVATAR_COLORS.length],
      avatarUrl: null,
      pinHash: this._hashPin(cleanPin),
      hideLastSeen: 'everyone',
      readReceiptsEnabled: true,
      lastSeen: Date.now(),
      createdAt: Date.now(),
    };
    this.state.users.push(user);
    const token = this._issueToken(user.id);
    this.scheduleSave();
    return { token, user: this.sanitizeUser(user, { isSelf: true }) };
  }

  // Returns null when no account has this phone number.
  loginUser(payload = {}) {
    const cleanPhone = normalizePhone(payload.phone);
    const user = this.findUserByPhone(cleanPhone);
    if (!user) return null;

    this._assertNotLocked(cleanPhone);
    if (!this._verifyPin(payload.pin, user.pinHash)) {
      this._recordFailedLogin(cleanPhone);
      throw new ApiError('رمز الدخول غير صحيح', 401, 'WRONG_PIN');
    }
    this.loginAttempts.delete(cleanPhone);
    user.lastSeen = Date.now();
    const token = this._issueToken(user.id);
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

  findUserByPhone(phone) {
    return this.state.users.find((u) => u.phone === phone) || null;
  }

  findUserByUsername(username) {
    return this.state.users.find((u) => u.username === username) || null;
  }

  // Answers the sign-up screen: never throws, always says why a name cannot be used.
  checkUsername(raw, exceptUserId = null) {
    try {
      const username = normalizeUsername(raw);
      const holder = this.findUserByUsername(username);
      if (holder && holder.id !== exceptUserId) {
        return { available: false, username, reason: 'اسم المستخدم مستخدم بالفعل' };
      }
      return { available: true, username, reason: '' };
    } catch (err) {
      return { available: false, username: '', reason: err.message };
    }
  }

  updateUser(userId, patch = {}) {
    const user = this.getUserById(userId);
    if (!user) return null;
    if (patch.name !== undefined && String(patch.name).trim()) {
      user.name = normalizeName(patch.name);
    }
    if (patch.username !== undefined) {
      const nextUsername = normalizeUsername(patch.username);
      const holder = this.findUserByUsername(nextUsername);
      if (holder && holder.id !== userId) {
        throw new ApiError('اسم المستخدم هذا مستخدم بالفعل، جرّب اسماً آخر', 409, 'USERNAME_TAKEN');
      }
      user.username = nextUsername;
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

  // Search by username, display name or phone. An empty query returns nothing,
  // so the full list of accounts is never handed out.
  listUsers(excludeUserId, query = '') {
    const q = normalizeSearchText(query);
    if (!q) return [];
    // Phone numbers match only as a complete number, so a partial number
    // cannot be used to list other people's numbers.
    const phone = completePhoneQuery(q);
    return this.state.users
      .filter((u) => u.id !== excludeUserId)
      .filter(
        (u) =>
          (u.username || '').includes(q) ||
          u.name.toLowerCase().includes(q) ||
          (phone !== null && u.phone === phone)
      )
      .slice(0, SEARCH_RESULT_LIMIT)
      .map((u) => this.sanitizeUser(u));
  }

  getOrCreateDirectChat(userId, targetUserId) {
    if (userId === targetUserId) {
      throw new ApiError('لا يمكن إنشاء محادثة مع نفسك', 400, 'SELF_CHAT');
    }
    const target = this.getUserById(targetUserId);
    if (!target) {
      throw new ApiError('المستخدم غير موجود', 404, 'NOT_FOUND');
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
      username: otherUser?.username || null,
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
