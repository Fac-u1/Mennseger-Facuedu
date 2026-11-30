const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('desktopPlatform', {
  platform: process.platform,
  arch: process.arch,
  openExternal: (url) => ipcRenderer.invoke('open-external-url', url),
  copyText: (text) => ipcRenderer.invoke('copy-text', text),
  listLocalAccounts: () => ipcRenderer.invoke('list-local-accounts'),
  getActiveAccount: () => ipcRenderer.invoke('get-active-account'),
  registerLocalAccount: (payload) => ipcRenderer.invoke('register-local-account', payload),
  loginLocalAccount: (payload) => ipcRenderer.invoke('login-local-account', payload),
  registerStudyAccount: (payload) => ipcRenderer.invoke('register-study-account', payload),
  updateStudyCampus: (payload) => ipcRenderer.invoke('update-study-campus', payload),
  logoutLocalAccount: () => ipcRenderer.invoke('logout-local-account'),
  loadAccountState: (uid) => ipcRenderer.invoke('load-account-state', uid),
  saveAccountState: (payload) => ipcRenderer.invoke('save-account-state', payload),
  setNotificationPreference: (payload) => ipcRenderer.invoke('set-notification-preference', payload),
  showDesktopNotification: (payload) => ipcRenderer.invoke('show-desktop-notification', payload),
  onNotificationClick: (handler) => {
    if (typeof handler !== 'function') return () => {};
    const listener = (_, chatId) => handler(chatId);
    ipcRenderer.on('focus-chat-from-notification', listener);
    return () => ipcRenderer.removeListener('focus-chat-from-notification', listener);
  },
  inspectZipDialog: (extensions) => ipcRenderer.invoke('inspect-zip-dialog', extensions),
  extractZipEntryDialog: (payload) => ipcRenderer.invoke('extract-zip-entry-dialog', payload)
});
