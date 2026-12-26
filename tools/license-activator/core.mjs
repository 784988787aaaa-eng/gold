import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';

export const SLK1_PREFIX = 'SLK1';
export const PRODUCT_SMARTLEDGER = 'SMARTLEDGER';
export const DEFAULT_KID = 'LOCAL2';
export const DEVICE_CODE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

const DEVICE_CODE_REGEX = /^SLD-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$/;
const KID_REGEX = /^LOCAL[A-Z0-9_-]{1,24}$/;
const INVISIBLE_CHARS_REGEX = /[\u200B-\u200F\u202A-\u202E\u2060\u2066-\u2069\uFEFF]/g;
const SLK1_EMBEDDED_REGEX = /SLK1\.[A-Za-z0-9_-]+={0,2}\.[A-Za-z0-9_-]+={0,2}/;

export function base64UrlEncode(buffer) {
  return Buffer.from(buffer)
    .toString('base64')
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/g, '');
}

export function base64UrlDecode(str) {
  const normalized = String(str || '').trim().replace(/-/g, '+').replace(/_/g, '/');
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(normalized)) {
    throw new Error('صيغة Base64URL غير صالحة');
  }
  const padLen = (4 - (normalized.length % 4)) % 4;
  return Buffer.from(normalized + '='.repeat(padLen), 'base64');
}

export function normalizeDeviceCode(raw) {
  return String(raw || '')
    .replace(INVISIBLE_CHARS_REGEX, '')
    .trim()
    .replace(/\s+/g, '')
    .toUpperCase();
}

export function computeCheckCharacter(elevenChars) {
  if (typeof elevenChars !== 'string' || elevenChars.length !== 11) {
    throw new Error('Device code payload must be 11 characters');
  }
  const modulus = DEVICE_CODE_ALPHABET.length; // 32
  let factor = 2;
  let sum = 0;
  for (let i = elevenChars.length - 1; i >= 0; i--) {
    const codePoint = DEVICE_CODE_ALPHABET.indexOf(elevenChars[i]);
    if (codePoint < 0) {
      throw new Error(`Invalid character in device code: ${elevenChars[i]}`);
    }
    let addend = factor * codePoint;
    factor = factor === 2 ? 1 : 2;
    addend = Math.floor(addend / modulus) + (addend % modulus);
    sum += addend;
  }
  const remainder = sum % modulus;
  const checkCodePoint = (modulus - remainder) % modulus;
  return DEVICE_CODE_ALPHABET[checkCodePoint];
}

export function isValidDeviceCode(raw) {
  const normalized = normalizeDeviceCode(raw);
  if (!DEVICE_CODE_REGEX.test(normalized)) return false;
  const body = normalized.slice(4).replace(/-/g, '');
  if (body.length !== 12) return false;
  try {
    return body[11] === computeCheckCharacter(body.slice(0, 11));
  } catch {
    return false;
  }
}

export function formatDeviceCodeFromDigest(digest) {
  const bytes = Buffer.from(digest);
  if (bytes.length < 7) throw new Error('Digest must be at least 7 bytes');
  let chars = '';
  let bitBuffer = 0;
  let bitsInBuffer = 0;
  let byteIndex = 0;
  while (chars.length < 11) {
    while (bitsInBuffer < 5) {
      bitBuffer = (bitBuffer << 8) | (bytes[byteIndex++] & 0xff);
      bitsInBuffer += 8;
    }
    const shift = bitsInBuffer - 5;
    const index = (bitBuffer >>> shift) & 0x1f;
    bitsInBuffer -= 5;
    bitBuffer &= (1 << bitsInBuffer) - 1;
    chars += DEVICE_CODE_ALPHABET[index];
  }
  const full = chars + computeCheckCharacter(chars);
  return `SLD-${full.slice(0, 4)}-${full.slice(4, 8)}-${full.slice(8, 12)}`;
}

