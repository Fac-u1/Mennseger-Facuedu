const { app, BrowserWindow, Notification, clipboard, dialog, ipcMain, session, shell } = require('electron');
const path = require('path');
const { inspectZipArchive, extractZipInstaller } = require('./zipExtractor');
const {
  listSavedAccounts,
  getActiveAccount,
  registerAccount,
  loginAccount,
  registerOrLoginStudyAccount,
  updateStudyCampus,
  logoutAccount,
  loadAccountState,
  saveAccountState
} = require('./accountStore');

if (process.platform === 'win32') {
  app.setAppUserModelId('com.aistudio.facuedumennseger.kqzmxp');
}

let mainWindow = null;
let pushNotificationsEnabled = true;

function sanitizeNotificationText(raw, fallback, maxLen) {
  const cleaned = String(raw || '')
    .replace(/[\u0000-\u001F\u007F]/g, ' ')
    .trim();
  return (cleaned || fallback).slice(0, maxLen);
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1180,
    height: 780,
    minWidth: 860,
    minHeight: 620,
    backgroundColor: '#0A1017',
    title: 'Facuedu.uy Mennseger',
    icon: path.join(__dirname, 'build', 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });

  mainWindow.removeMenu();
  mainWindow.loadFile(path.join(__dirname, 'index.html'));

  session.defaultSession.setPermissionRequestHandler((_, permission, callback) => {
    if (permission === 'media' || permission === 'clipboard-sanitized-write' || permission === 'notifications') {
      callback(true);
    } else {
      callback(false);
    }
  });

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith('https://') || url.startsWith('http://')) {
      shell.openExternal(url);
    }
    return { action: 'deny' };
  });

  mainWindow.on('closed', async () => {
    try {
      await session.defaultSession.clearStorageData();
    } catch (_) {
      // Ignore cleanup errors on shutdown
    }
    mainWindow = null;
  });
}

ipcMain.handle('open-external-url', async (_, url) => {
  if (typeof url === 'string' && (url.startsWith('https://') || url.startsWith('http://'))) {
    await shell.openExternal(url);
    return true;
  }
  return false;
});

ipcMain.handle('copy-text', (_, text) => {
  if (typeof text === 'string') {
    clipboard.writeText(text);
    return true;
  }
  return false;
});

ipcMain.handle('list-local-accounts', () => {
  return listSavedAccounts(app.getPath('userData'));
});

ipcMain.handle('get-active-account', () => {
  return getActiveAccount(app.getPath('userData'));
});

ipcMain.handle('register-local-account', (_, payload) => {
  return registerAccount(app.getPath('userData'), payload?.name, payload?.password);
});

ipcMain.handle('login-local-account', (_, payload) => {
  return loginAccount(app.getPath('userData'), payload?.name, payload?.password);
});

ipcMain.handle('register-study-account', (_, payload) => {
  return registerOrLoginStudyAccount(app.getPath('userData'), payload?.name, payload?.campusId);
});

ipcMain.handle('update-study-campus', (_, payload) => {
  return updateStudyCampus(app.getPath('userData'), payload?.uid, payload?.campusId);
});

ipcMain.handle('logout-local-account', () => {
  return logoutAccount(app.getPath('userData'));
});

ipcMain.handle('load-account-state', (_, uid) => {
  return loadAccountState(app.getPath('userData'), uid);
});

ipcMain.handle('save-account-state', (_, payload) => {
  if (typeof payload?.state?.securitySettings?.pushNotificationsEnabled === 'boolean') {
    pushNotificationsEnabled = payload.state.securitySettings.pushNotificationsEnabled;
  }
  return saveAccountState(app.getPath('userData'), payload?.uid, payload?.state);
});

ipcMain.handle('set-notification-preference', (_, payload) => {
  pushNotificationsEnabled = Boolean(payload?.enabled);
  return {
    enabled: pushNotificationsEnabled,
    supported: Notification.isSupported()
  };
});

ipcMain.handle('show-desktop-notification', (_, payload) => {
  if (!pushNotificationsEnabled) {
    return { shown: false, reason: 'disabled' };
  }
  if (!Notification.isSupported()) {
    return { shown: false, reason: 'unsupported' };
  }
  const title = sanitizeNotificationText(payload?.title, 'Nuevo mensaje en Facuedu.uy Mennseger', 80);
  const body = sanitizeNotificationText(payload?.body, 'Tenés un mensaje nuevo cifrado E2EE.', 160);
  const chatId = typeof payload?.chatId === 'string' ? payload.chatId.slice(0, 64) : '';

  const notif = new Notification({
    title,
    body,
    icon: path.join(__dirname, 'build', 'icon.png'),
    silent: false
  });
  notif.on('click', () => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      if (mainWindow.isMinimized()) mainWindow.restore();
      mainWindow.focus();
      if (chatId) {
        mainWindow.webContents.send('focus-chat-from-notification', chatId);
      }
    }
  });
  notif.show();
  return { shown: true };
});

ipcMain.handle('inspect-zip-dialog', async (_, filterExtensions) => {
  const result = await dialog.showOpenDialog(mainWindow, {
    title: 'Seleccionar archivo .ZIP de GitHub Actions',
    properties: ['openFile'],
    filters: [{ name: 'Archivos ZIP', extensions: ['zip'] }]
  });
  if (result.canceled || !result.filePaths || result.filePaths.length === 0) {
    return { canceled: true };
  }
  const zipPath = result.filePaths[0];
  try {
    const scanned = inspectZipArchive(zipPath, filterExtensions);
    return {
      canceled: false,
      zipPath,
      archiveName: scanned.archiveName,
      entries: scanned.entries
    };
  } catch (err) {
    return {
      canceled: false,
      error: err.message || 'No se pudo analizar el archivo .ZIP.'
    };
  }
});

ipcMain.handle('extract-zip-entry-dialog', async (_, payload) => {
  if (!payload || !payload.zipPath || !payload.entryPath || !payload.fileName) {
    return { canceled: true, error: 'Datos incompletos para extraer.' };
  }
  const saveResult = await dialog.showSaveDialog(mainWindow, {
    title: `Guardar ${payload.fileName}`,
    defaultPath: payload.fileName
  });
  if (saveResult.canceled || !saveResult.filePath) {
    return { canceled: true };
  }
  try {
    const writtenBytes = extractZipInstaller(payload.zipPath, payload.entryPath, saveResult.filePath);
    return {
      canceled: false,
      savedPath: saveResult.filePath,
      writtenBytes
    };
  } catch (err) {
    return {
      canceled: false,
      error: err.message || 'No se pudo extraer el instalador del .ZIP.'
    };
  }
});

app.whenReady().then(() => {
  createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createWindow();
    }
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});
