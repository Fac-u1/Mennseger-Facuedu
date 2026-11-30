const crypto = require('crypto');
const fs = require('fs');
const path = require('path');

const ACCOUNTS_FILENAME = 'facuedu-accounts.json';
const SALT_BYTES = 16;
const KEY_LEN = 64;

const ACCOUNT_KIND_STANDARD = 'standard';
const ACCOUNT_KIND_STUDY = 'santa_elena_study';
const VALID_CAMPUSES = new Set(['montevideo_malvin', 'lagomar']);

function normalizeName(name) {
  return String(name || '').trim().toLowerCase();
}

function sanitizeUid(uid) {
  return String(uid || '').replace(/[^a-zA-Z0-9_-]/g, '_');
}

function digitsOnly(raw) {
  return String(raw || '').replace(/\D/g, '');
}

function formatShortPhoneNumber(nineDigits) {
  const clean = digitsOnly(nineDigits).slice(0, 9);
  if (clean.length <= 3) return clean;
  if (clean.length <= 6) return `${clean.slice(0, 3)} ${clean.slice(3)}`;
  return `${clean.slice(0, 3)} ${clean.slice(3, 6)} ${clean.slice(6, 9)}`;
}

function normalizeShortNumberOrNull(raw) {
  const digits = digitsOnly(raw);
  if (digits.length === 9 && digits.startsWith('09')) {
    return formatShortPhoneNumber(digits);
  }
  if (digits.length === 8 && digits.startsWith('9')) {
    return formatShortPhoneNumber(`0${digits}`);
  }
  if (digits.length === 11 && digits.startsWith('598')) {
    return formatShortPhoneNumber(`0${digits.slice(3)}`);
  }
  return null;
}

function deriveShortPhoneNumber(seed) {
  const bytes = crypto.createHash('sha256').update(String(seed || 'facuedu')).digest();
  const thirdDigit = 1 + (bytes[0] % 9); // 091..099
  let mid = ((bytes[1] << 8) | bytes[2]) % 1000;
  if (mid < 100) mid += 100;
  const tail = ((bytes[3] << 8) | bytes[4]) % 1000;
  const raw = `09${thirdDigit}${String(mid).padStart(3, '0')}${String(tail).padStart(3, '0')}`;
  return formatShortPhoneNumber(raw);
}

function generateRandomShortPhoneNumber() {
  const third = 1 + crypto.randomInt(0, 9);
  const mid = 100 + crypto.randomInt(0, 900);
  const tail = crypto.randomInt(0, 1000);
  return formatShortPhoneNumber(`09${third}${String(mid).padStart(3, '0')}${String(tail).padStart(3, '0')}`);
}

function accountsFilePath(userDataDir) {
  return path.join(userDataDir, ACCOUNTS_FILENAME);
}

function accountStateFilePath(userDataDir, uid) {
  const dir = path.join(userDataDir, 'accounts');
  if (!fs.existsSync(dir)) {
    fs.mkdirSync(dir, { recursive: true });
  }
  return path.join(dir, `${sanitizeUid(uid)}.json`);
}

function readStore(userDataDir) {
  const filePath = accountsFilePath(userDataDir);
  if (!fs.existsSync(filePath)) {
    return { activeUid: null, accounts: [] };
  }
  try {
    const raw = fs.readFileSync(filePath, 'utf8');
    const parsed = JSON.parse(raw);
    const accounts = Array.isArray(parsed.accounts) ? parsed.accounts : [];
    const activeUid = typeof parsed.activeUid === 'string' ? parsed.activeUid : null;
    return { activeUid, accounts };
  } catch (_) {
    return { activeUid: null, accounts: [] };
  }
}

