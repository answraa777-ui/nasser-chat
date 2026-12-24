// Input rules for accounts: phone numbers, usernames, PINs and display names.
// Every rule that can be violated by a client throws an ApiError with an HTTP status.

export class ApiError extends Error {
  constructor(message, status = 400, code = 'BAD_REQUEST') {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
  }
}

// International format only (+ and country code), so one person has one canonical number.
const PHONE_RE = /^\+[1-9][0-9]{6,14}$/;
// Usernames are case-insensitive, ASCII only, 3 to 32 characters.
const USERNAME_RE = /^[a-z0-9_]{3,32}$/;
const PIN_RE = /^[0-9]{4,12}$/;
const RESERVED_USERNAMES = new Set(['admin', 'administrator', 'support', 'system', 'root', 'api', 'me']);

export function normalizePhone(raw) {
  let value = String(raw ?? '').trim().replace(/[\s\-().]/g, '');
  if (value.startsWith('00')) value = `+${value.slice(2)}`;
  if (!PHONE_RE.test(value)) {
    throw new ApiError('أدخل رقم الهاتف مع رمز الدولة، مثال: +218912345678', 400, 'INVALID_PHONE');
  }
  return value;
}

export function normalizeUsername(raw) {
  const value = String(raw ?? '').trim().replace(/^@+/, '').toLowerCase();
  if (!USERNAME_RE.test(value)) {
    throw new ApiError('اسم المستخدم من 3 إلى 32 حرفاً إنجليزياً أو أرقاماً أو _', 400, 'INVALID_USERNAME');
  }
  if (RESERVED_USERNAMES.has(value)) {
    throw new ApiError('اسم المستخدم هذا محجوز، اختر اسماً آخر', 400, 'RESERVED_USERNAME');
  }
  return value;
}

export function normalizePin(raw) {
  const value = String(raw ?? '').trim();
  if (!PIN_RE.test(value)) {
    throw new ApiError('رمز الدخول يجب أن يكون من 4 إلى 12 رقماً', 400, 'INVALID_PIN');
  }
  return value;
}

export function normalizeName(raw) {
  const value = String(raw ?? '').trim().replace(/\s+/g, ' ');
  if (!value) {
    throw new ApiError('الاسم مطلوب', 400, 'NAME_REQUIRED');
  }
  if (value.length > 60) {
    throw new ApiError('الاسم طويل جداً (60 حرفاً كحد أقصى)', 400, 'NAME_TOO_LONG');
  }
  return value;
}

// Search text typed by a user: "@ahmed", "+21891..." or a name fragment.
export function normalizeSearchText(raw) {
  return String(raw ?? '').trim().replace(/^@+/, '').toLowerCase();
}

export function sendError(res, err) {
  const status = err instanceof ApiError ? err.status : 400;
  res.status(status).json({ error: err.message, code: err.code || 'BAD_REQUEST' });
}