export function assertValidKid(kid) {
  const clean = String(kid || '').trim().toUpperCase();
  if (!KID_REGEX.test(clean) || clean === 'LOCAL1') {
    throw new Error('معرّف المفتاح (kid) يجب أن يبدأ بـ LOCAL مثل LOCAL2 أو LOCAL3 (ويُمنع LOCAL1 القديم)');
  }
  return clean;
}

export function generateEcKeyPair(kid = DEFAULT_KID) {
  const validKid = assertValidKid(kid);
  const { publicKey, privateKey } = crypto.generateKeyPairSync('ec', {
    namedCurve: 'prime256v1',
    publicKeyEncoding: { type: 'spki', format: 'pem' },
    privateKeyEncoding: { type: 'pkcs8', format: 'pem' }
  });
  const fingerprint = computePublicKeyFingerprint(publicKey);
  return {
    kid: validKid,
    publicKeyPem: publicKey,
    privateKeyPem: privateKey,
    keyringSnippet: `# kid: ${validKid}\n${publicKey.trim()}\n`,
    fingerprint,
    createdAt: new Date().toISOString()
  };
}

export function computePublicKeyFingerprint(publicKeyPem) {
  const keyObj = crypto.createPublicKey(publicKeyPem);
  const spki = keyObj.export({ type: 'spki', format: 'der' });
  return crypto.createHash('sha256').update(spki).digest('hex').toUpperCase().slice(0, 16);
}

export function generateLicenseId(nowMs = Date.now()) {
  const y = new Date(nowMs).toISOString().slice(0, 10).replace(/-/g, '');
  const rnd = crypto.randomBytes(3).toString('hex').toUpperCase();
  return `LIC-${y}-${rnd}`;
}