function writeStore(userDataDir, store) {
  if (!fs.existsSync(userDataDir)) {
    fs.mkdirSync(userDataDir, { recursive: true });
  }
  const target = accountsFilePath(userDataDir);
  const tmp = `${target}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(store, null, 2), 'utf8');
  fs.renameSync(tmp, target);
}

function hashPassword(password, saltHex) {
  const salt = Buffer.from(saltHex, 'hex');
  return crypto.scryptSync(String(password), salt, KEY_LEN, { N: 16384, r: 8, p: 1 });
}

function toPublicAccount(account) {
  const phoneNumber =
    normalizeShortNumberOrNull(account.phoneNumber) || deriveShortPhoneNumber(account.uid);
  const accountKind =
    account.accountKind === ACCOUNT_KIND_STUDY ? ACCOUNT_KIND_STUDY : ACCOUNT_KIND_STANDARD;
  const campusId =
    accountKind === ACCOUNT_KIND_STUDY && VALID_CAMPUSES.has(account.campusId)
      ? account.campusId
      : null;
  return {
    uid: account.uid,
    displayName: account.displayName,
    phoneNumber,
    accountKind,
    campusId,
    createdAt: account.createdAt
  };
}

function listSavedAccounts(userDataDir) {
  const store = readStore(userDataDir);
  return store.accounts.map(toPublicAccount);
}

function getActiveAccount(userDataDir) {
  const store = readStore(userDataDir);
  if (!store.activeUid) return null;
  const found = store.accounts.find((a) => a.uid === store.activeUid);
  return found ? toPublicAccount(found) : null;
}

function registerAccount(userDataDir, rawName, rawPassword) {
  const displayName = String(rawName || '').trim();
  const password = String(rawPassword || '');

  if (displayName.length < 2 || displayName.length > 50) {
    return { ok: false, error: 'Ingresá un nombre de entre 2 y 50 caracteres.' };
  }
  if (password.length < 4 || password.length > 128) {
    return { ok: false, error: 'La contraseña debe tener entre 4 y 128 caracteres.' };
  }

  const normalized = normalizeName(displayName);
  const store = readStore(userDataDir);
  if (
    store.accounts.some(
      (a) => a.normalizedName === normalized && a.accountKind !== ACCOUNT_KIND_STUDY
    )
  ) {
    return {
      ok: false,
      error: 'Ya existe una cuenta guardada con ese nombre. Cambiá a Iniciar sesión.'
    };
  }

  const saltHex = crypto.randomBytes(SALT_BYTES).toString('hex');
  const hashHex = hashPassword(password, saltHex).toString('hex');
  const uid = `acct_${crypto.randomUUID().replace(/-/g, '').slice(0, 12)}`;
  const phoneNumber = generateRandomShortPhoneNumber();
  const newAccount = {
    uid,
    normalizedName: normalized,
    displayName,
    phoneNumber,
    accountKind: ACCOUNT_KIND_STANDARD,
    campusId: null,
    saltHex,
    passwordHashHex: hashHex,
    createdAt: Date.now()
  };

  store.accounts.unshift(newAccount);
  store.activeUid = uid;
  writeStore(userDataDir, store);

  return { ok: true, account: toPublicAccount(newAccount) };
}

function loginAccount(userDataDir, rawName, rawPassword) {
  const displayName = String(rawName || '').trim();
  const password = String(rawPassword || '');

  if (!displayName) {
    return { ok: false, error: 'Ingresá tu nombre de cuenta.' };
  }
  if (!password) {
    return { ok: false, error: 'Ingresá tu contraseña.' };
  }

  const normalized = normalizeName(displayName);
  const store = readStore(userDataDir);
  const target = store.accounts.find(
    (a) => a.normalizedName === normalized && a.accountKind !== ACCOUNT_KIND_STUDY
  );
  if (!target) {
    return {
      ok: false,
      error: 'No encontramos una cuenta con ese nombre. Creá una en "Nueva cuenta".'
    };
  }

  const expectedBuf = Buffer.from(target.passwordHashHex, 'hex');
  const actualBuf = hashPassword(password, target.saltHex);
  if (expectedBuf.length !== actualBuf.length || !crypto.timingSafeEqual(expectedBuf, actualBuf)) {
    return { ok: false, error: 'Contraseña incorrecta.' };
  }

  if (!normalizeShortNumberOrNull(target.phoneNumber)) {
    target.phoneNumber = deriveShortPhoneNumber(target.uid);
  }
  store.activeUid = target.uid;
  writeStore(userDataDir, store);
  return { ok: true, account: toPublicAccount(target) };
}

function registerOrLoginStudyAccount(userDataDir, rawName, campusId) {
  const displayName = String(rawName || '').trim();
  if (displayName.length < 2 || displayName.length > 50) {
    return { ok: false, error: 'Ingresá tu nombre (entre 2 y 50 caracteres).' };
  }
  if (!VALID_CAMPUSES.has(campusId)) {
    return { ok: false, error: 'Elegí en cuál local del Colegio Santa Elena estás.' };
  }

  const normalized = normalizeName(displayName);
  const store = readStore(userDataDir);
  const existing = store.accounts.find(
    (a) => a.accountKind === ACCOUNT_KIND_STUDY && a.normalizedName === normalized
  );

  if (existing) {
    existing.displayName = displayName;
    existing.campusId = campusId;
    if (!normalizeShortNumberOrNull(existing.phoneNumber)) {
      existing.phoneNumber = deriveShortPhoneNumber(existing.uid);
    }
    store.activeUid = existing.uid;
    writeStore(userDataDir, store);
    return { ok: true, account: toPublicAccount(existing) };
  }

  const uid = `study_${crypto.randomUUID().replace(/-/g, '').slice(0, 12)}`;
  const created = {
    uid,
    normalizedName: normalized,
    displayName,
    phoneNumber: generateRandomShortPhoneNumber(),
    accountKind: ACCOUNT_KIND_STUDY,
    campusId,
    saltHex: '',
    passwordHashHex: '',
    createdAt: Date.now()
  };

  store.accounts.unshift(created);
  store.activeUid = uid;
  writeStore(userDataDir, store);
  return { ok: true, account: toPublicAccount(created) };
}

function updateStudyCampus(userDataDir, uid, campusId) {
  if (!VALID_CAMPUSES.has(campusId)) {
    return { ok: false, error: 'Local de Santa Elena inválido.' };
  }
  const store = readStore(userDataDir);
  const target = store.accounts.find((a) => a.uid === uid && a.accountKind === ACCOUNT_KIND_STUDY);
  if (!target) {
    return { ok: false, error: 'Cuenta Estudio no encontrada.' };
  }
  target.campusId = campusId;
  writeStore(userDataDir, store);
  return { ok: true, account: toPublicAccount(target) };
}

function logoutAccount(userDataDir) {
  const store = readStore(userDataDir);
  store.activeUid = null;
  writeStore(userDataDir, store);
  return { ok: true };
}

function loadAccountState(userDataDir, uid) {
  if (!uid || String(uid).startsWith('guest_')) return null;
  const filePath = accountStateFilePath(userDataDir, uid);
  if (!fs.existsSync(filePath)) return null;
  try {
    const parsed = JSON.parse(fs.readFileSync(filePath, 'utf8'));
    if (parsed && typeof parsed === 'object') {
      const enabled = parsed.securitySettings?.pushNotificationsEnabled;
      parsed.securitySettings = {
        pushNotificationsEnabled: typeof enabled === 'boolean' ? enabled : true
      };
    }
    return parsed;
  } catch (_) {
    return null;
  }
}

function saveAccountState(userDataDir, uid, state) {
  if (!uid || String(uid).startsWith('guest_')) return false;
  const store = readStore(userDataDir);
  if (!store.accounts.some((a) => a.uid === uid)) return false;

  const existing = loadAccountState(userDataDir, uid) || {};
  const nextState = {
    ...existing,
    ...(state || {}),
    securitySettings: {
      pushNotificationsEnabled:
        typeof state?.securitySettings?.pushNotificationsEnabled === 'boolean'
          ? state.securitySettings.pushNotificationsEnabled
          : typeof existing?.securitySettings?.pushNotificationsEnabled === 'boolean'
            ? existing.securitySettings.pushNotificationsEnabled
            : true
    }
  };

  const filePath = accountStateFilePath(userDataDir, uid);
  const tmp = `${filePath}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(nextState, null, 2), 'utf8');
  fs.renameSync(tmp, filePath);
  return true;
}

module.exports = {
  ACCOUNT_KIND_STANDARD,
  ACCOUNT_KIND_STUDY,
  listSavedAccounts,
  getActiveAccount,
  registerAccount,
  loginAccount,
  registerOrLoginStudyAccount,
  updateStudyCampus,
  logoutAccount,
  loadAccountState,
  saveAccountState,
  formatShortPhoneNumber,
  normalizeShortNumberOrNull,
  deriveShortPhoneNumber,
  generateRandomShortPhoneNumber
};
