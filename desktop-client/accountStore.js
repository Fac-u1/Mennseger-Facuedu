const crypto = require('crypto');
const fs = require('fs');
const path = require('path');

const ACCOUNTS_FILENAME = 'facuedu-accounts.json';
const SALT_BYTES = 16;
const KEY_LEN = 64;

function normalizeName(name) {
  return String(name || '').trim().toLowerCase();
}

function sanitizeUid(uid) {
  return String(uid || '').replace(/[^a-zA-Z0-9_-]/g, '_');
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
  return {
    uid: account.uid,
    displayName: account.displayName,
    createdAt: account.createdAt
  };
}

function listSavedAccounts(userDataDir) {
  const store = readStore(userDataDir);
  return store.accounts.map((a) => ({
    uid: a.uid,
    displayName: a.displayName,
    createdAt: a.createdAt
  }));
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
  if (store.accounts.some((a) => a.normalizedName === normalized)) {
    return {
      ok: false,
      error: 'Ya existe una cuenta guardada con ese nombre. Cambiá a Iniciar sesión.'
    };
  }

  const saltHex = crypto.randomBytes(SALT_BYTES).toString('hex');
  const hashHex = hashPassword(password, saltHex).toString('hex');
  const uid = `acct_${crypto.randomUUID().replace(/-/g, '').slice(0, 12)}`;
  const newAccount = {
    uid,
    normalizedName: normalized,
    displayName,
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
  const target = store.accounts.find((a) => a.normalizedName === normalized);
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

  store.activeUid = target.uid;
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
  listSavedAccounts,
  getActiveAccount,
  registerAccount,
  loginAccount,
  logoutAccount,
  loadAccountState,
  saveAccountState
};