export function sanitizeToken(rawToken) {
  let cleaned = String(rawToken || '')
    .replace(INVISIBLE_CHARS_REGEX, '')
    .trim()
    .replace(/^["'«»`*]+|["'«»`*]+$/g, '')
    .trim();
  const embedded = SLK1_EMBEDDED_REGEX.exec(cleaned);
  if (embedded) return embedded[0];
  if (cleaned.startsWith(`${SLK1_PREFIX}.`)) {
    cleaned = cleaned.replace(/\s+/g, '');
  }
  return cleaned;
}

export function issueLocalToken({
  privateKeyPem,
  kid = DEFAULT_KID,
  deviceCode,
  plan = 'LIFETIME',
  trialDays = 7,
  licenseId = generateLicenseId(),
  iatMs = Date.now()
}) {
  if (!privateKeyPem) throw new Error('المفتاح الخاص غير محدد');
  const validKid = assertValidKid(kid);
  const normalizedDevice = normalizeDeviceCode(deviceCode);
  if (!isValidDeviceCode(normalizedDevice)) {
    throw new Error('رمز الجهاز غير صالح أو يحتوي على خطأ إملائي (فشل فحص رقم التحقق)');
  }
  const normalizedPlan = String(plan || '').trim().toUpperCase();
  if (normalizedPlan !== 'LIFETIME' && normalizedPlan !== 'TRIAL') {
    throw new Error('نوع الخطة يجب أن يكون LIFETIME أو TRIAL');
  }

  const payload = {
    v: 1,
    kid: validKid,
    product: PRODUCT_SMARTLEDGER,
    type: 'LOCAL',
    licenseId: String(licenseId).trim(),
    deviceCode: normalizedDevice,
    plan: normalizedPlan,
    iat: Math.floor(iatMs)
  };

  if (normalizedPlan === 'TRIAL') {
    const days = Number(trialDays);
    if (!Number.isFinite(days) || days < 1 || days > 3650) {
      throw new Error('مدة التجربة يجب أن تكون بين 1 و 3650 يوماً');
    }
    payload.trialEndsAt = payload.iat + Math.round(days) * 24 * 60 * 60 * 1000;
  }

  const encodedPayload = base64UrlEncode(Buffer.from(JSON.stringify(payload), 'utf8'));
  const signingInput = `${SLK1_PREFIX}.${encodedPayload}`;

  const signature = crypto.sign('sha256', Buffer.from(signingInput, 'utf8'), {
    key: privateKeyPem,
    dsaEncoding: 'ieee-p1363'
  });

  if (signature.length !== 64) {
    throw new Error('فشل توليد توقيع ECDSA P-256 بصيغة 64 بايت');
  }

  const token = `${signingInput}.${base64UrlEncode(signature)}`;
  return { token, payload };
}

export function verifyLocalToken({ token, publicKeyPem, expectedDeviceCode = null, nowMs = Date.now() }) {
  const clean = sanitizeToken(token);
  const parts = clean.split('.');
  if (parts.length !== 3 || parts[0] !== SLK1_PREFIX || parts.some((p) => !p)) {
    return { valid: false, error: 'صيغة كود التفعيل غير مكتملة أو غير صالحة' };
  }
  let payload;
  let sigBytes;
  try {
    payload = JSON.parse(base64UrlDecode(parts[1]).toString('utf8'));
    sigBytes = base64UrlDecode(parts[2]);
  } catch {
    return { valid: false, error: 'تعذر فك ترميز محتوى الرمز' };
  }
  if (!payload || typeof payload !== 'object') {
    return { valid: false, error: 'محتوى كود التفعيل غير صالح' };
  }
  const signingInput = Buffer.from(`${parts[0]}.${parts[1]}`, 'utf8');
  const dsaEncoding = sigBytes.length === 64 ? 'ieee-p1363' : 'der';
  let sigOk = false;
  try {
    sigOk = crypto.verify('sha256', signingInput, { key: publicKeyPem, dsaEncoding }, sigBytes);
  } catch {
    sigOk = false;
  }
  if (!sigOk) {
    return { valid: false, error: 'توقيع الترخيص غير صالح أو لا يطابق المفتاح العام' };
  }
  if (payload.product !== PRODUCT_SMARTLEDGER) {
    return { valid: false, error: 'الترخيص يخص منتجاً آخر' };
  }
  if (String(payload.type || '').toUpperCase() !== 'LOCAL') {
    return { valid: false, error: 'نوع الترخيص لا يطابق الصيغة المحلية' };
  }
  if (!Number.isInteger(payload.v) || payload.v < 1 || !payload.licenseId || !(payload.iat > 0)) {
    return { valid: false, error: 'حقول الترخيص الأساسية ناقصة' };
  }
  if (!isValidDeviceCode(payload.deviceCode)) {
    return { valid: false, error: 'رمز الجهاز داخل الترخيص غير صالح' };
  }
  if (expectedDeviceCode && normalizeDeviceCode(expectedDeviceCode) !== normalizeDeviceCode(payload.deviceCode)) {
    return { valid: false, error: 'الترخيص مخصص لجهاز آخر' };
  }
  const plan = String(payload.plan || '').toUpperCase();
  if (plan === 'TRIAL') {
    if (!(payload.trialEndsAt > payload.iat)) {
      return { valid: false, error: 'تاريخ انتهاء الفترة التجريبية غير صالح' };
    }
    if (nowMs >= payload.trialEndsAt) {
      return { valid: false, error: 'انتهت مدة هذا الترخيص التجريبي', payload, expired: true };
    }
  } else if (plan !== 'LIFETIME') {
    return { valid: false, error: 'خطة الترخيص غير معروفة' };
  }
  return { valid: true, payload };
}

export function formatWhatsAppMessage({ token, customerName = '', plan = 'LIFETIME', trialDays = 7, deviceCode }) {
  const greeting = customerName.trim() ? `مرحباً ${customerName.trim()}،` : 'مرحباً بك،';
  const planLabel = plan === 'TRIAL'
    ? `تجريبي لمدة ${trialDays} يوماً`
    : 'دائم (مدى الحياة)';
  return [
    greeting,
    `تم إصدار رمز تفعيل تطبيق «الدفتر الذكي» بنجاح.`,
    `• الباقة: ${planLabel}`,
    `• رمز الجهاز: ${normalizeDeviceCode(deviceCode)}`,
    '',
    'انسخ الكود التالي والصقه داخل شاشة التفعيل في التطبيق:',
    token
  ].join('\n');
}

function writeAtomic(filePath, content, mode = 0o600) {
  fs.mkdirSync(path.dirname(filePath), { recursive: true });
  const tmp = `${filePath}.${crypto.randomBytes(4).toString('hex')}.tmp`;
  fs.writeFileSync(tmp, content, { encoding: 'utf8', mode });
  fs.renameSync(tmp, filePath);
}

export function createLocalStorage(baseDir) {
  const keysDir = path.join(baseDir, 'keys');
  const dataDir = path.join(baseDir, 'data');
  const registryPath = path.join(dataDir, 'registry.json');

  return {
    keysDir,
    registryPath,
    listKeys() {
      if (!fs.existsSync(keysDir)) return [];
      const kids = new Set();
      for (const file of fs.readdirSync(keysDir)) {
        const m = /^(LOCAL[A-Z0-9_-]+)\.(private|public)\.pem$/.exec(file);
        if (m) kids.add(m[1]);
      }
      return Array.from(kids).sort().map((kid) => {
        const pubPath = path.join(keysDir, `${kid}.public.pem`);
        const privPath = path.join(keysDir, `${kid}.private.pem`);
        const hasPublic = fs.existsSync(pubPath);
        const hasPrivate = fs.existsSync(privPath);
        const publicKeyPem = hasPublic ? fs.readFileSync(pubPath, 'utf8') : '';
        return {
          kid,
          hasPublic,
          hasPrivate,
          fingerprint: hasPublic ? computePublicKeyFingerprint(publicKeyPem) : '',
          keyringSnippet: hasPublic ? `# kid: ${kid}\n${publicKeyPem.trim()}\n` : ''
        };
      });
    },
    saveKeyPair(pair) {
      const validKid = assertValidKid(pair.kid);
      const privPath = path.join(keysDir, `${validKid}.private.pem`);
      const pubPath = path.join(keysDir, `${validKid}.public.pem`);
      if (fs.existsSync(privPath) || fs.existsSync(pubPath)) {
        throw new Error(`المفتاح ${validKid} موجود مسبقاً؛ اختر معرّفاً جديداً (مثل LOCAL3) لتجنب استبدال مفتاح مستخدم.`);
      }
      writeAtomic(privPath, pair.privateKeyPem, 0o600);
      writeAtomic(pubPath, pair.publicKeyPem, 0o644);
      return { privPath, pubPath };
    },
    loadPrivateKey(kid) {
      const validKid = assertValidKid(kid);
      const privPath = path.join(keysDir, `${validKid}.private.pem`);
      if (!fs.existsSync(privPath)) {
        throw new Error(`المفتاح الخاص للمعرّف ${validKid} غير موجود محلياً`);
      }
      return fs.readFileSync(privPath, 'utf8');
    },
    loadPublicKey(kid) {
      const validKid = assertValidKid(kid);
      const pubPath = path.join(keysDir, `${validKid}.public.pem`);
      if (!fs.existsSync(pubPath)) {
        throw new Error(`المفتاح العام للمعرّف ${validKid} غير موجود محلياً`);
      }
      return fs.readFileSync(pubPath, 'utf8');
    },
    listIssued() {
      if (!fs.existsSync(registryPath)) return [];
      try {
        const parsed = JSON.parse(fs.readFileSync(registryPath, 'utf8'));
        return Array.isArray(parsed) ? parsed : [];
      } catch (err) {
        console.warn(`Warning: failed to read ${registryPath}: ${err.message}`);
        return [];
      }
    },
    appendIssued(entry) {
      const items = this.listIssued();
      items.unshift(entry);
      writeAtomic(registryPath, JSON.stringify(items, null, 2), 0o600);
      return entry;
    }
  };
}
