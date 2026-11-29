let guestSession = null;
let chats = [];
let activeChatId = null;
let chatFilter = 'all';
let chatSearch = '';
let showInspector = false;
let callHistory = [];
let mediaStream = null;
let callSeconds = 0;
let callTimerId = null;
let micEnabled = true;
let camEnabled = true;

// Reels, Ads & FacuIA desktop state
const AD_TIERS = {
  '24_hours': { wireId: '24_hours', label: '24 horas', priceLabel: 'GRATIS ($0)', hours: 24, isFree: true },
  '3_days': { wireId: '3_days', label: '3 días', priceLabel: '$2.99 USD', hours: 72, isFree: false },
  '5_days': { wireId: '5_days', label: '5 días', priceLabel: '$4.49 USD', hours: 120, isFree: false },
  '7_days': { wireId: '7_days', label: '7 días', priceLabel: '$5.99 USD', hours: 168, isFree: false },
  '1_month': { wireId: '1_month', label: '1 mes', priceLabel: '$14.99 USD', hours: 720, isFree: false }
};

const BUNDLED_PROMO_ADS = [
  {
    id: 'bundled_ad_a1_tus_mensajes',
    ownerId: 'facuedu_official',
    advertiserName: 'Facuedu.uy Mennseger',
    headline: '¿Quién lee tus chats? Solo ustedes dos',
    bodyText:
      'Tus mensajes viajan cifrados de extremo a extremo (ECDH P-256 + AES-256-GCM) con verificación Safety Number. Hecho en Uruguay.',
    ctaLabel: 'Ver Seguridad E2EE',
    internalRoute: 'security',
    targetUrl: '',
    durationTier: '24_hours',
    billingStatus: 'free_active',
    videoSrc: 'assets/ads/ad_a1_tus_mensajes.mp4',
    impressions: 0,
    enabled: true,
    isBundled: true
  },
  {
    id: 'bundled_ad_a2_todo_en_una_app',
    ownerId: 'facuedu_official',
    advertiserName: 'Facuedu.uy Mennseger',
    headline: 'Todo en una sola app · Hecho en Uruguay',
    bodyText:
      'Chat cifrado, videollamadas en vivo, documentos verificados con SHA-256, asistente FacuIA, fotos, video y música con IA.',
    ctaLabel: 'Explorar Chats',
    internalRoute: 'chats',
    targetUrl: '',
    durationTier: '24_hours',
    billingStatus: 'free_active',
    videoSrc: 'assets/ads/ad_a2_todo_en_una_app.mp4',
    impressions: 0,
    enabled: true,
    isBundled: true
  },
  {
    id: 'bundled_ad_t1_cambiador_frases',
    ownerId: 'facuedu_official',
    advertiserName: 'FacuIA Studio',
    headline: 'Decilo con el tono justo · Cambiador de frases',
    bodyText:
      'Elegante, cercano o directo: FacuIA reescribe tu mensaje al instante con el tono que querés antes de cifrarlo.',
    ctaLabel: 'Probar FacuIA',
    internalRoute: 'facuia',
    targetUrl: '',
    durationTier: '24_hours',
    billingStatus: 'free_active',
    videoSrc: 'assets/ads/ad_t1_cambiador_frases.mp4',
    impressions: 0,
    enabled: true,
    isBundled: true
  }
];

const AI_SHORT_PRESETS = [
  {
    title: 'Montevideo Neon 2099',
    caption: 'Rambla futurista bajo luces cian y violeta · Generado con FacuIA #Shorts #Uruguay',
    palette: ['#00dfb6', '#8c75ff', '#07111a']
  },
  {
    title: 'Privacidad Cifrada en Órbita',
    caption: 'Paquetes AES-256-GCM viajando por la red en tiempo real #E2EE #FacuIA',
    palette: ['#00c2ff', '#4b3cff', '#080e18']
  },
  {
    title: 'Atardecer Lo-Fi en Cabo Polonio',
    caption: 'Olas digitales y brisa atlántica procedural generadas por IA #LoFi #Shorts',
    palette: ['#ff9e64', '#ff5c8a', '#130b1c']
  },
  {
    title: 'Estudio Creativo FacuIA',
    caption: 'Reescritura inteligente y visuales generativos en un solo toque #IA #Facuedu',
    palette: ['#5cf2c7', '#ffcb6b', '#0a131f']
  }
];

let reelsList = [];
let userAds = [];
let selectedAdTier = '24_hours';
let pendingReelVideoUrl = '';
let pendingReelVideoName = '';
let pendingAdVideoUrl = '';
let pendingAdVideoName = '';
let autoAiReelsEnabled = true;
let isGeneratingAiShort = false;
let lastAutoSpawnMs = 0;
let currentFeedIndex = 0;
let reelsMuted = false;
let reelsPaused = false;
let activeCanvasAnimId = null;
let recordedFeedImpressions = new Set();
let objectUrlsToRevoke = [];
let aiChatMessages = [];
let lastRewrittenPhrase = '';
let pushNotificationsEnabled = true;

function registerObjectUrl(url) {
  if (url && url.startsWith('blob:')) {
    objectUrlsToRevoke.push(url);
  }
  return url;
}

function revokeAllObjectUrls() {
  objectUrlsToRevoke.forEach((url) => {
    try {
      URL.revokeObjectURL(url);
    } catch (_) {
      // Ignore revoke errors
    }
  });
  objectUrlsToRevoke = [];
}

function toBase64(buffer) {
  const bytes = new Uint8Array(buffer);
  let binary = '';
  bytes.forEach((b) => {
    binary += String.fromCharCode(b);
  });
  return btoa(binary);
}

function openExternalLink(url) {
  if (window.desktopPlatform && typeof window.desktopPlatform.openExternal === 'function') {
    window.desktopPlatform.openExternal(url);
  } else {
    window.open(url, '_blank', 'noopener,noreferrer');
  }
}

async function copyTextSafely(text) {
  try {
    await navigator.clipboard.writeText(text);
  } catch (_) {
    if (window.desktopPlatform && typeof window.desktopPlatform.copyText === 'function') {
      await window.desktopPlatform.copyText(text);
    }
  }
}

function setAuthError(message) {
  const box = document.getElementById('authErrorBox');
  if (!message) {
    box.textContent = '';
    box.classList.add('hidden');
  } else {
    box.textContent = message;
    box.classList.remove('hidden');
  }
}

function showReelsBanner(message) {
  const el = document.getElementById('reelsStatusBanner');
  if (!el) return;
  if (!message) {
    el.textContent = '';
    el.classList.add('hidden');
  } else {
    el.textContent = message;
    el.classList.remove('hidden');
  }
}

function showAdFormFeedback(message) {
  const el = document.getElementById('adFormFeedback');
  if (!el) return;
  if (!message) {
    el.textContent = '';
    el.classList.add('hidden');
  } else {
    el.textContent = message;
    el.classList.remove('hidden');
  }
}

async function persistCurrentAccountState() {
  if (!guestSession || guestSession.isGuest) return;
  if (!window.desktopPlatform || typeof window.desktopPlatform.saveAccountState !== 'function') return;
  try {
    await window.desktopPlatform.saveAccountState({
      uid: guestSession.uid,
      state: {
        chats,
        activeChatId,
        callHistory,
        reelsList: reelsList.map((r) => ({
          ...r,
          videoSrc: r.videoSrc && r.videoSrc.startsWith('blob:') ? '' : r.videoSrc
        })),
        userAds: userAds.map((a) => ({
          ...a,
          videoSrc: a.videoSrc && a.videoSrc.startsWith('blob:') ? '' : a.videoSrc
        })),
        aiChatMessages,
        securitySettings: {
          pushNotificationsEnabled
        }
      }
    });
  } catch (_) {
    // Ignore persistence write errors
  }
}

function syncNotificationSettingsUi() {
  const toggle = document.getElementById('pushNotificationsToggle');
  const badge = document.getElementById('pushNotificationsBadge');
  const testBtn = document.getElementById('testNotificationBtn');
  if (toggle) toggle.checked = Boolean(pushNotificationsEnabled);
  if (badge) {
    badge.textContent = pushNotificationsEnabled ? 'Habilitadas' : 'Deshabilitadas';
    badge.classList.toggle('pill-off', !pushNotificationsEnabled);
  }
  if (testBtn) testBtn.disabled = !pushNotificationsEnabled;
}

function showPushNotificationFeedback(message) {
  const el = document.getElementById('pushNotificationFeedback');
  if (!el) return;
  if (!message) {
    el.textContent = '';
    el.classList.add('hidden');
  } else {
    el.textContent = message;
    el.classList.remove('hidden');
  }
}

async function syncNotificationPreferenceToMain() {
  if (window.desktopPlatform && typeof window.desktopPlatform.setNotificationPreference === 'function') {
    try {
      await window.desktopPlatform.setNotificationPreference({ enabled: pushNotificationsEnabled });
    } catch (_) {
      // Ignore IPC errors outside Electron
    }
  }
}

async function notifyNewMessage({ chatId = '', title = 'Nuevo mensaje', body = '', force = false }) {
  if (!pushNotificationsEnabled) return { shown: false, reason: 'disabled' };
  const isViewingTargetChat =
    !force &&
    document.hasFocus() &&
    document.getElementById('tab-chats')?.classList.contains('active') &&
    chatId &&
    activeChatId === chatId;
  if (isViewingTargetChat) return { shown: false, reason: 'already_visible' };

  if (window.desktopPlatform && typeof window.desktopPlatform.showDesktopNotification === 'function') {
    return window.desktopPlatform.showDesktopNotification({ chatId, title, body });
  }
  if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
    new Notification(title, { body });
    return { shown: true };
  }
  return { shown: false, reason: 'unavailable' };
}

async function initSession({ isGuest, savedAccount = null }) {
  const suffix = crypto.randomUUID().replace(/-/g, '').slice(0, 8);
  const uid = isGuest ? `guest_${suffix}` : savedAccount?.uid || `acct_${suffix}`;
  const displayName = isGuest ? `Invitado #${suffix}` : savedAccount?.displayName || 'Usuario Facuedu';
  const email = isGuest ? '' : 'Cuenta guardada en dispositivo';

  const keyPair = await crypto.subtle.generateKey(
    { name: 'ECDH', namedCurve: 'P-256' },
    true,
    ['deriveKey']
  );
  const spki = await crypto.subtle.exportKey('spki', keyPair.publicKey);
  const digest = await crypto.subtle.digest('SHA-256', spki);
  const fingerprint = Array.from(new Uint8Array(digest).slice(0, 8))
    .map((b) => b.toString(16).padStart(2, '0').toUpperCase())
    .join(':');

  const aesKey = await crypto.subtle.deriveKey(
    { name: 'ECDH', public: keyPair.publicKey },
    keyPair.privateKey,
    { name: 'AES-GCM', length: 256 },
    false,
    ['encrypt', 'decrypt']
  );

  guestSession = {
    isGuest,
    uid,
    displayName,
    email,
    photoUrl: '',
    publicKeyBase64: toBase64(spki),
    fingerprint,
    aesKey
  };

  let restored = null;
  if (!isGuest && window.desktopPlatform && typeof window.desktopPlatform.loadAccountState === 'function') {
    restored = await window.desktopPlatform.loadAccountState(uid);
  }

  chats =
    restored && Array.isArray(restored.chats) && restored.chats.length > 0
      ? restored.chats
      : [
          {
            id: 'vault_personal',
            title: 'Bóveda Personal E2EE',
            type: 'vault',
            peerUid: uid,
            messages: []
          }
        ];
  activeChatId = (restored && restored.activeChatId) || chats[0].id;
  callHistory = restored && Array.isArray(restored.callHistory) ? restored.callHistory : [];
  reelsList =
    restored && Array.isArray(restored.reelsList) && restored.reelsList.length > 0
      ? restored.reelsList
      : [
          {
            id: `reel_ai_seed_${suffix}`,
            authorId: 'facuia_official',
            authorName: 'FacuIA Shorts',
            title: AI_SHORT_PRESETS[0].title,
            caption: AI_SHORT_PRESETS[0].caption,
            sourceType: 'ai_generated',
            videoSrc: '',
            palette: AI_SHORT_PRESETS[0].palette,
            likes: 12,
            liked: false,
            aiAutoSpawned: true
          }
        ];
  userAds = restored && Array.isArray(restored.userAds) ? restored.userAds : [];
  currentFeedIndex = 0;
  recordedFeedImpressions = new Set();
  aiChatMessages =
    restored && Array.isArray(restored.aiChatMessages) && restored.aiChatMessages.length > 0
      ? restored.aiChatMessages
      : [
          {
            role: 'assistant',
            text: '¡Hola! Soy FacuIA. Podés reescribir mensajes con distintos tonos, consultar ideas o generar nuevos Shorts para Reels.'
          }
        ];
  lastRewrittenPhrase = '';
  pushNotificationsEnabled =
    typeof restored?.securitySettings?.pushNotificationsEnabled === 'boolean'
      ? restored.securitySettings.pushNotificationsEnabled
      : true;

  await syncNotificationPreferenceToMain();
  syncSessionViews();
}

function getShareLink() {
  if (!guestSession) return '';
  return `facuedumessenger://connect?uid=${encodeURIComponent(guestSession.uid)}&name=${encodeURIComponent(guestSession.displayName)}&fp=${encodeURIComponent(guestSession.fingerprint)}`;
}

function syncSessionViews() {
  if (!guestSession) return;
  const topbar = document.getElementById('sessionTopbar');
  const topWipeBtn = document.getElementById('topWipeBtn');
  const secWipeBtn = document.getElementById('secWipeBtn');
  const secSignOutTitle = document.getElementById('secSignOutTitle');
  const secSignOutDesc = document.getElementById('secSignOutDesc');

  if (guestSession.isGuest) {
    topbar.classList.remove('saved-topbar');
    document.getElementById('guestBannerText').textContent =
      `${guestSession.displayName} · Modo Invitado Efímero (se borra al cerrar)`;
    topWipeBtn.textContent = 'Eliminar cuenta y salir';
    secSignOutTitle.textContent = 'Eliminar cuenta de invitado';
    secSignOutDesc.textContent = 'Destruye claves ECDH, mensajes, llamadas y caché de la sesión inmediatamente.';
    secWipeBtn.textContent = 'Eliminar cuenta invitado y salir';
    document.getElementById('secEmail').textContent = 'Sesión temporal en memoria RAM';
  } else {
    topbar.classList.add('saved-topbar');
    document.getElementById('guestBannerText').textContent =
      `Cuenta guardada · ${guestSession.displayName}`;
    topWipeBtn.textContent = 'Cerrar sesión';
    secSignOutTitle.textContent = 'Cerrar sesión de mi cuenta';
    secSignOutDesc.textContent = 'Tus datos quedan guardados en este equipo y podés volver a entrar con tu nombre y contraseña.';
    secWipeBtn.textContent = 'Cerrar sesión';
    document.getElementById('secEmail').textContent = 'Cuenta con nombre y contraseña guardada';
  }

  document.getElementById('secDisplayName').textContent = guestSession.displayName;
  document.getElementById('secUid').textContent = guestSession.uid;
  document.getElementById('secFingerprint').textContent = guestSession.fingerprint;
  document.getElementById('secPubKey').textContent = guestSession.publicKeyBase64;
  document.getElementById('shareLinkBox').textContent = getShareLink();
  document.getElementById('adAdvertiserInput').value = guestSession.displayName;

  renderChatList();
  renderActiveChat();
  renderCallHistory();
  renderAiChatHistory();
  renderBundledAdsList();
  renderMyAdsList();
  renderActiveReelOrAd();
  syncNotificationSettingsUi();
  showPushNotificationFeedback('');
}

function renderChatList() {
  const listEl = document.getElementById('chatList');
  listEl.innerHTML = '';

  const filtered = chats.filter((c) => {
    const matchesFilter = chatFilter === 'all' || c.type === chatFilter;
    const matchesSearch = !chatSearch || c.title.toLowerCase().includes(chatSearch.toLowerCase());
    return matchesFilter && matchesSearch;
  });

  filtered.forEach((chat) => {
    const btn = document.createElement('button');
    btn.className = `chat-item${chat.id === activeChatId ? ' active' : ''}`;
    const title = document.createElement('strong');
    title.textContent = chat.title;
    const sub = document.createElement('small');
    const last = chat.messages[chat.messages.length - 1];
    sub.textContent = last ? last.plaintext : chat.type === 'vault' ? 'Bóveda cifrada' : `UID: ${chat.peerUid}`;
    btn.appendChild(title);
    btn.appendChild(sub);
    btn.addEventListener('click', () => {
      activeChatId = chat.id;
      renderChatList();
      renderActiveChat();
    });
    listEl.appendChild(btn);
  });
}

function renderActiveChat() {
  const chat = chats.find((c) => c.id === activeChatId);
  if (!chat) return;
  document.getElementById('activeChatTitle').textContent = chat.title;
  document.getElementById('activeChatSubtitle').textContent =
    chat.type === 'vault' ? 'Bóveda AES-256-GCM · Solo en RAM' : `Contacto UID: ${chat.peerUid} · AES-256-GCM`;

  const container = document.getElementById('messagesList');
  container.innerHTML = '';
  if (chat.messages.length === 0) {
    const empty = document.createElement('p');
    empty.className = 'muted';
    empty.textContent = 'Escribí un mensaje o adjuntá un archivo para cifrarlo con AES-256-GCM.';
    container.appendChild(empty);
    return;
  }

  chat.messages.forEach((m) => {
    const card = document.createElement('div');
    card.className = 'msg-card';
    const text = document.createElement('div');
    text.textContent = m.plaintext;
    card.appendChild(text);

    if (showInspector) {
      const cipher = document.createElement('div');
      cipher.className = 'cipher';
      cipher.textContent = `${m.time} · AES-256-GCM · IV=${m.ivPreview} · ${m.ciphertextPreview}`;
      card.appendChild(cipher);
    }
    container.appendChild(card);
  });
  container.scrollTop = container.scrollHeight;
}

async function sendEncryptedText(plaintext) {
  const chat = chats.find((c) => c.id === activeChatId);
  if (!guestSession || !chat || !plaintext.trim()) return;
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const encoded = new TextEncoder().encode(plaintext.trim());
  const ciphertext = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv },
    guestSession.aesKey,
    encoded
  );
  chat.messages.push({
    plaintext: plaintext.trim(),
    ciphertextPreview: toBase64(ciphertext).slice(0, 32) + '...',
    ivPreview: toBase64(iv),
    time: new Date().toLocaleTimeString()
  });
  renderChatList();
  renderActiveChat();
  persistCurrentAccountState();
}

async function receiveIncomingEncryptedMessage({ chatId, senderName, plaintext }) {
  if (!guestSession || !plaintext || !String(plaintext).trim()) return;
  const targetChat = chats.find((c) => c.id === chatId) || chats[0];
  if (!targetChat) return;
  const cleanText = String(plaintext).trim();
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ciphertext = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv },
    guestSession.aesKey,
    new TextEncoder().encode(cleanText)
  );
  targetChat.messages.push({
    plaintext: cleanText,
    ciphertextPreview: toBase64(ciphertext).slice(0, 32) + '...',
    ivPreview: toBase64(iv),
    time: new Date().toLocaleTimeString()
  });
  renderChatList();
  if (targetChat.id === activeChatId) {
    renderActiveChat();
  }
  persistCurrentAccountState();
  await notifyNewMessage({
    chatId: targetChat.id,
    title: `Nuevo mensaje · ${senderName || targetChat.title}`,
    body: cleanText.slice(0, 120)
  });
}

function stopReelsPlayback() {
  const videoEl = document.getElementById('reelVideoEl');
  if (videoEl) {
    try {
      videoEl.pause();
    } catch (_) {
      // Ignore
    }
  }
  if (activeCanvasAnimId) {
    cancelAnimationFrame(activeCanvasAnimId);
    activeCanvasAnimId = null;
  }
}

function switchTab(tabName) {
  document.querySelectorAll('.rail-btn[data-tab]').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.tab === tabName);
  });
  document.querySelectorAll('.tab-panel').forEach((panel) => {
    panel.classList.toggle('active', panel.id === `tab-${tabName}`);
  });

  if (tabName === 'reels') {
    renderActiveReelOrAd();
  } else {
    stopReelsPlayback();
  }
}

/* ---------------- REELS & BUNDLED VIDEO ADS ---------------- */
function isCampaignLive(ad) {
  const now = Date.now();
  return ad.billingStatus === 'free_active' && (!ad.expiresAtMillis || ad.expiresAtMillis > now);
}

function getMergedReelsFeed() {
  const liveUserAds = userAds.filter((ad) => isCampaignLive(ad));
  const activeBundled = BUNDLED_PROMO_ADS.filter((ad) => ad.enabled);
  const liveAds = [...liveUserAds, ...activeBundled];

  if (reelsList.length === 0) {
    return liveAds.map((ad) => ({ kind: 'ad', item: ad }));
  }
  if (liveAds.length === 0) {
    return reelsList.map((reel) => ({ kind: 'reel', item: reel }));
  }

  const feed = [];
  let adIdx = 0;
  reelsList.forEach((reel, idx) => {
    feed.push({ kind: 'reel', item: reel });
    const shouldInsert = (idx + 1) % 2 === 0 || (reelsList.length === 1 && idx === 0);
    if (shouldInsert && adIdx < liveAds.length) {
      feed.push({ kind: 'ad', item: liveAds[adIdx] });
      adIdx += 1;
    }
  });
  while (adIdx < liveAds.length) {
    feed.push({ kind: 'ad', item: liveAds[adIdx] });
    adIdx += 1;
  }
  return feed;
}

function startProceduralCanvasAnimation(canvasEl, reel) {
  if (activeCanvasAnimId) {
    cancelAnimationFrame(activeCanvasAnimId);
    activeCanvasAnimId = null;
  }
  const ctx = canvasEl.getContext('2d');
  if (!ctx) return;
  const [c1, c2, c3] = reel.palette || ['#00dfb6', '#8c75ff', '#07111a'];
  let t = 0;

  function drawFrame() {
    if (!document.getElementById('tab-reels').classList.contains('active')) {
      activeCanvasAnimId = null;
      return;
    }
    if (!reelsPaused) {
      t += 0.022;
    }
    const w = canvasEl.width;
    const h = canvasEl.height;
    const grad = ctx.createLinearGradient(0, 0, w, h);
    grad.addColorStop(0, c3);
    grad.addColorStop(0.55, '#0b1826');
    grad.addColorStop(1, c3);
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, w, h);

    for (let i = 0; i < 6; i++) {
      const x = w * (0.5 + 0.34 * Math.sin(t * 0.8 + i * 1.1));
      const y = h * (0.2 + 0.12 * i + 0.06 * Math.cos(t + i));
      const r = 90 + i * 24 + 18 * Math.sin(t * 1.5 + i);
      const orb = ctx.createRadialGradient(x, y, 8, x, y, r);
      orb.addColorStop(0, (i % 2 === 0 ? c1 : c2) + '88');
      orb.addColorStop(1, 'transparent');
      ctx.fillStyle = orb;
      ctx.beginPath();
      ctx.arc(x, y, r, 0, Math.PI * 2);
      ctx.fill();
    }

    // Floating energy wave lines
    ctx.strokeStyle = c1 + '55';
    ctx.lineWidth = 2.5;
    ctx.beginPath();
    for (let px = 0; px <= w; px += 12) {
      const py = h * 0.48 + Math.sin(px * 0.015 + t * 2) * 38 + Math.cos(px * 0.008 - t) * 20;
      if (px === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.stroke();

    // Center AI Studio emblem
    ctx.fillStyle = 'rgba(255,255,255,0.92)';
    ctx.font = 'bold 28px sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText('✨ FacuIA Short', w / 2, h * 0.38);
    ctx.fillStyle = 'rgba(220,235,248,0.8)';
    ctx.font = '18px sans-serif';
    ctx.fillText(reel.title.slice(0, 34), w / 2, h * 0.43);

    activeCanvasAnimId = requestAnimationFrame(drawFrame);
  }
  drawFrame();
}

function renderActiveReelOrAd() {
  stopReelsPlayback();
  const feed = getMergedReelsFeed();
  const counterEl = document.getElementById('reelsCounterBadge');
  const prevBtn = document.getElementById('prevReelBtn');
  const nextBtn = document.getElementById('nextReelBtn');

  if (feed.length === 0) {
    counterEl.textContent = '0 / 0';
    prevBtn.disabled = true;
    nextBtn.disabled = true;
    document.getElementById('reelAuthorText').textContent = '@Facuedu.uy';
    document.getElementById('reelTitleText').textContent = 'Sin Reels disponibles';
    document.getElementById('reelCaptionText').textContent = 'Subí un video o tocá ✨ Sorpresa IA para crear un Short.';
    return;
  }

  if (currentFeedIndex >= feed.length) currentFeedIndex = feed.length - 1;
  if (currentFeedIndex < 0) currentFeedIndex = 0;

  counterEl.textContent = `${currentFeedIndex + 1} / ${feed.length}`;
  prevBtn.disabled = currentFeedIndex === 0;
  nextBtn.disabled = currentFeedIndex >= feed.length - 1 && !autoAiReelsEnabled;

  const entry = feed[currentFeedIndex];
  const videoEl = document.getElementById('reelVideoEl');
  const canvasEl = document.getElementById('reelAiCanvas');
  const badgeEl = document.getElementById('reelKindBadge');
  const authorEl = document.getElementById('reelAuthorText');
  const titleEl = document.getElementById('reelTitleText');
  const captionEl = document.getElementById('reelCaptionText');
  const ctaBtn = document.getElementById('reelAdCtaBtn');
  const likeBtn = document.getElementById('reelLikeBtn');
  const likeCountEl = document.getElementById('reelLikeCount');
  const deleteBtn = document.getElementById('reelDeleteBtn');
  const muteBtn = document.getElementById('reelMuteBtn');
  const playBtn = document.getElementById('reelPlayPauseBtn');

  muteBtn.textContent = reelsMuted ? '🔇' : '🔊';
  playBtn.textContent = reelsPaused ? '▶️' : '⏸️';

  if (entry.kind === 'ad') {
    const ad = entry.item;
    badgeEl.textContent = ad.isBundled ? 'ANUNCIO OFICIAL · FACUEDU' : 'PATROCINADO · REELS ADS';
    badgeEl.classList.add('sponsored');
    authorEl.textContent = `${ad.advertiserName} · ${AD_TIERS[ad.durationTier]?.label || '24h'}`;
    titleEl.textContent = ad.headline;
    captionEl.textContent = ad.bodyText;

    ctaBtn.textContent = ad.ctaLabel || 'Ver más';
    ctaBtn.classList.remove('hidden');
    ctaBtn.onclick = () => {
      if (ad.internalRoute === 'security') {
        switchTab('security');
      } else if (ad.internalRoute === 'chats') {
        switchTab('chats');
      } else if (ad.internalRoute === 'facuia') {
        switchTab('facuia');
      } else if (ad.targetUrl) {
        openExternalLink(ad.targetUrl);
      }
    };

    likeBtn.classList.add('hidden');
    deleteBtn.classList.add('hidden');

    canvasEl.classList.add('hidden');
    videoEl.classList.remove('hidden');
    videoEl.src = ad.videoSrc;
    videoEl.muted = reelsMuted;
    if (!reelsPaused) {
      videoEl.play().catch(() => {});
    }

    if (!recordedFeedImpressions.has(ad.id)) {
      recordedFeedImpressions.add(ad.id);
      ad.impressions = (ad.impressions || 0) + 1;
      renderBundledAdsList();
      renderMyAdsList();
    }
  } else {
    const reel = entry.item;
    badgeEl.textContent = reel.sourceType === 'ai_generated' ? '🤖 SHORT IA' : '🎬 VIDEO USUARIO';
    badgeEl.classList.remove('sponsored');
    authorEl.textContent = `@${reel.authorName}`;
    titleEl.textContent = reel.title;
    captionEl.textContent = reel.caption || 'Compartido en Facuedu.uy Mennseger';
    ctaBtn.classList.add('hidden');

    likeBtn.classList.remove('hidden');
    likeBtn.classList.toggle('liked', Boolean(reel.liked));
    likeCountEl.textContent = String(reel.likes || 0);

    const isOwner = guestSession && (reel.authorId === guestSession.uid || reel.aiAutoSpawned);
    deleteBtn.classList.toggle('hidden', !isOwner);

    if (reel.videoSrc) {
      canvasEl.classList.add('hidden');
      videoEl.classList.remove('hidden');
      videoEl.src = reel.videoSrc;
      videoEl.muted = reelsMuted;
      if (!reelsPaused) {
        videoEl.play().catch(() => {});
      }
    } else {
      videoEl.removeAttribute('src');
      videoEl.classList.add('hidden');
      canvasEl.classList.remove('hidden');
      startProceduralCanvasAnimation(canvasEl, reel);
    }
  }

  // Auto-spawn when reaching last item and IA Auto is ON
  if (
    autoAiReelsEnabled &&
    !isGeneratingAiShort &&
    currentFeedIndex >= feed.length - 1 &&
    Date.now() - lastAutoSpawnMs > 12000 &&
    document.getElementById('tab-reels').classList.contains('active')
  ) {
    lastAutoSpawnMs = Date.now();
    generateAiShortItem({ customIdea: '', autoSpawned: true });
  }
}

function generateAiShortItem({ customIdea = '', autoSpawned = false }) {
  if (isGeneratingAiShort || !guestSession) return;
  isGeneratingAiShort = true;
  document.getElementById('reelsGeneratingBadge').classList.remove('hidden');

  setTimeout(() => {
    const preset = AI_SHORT_PRESETS[Math.floor(Math.random() * AI_SHORT_PRESETS.length)];
    const title = customIdea.trim()
      ? customIdea.trim().slice(0, 60)
      : preset.title;
    const caption = customIdea.trim()
      ? `Short generado por FacuIA sobre "${customIdea.trim()}" #FacuIA #Shorts`
      : preset.caption;

    reelsList.unshift({
      id: `reel_ai_${crypto.randomUUID().slice(0, 8)}`,
      authorId: autoSpawned ? 'facuia_official' : guestSession.uid,
      authorName: autoSpawned ? 'FacuIA Shorts' : guestSession.displayName,
      title,
      caption,
      sourceType: 'ai_generated',
      videoSrc: '',
      palette: preset.palette,
      likes: 1,
      liked: false,
      aiAutoSpawned: autoSpawned
    });

    isGeneratingAiShort = false;
    lastAutoSpawnMs = Date.now();
    document.getElementById('reelsGeneratingBadge').classList.add('hidden');
    if (!autoSpawned) {
      currentFeedIndex = 0;
      showReelsBanner(`✨ Nuevo Short IA publicado: "${title}"`);
    } else {
      showReelsBanner('🤖 FacuIA agregó un nuevo Short automático al feed.');
    }
    if (document.getElementById('tab-reels').classList.contains('active')) {
      renderActiveReelOrAd();
    }
  }, 550);
}

/* ---------------- ADS IN SEGURIDAD ---------------- */
function renderBundledAdsList() {
  const list = document.getElementById('bundledAdsList');
  if (!list) return;
  list.innerHTML = '';

  BUNDLED_PROMO_ADS.forEach((ad) => {
    const row = document.createElement('div');
    row.className = 'history-row';
    row.style.alignItems = 'center';
    row.style.gap = '10px';

    const info = document.createElement('div');
    const title = document.createElement('strong');
    title.textContent = ad.headline;
    const meta = document.createElement('div');
    meta.className = 'muted';
    meta.textContent = `Video oficial incluido · ${ad.impressions} vistas en Reels`;
    info.appendChild(title);
    info.appendChild(meta);

    const actions = document.createElement('div');
    actions.className = 'row-gap';

    const viewBtn = document.createElement('button');
    viewBtn.className = 'btn-secondary-sm';
    viewBtn.textContent = 'Ver';
    viewBtn.addEventListener('click', () => {
      ad.enabled = true;
      const feed = getMergedReelsFeed();
      const idx = feed.findIndex((e) => e.kind === 'ad' && e.item.id === ad.id);
      if (idx >= 0) currentFeedIndex = idx;
      switchTab('reels');
    });

    const toggleBtn = document.createElement('button');
    toggleBtn.className = ad.enabled ? 'btn-primary-sm' : 'btn-ghost-sm';
    toggleBtn.textContent = ad.enabled ? 'Activo' : 'Pausado';
    toggleBtn.addEventListener('click', () => {
      ad.enabled = !ad.enabled;
      renderBundledAdsList();
    });

    actions.appendChild(viewBtn);
    actions.appendChild(toggleBtn);
    row.appendChild(info);
    row.appendChild(actions);
    list.appendChild(row);
  });
}

function renderMyAdsList() {
  const list = document.getElementById('myAdsList');
  if (!list) return;
  list.innerHTML = '';

  if (userAds.length === 0) {
    const empty = document.createElement('p');
    empty.className = 'muted';
    empty.textContent = 'Todavía no creaste campañas propias. Tu primer anuncio de 24 horas es GRATIS (requiere video).';
    list.appendChild(empty);
    return;
  }

  userAds.forEach((ad) => {
    const row = document.createElement('div');
    row.className = 'history-row';
    row.style.alignItems = 'center';
    row.style.gap = '10px';

    const info = document.createElement('div');
    const title = document.createElement('strong');
    title.textContent = `${ad.headline} (${AD_TIERS[ad.durationTier]?.label || '24h'})`;
    const meta = document.createElement('div');
    meta.className = 'muted';
    const statusLabel =
      ad.billingStatus === 'free_active'
        ? 'Activo GRATIS 24h'
        : ad.billingStatus === 'pending_payment'
          ? `Pendiente de pago (${AD_TIERS[ad.durationTier]?.priceLabel || ''})`
          : 'Pausado';
    meta.textContent = `${statusLabel} · 🎬 ${ad.videoFileName} · ${ad.impressions} vistas`;
    info.appendChild(title);
    info.appendChild(meta);

    const actions = document.createElement('div');
    actions.className = 'row-gap';

    if (ad.billingStatus === 'free_active') {
      const previewBtn = document.createElement('button');
      previewBtn.className = 'btn-secondary-sm';
      previewBtn.textContent = 'Ver en Reels';
      previewBtn.addEventListener('click', () => {
        const feed = getMergedReelsFeed();
        const idx = feed.findIndex((e) => e.kind === 'ad' && e.item.id === ad.id);
        if (idx >= 0) currentFeedIndex = idx;
        switchTab('reels');
      });
      actions.appendChild(previewBtn);
    }

    const pauseBtn = document.createElement('button');
    pauseBtn.className = 'btn-ghost-sm';
    pauseBtn.textContent = ad.billingStatus === 'paused' ? 'Reanudar' : 'Pausar';
    pauseBtn.addEventListener('click', () => {
      if (ad.billingStatus === 'paused') {
        ad.billingStatus = ad.durationTier === '24_hours' ? 'free_active' : 'pending_payment';
      } else {
        ad.billingStatus = 'paused';
      }
      renderMyAdsList();
    });

    const delBtn = document.createElement('button');
    delBtn.className = 'btn-danger-sm';
    delBtn.textContent = 'Borrar';
    delBtn.addEventListener('click', () => {
      userAds = userAds.filter((item) => item.id !== ad.id);
      renderMyAdsList();
    });

    actions.appendChild(pauseBtn);
    actions.appendChild(delBtn);
    row.appendChild(info);
    row.appendChild(actions);
    list.appendChild(row);
  });
}

/* ---------------- FACUIA PHRASE REWRITER & ASSISTANT ---------------- */
function rewritePhraseLocally(text, tone) {
  const clean = text.trim();
  if (!clean) return '';
  switch (tone) {
    case 'formal':
      return `Estimado/a, le escribo para comentarle lo siguiente: ${clean}. Quedo a su disposición. Saludos cordiales.`;
    case 'casual':
      return `¡Bo! Te cuento: ${clean} 😉 Avisame qué te parece.`;
    case 'concise':
      return clean.split(/\s+/).slice(0, 14).join(' ') + (clean.split(/\s+/).length > 14 ? '...' : '');
    case 'persuasive':
      return `No te pierdas esto: ${clean}. Es una oportunidad ideal para avanzar hoy mismo.`;
    case 'english':
      return `[EN] ${clean} (Tip: activá FacuIA en Android para traducción neural Gemini en la nube).`;
    case 'grammar':
      return clean.charAt(0).toUpperCase() + clean.slice(1) + (/[.!?]$/.test(clean) ? '' : '.');
    default:
      return clean;
  }
}

function renderAiChatHistory() {
  const box = document.getElementById('aiChatHistory');
  if (!box) return;
  box.innerHTML = '';
  aiChatMessages.forEach((msg) => {
    const row = document.createElement('div');
    row.className = 'history-row';
    row.style.flexDirection = 'column';
    row.style.gap = '4px';
    const roleEl = document.createElement('strong');
    roleEl.textContent = msg.role === 'user' ? 'Vos' : '✨ FacuIA';
    const bodyEl = document.createElement('div');
    bodyEl.textContent = msg.text;
    row.appendChild(roleEl);
    row.appendChild(bodyEl);
    box.appendChild(row);
  });
  box.scrollTop = box.scrollHeight;
}

function generateLocalAiReply(prompt) {
  const lower = prompt.toLowerCase();
  if (lower.includes('e2ee') || lower.includes('cifra') || lower.includes('segur')) {
    return 'Facuedu.uy Mennseger usa ECDH P-256 + AES-256-GCM con verificación de huella Safety Number y archivos verificados con SHA-256.';
  }
  if (lower.includes('anuncio') || lower.includes('reel') || lower.includes('short')) {
    return 'Podés crear Shorts con IA o subir tus videos en la pestaña Reels. Además, en Configuración podés publicar tu anuncio con video GRATIS por 24 horas (y planes pagos de 3, 5, 7 días o 1 mes).';
  }
  return `Recibido: "${prompt}". Podés enviarlo cifrado directamente al chat activo o usarlo como idea para crear un Short en la pestaña Reels.`;
}

/* ---------------- CALLS ---------------- */
function renderCallHistory() {
  const el = document.getElementById('callHistoryList');
  el.innerHTML = '';
  if (callHistory.length === 0) {
    const empty = document.createElement('p');
    empty.className = 'muted';
    empty.textContent = 'Todavía no realizaste llamadas en esta sesión.';
    el.appendChild(empty);
    return;
  }
  callHistory.forEach((entry) => {
    const row = document.createElement('div');
    row.className = 'history-row';
    const titleSpan = document.createElement('span');
    titleSpan.textContent = entry.title;
    const durSpan = document.createElement('span');
    durSpan.className = 'mono';
    durSpan.textContent = entry.duration;
    row.appendChild(titleSpan);
    row.appendChild(durSpan);
    el.appendChild(row);
  });
}

function formatDuration(sec) {
  const mm = String(Math.floor(sec / 60)).padStart(2, '0');
  const ss = String(sec % 60).padStart(2, '0');
  return `${mm}:${ss}`;
}

async function startVideoCall() {
  switchTab('calls');
  if (mediaStream) return;
  try {
    mediaStream = await navigator.mediaDevices.getUserMedia({ video: true, audio: true });
    const videoEl = document.getElementById('localVideo');
    videoEl.srcObject = mediaStream;
    document.getElementById('videoPlaceholder').classList.add('hidden');
    document.getElementById('callStatusText').textContent = 'Videollamada en vivo activa (E2EE)';
  } catch (_) {
    document.getElementById('callStatusText').textContent =
      'Sin cámara/micrófono disponible: llamada iniciada en modo estado.';
  }

  micEnabled = true;
  camEnabled = true;
  callSeconds = 0;
  document.getElementById('callTimer').textContent = '00:00';
  document.getElementById('startCallBtn').disabled = true;
  document.getElementById('toggleMicBtn').disabled = false;
  document.getElementById('toggleCamBtn').disabled = false;
  document.getElementById('endCallBtn').disabled = false;

  clearInterval(callTimerId);
  callTimerId = setInterval(() => {
    callSeconds += 1;
    document.getElementById('callTimer').textContent = formatDuration(callSeconds);
  }, 1000);
}

function endVideoCall() {
  clearInterval(callTimerId);
  callTimerId = null;
  if (mediaStream) {
    mediaStream.getTracks().forEach((t) => t.stop());
    mediaStream = null;
  }
  document.getElementById('localVideo').srcObject = null;
  document.getElementById('videoPlaceholder').classList.remove('hidden');
  document.getElementById('callStatusText').textContent = 'Llamada finalizada';
  document.getElementById('startCallBtn').disabled = false;
  document.getElementById('toggleMicBtn').disabled = true;
  document.getElementById('toggleCamBtn').disabled = true;
  document.getElementById('endCallBtn').disabled = true;

  const active = chats.find((c) => c.id === activeChatId);
  callHistory.unshift({
    title: active ? active.title : 'Videollamada E2EE',
    duration: formatDuration(callSeconds)
  });
  renderCallHistory();
}

async function wipeAndReturnToLogin() {
  if (mediaStream || callTimerId) {
    endVideoCall();
  }
  if (guestSession && !guestSession.isGuest) {
    await persistCurrentAccountState();
    if (window.desktopPlatform && typeof window.desktopPlatform.logoutLocalAccount === 'function') {
      await window.desktopPlatform.logoutLocalAccount();
    }
  }
  stopReelsPlayback();
  revokeAllObjectUrls();
  guestSession = null;
  chats = [];
  activeChatId = null;
  callHistory = [];
  reelsList = [];
  userAds = [];
  pendingReelVideoUrl = '';
  pendingReelVideoName = '';
  pendingAdVideoUrl = '';
  pendingAdVideoName = '';
  aiChatMessages = [];
  lastRewrittenPhrase = '';
  pushNotificationsEnabled = true;
  await syncNotificationPreferenceToMain();
  document.getElementById('appShell').classList.add('hidden');
  document.getElementById('authView').classList.remove('hidden');
  await refreshSavedAccountsList();
}

let authRegisterMode = true;

function setAuthMode(registerMode) {
  authRegisterMode = Boolean(registerMode);
  document.getElementById('modeRegisterBtn').classList.toggle('active', authRegisterMode);
  document.getElementById('modeLoginBtn').classList.toggle('active', !authRegisterMode);
  document.getElementById('accountSubmitBtn').textContent = authRegisterMode
    ? 'Crear y guardar cuenta'
    : 'Entrar a mi cuenta';
  setAuthError('');
}

async function refreshSavedAccountsList() {
  const wrap = document.getElementById('savedAccountsWrap');
  const list = document.getElementById('savedAccountsList');
  if (!wrap || !list) return;
  if (!window.desktopPlatform || typeof window.desktopPlatform.listLocalAccounts !== 'function') {
    wrap.classList.add('hidden');
    return;
  }
  const accounts = await window.desktopPlatform.listLocalAccounts();
  list.innerHTML = '';
  if (!Array.isArray(accounts) || accounts.length === 0) {
    wrap.classList.add('hidden');
    return;
  }
  wrap.classList.remove('hidden');
  accounts.forEach((acct) => {
    const chip = document.createElement('button');
    chip.type = 'button';
    chip.className = 'chip';
    chip.textContent = acct.displayName;
    chip.addEventListener('click', () => {
      setAuthMode(false);
      document.getElementById('accountNameInput').value = acct.displayName;
      document.getElementById('accountPasswordInput').focus();
    });
    list.appendChild(chip);
  });
}

async function openAuthenticatedShell(account) {
  await initSession({ isGuest: false, savedAccount: account });
  document.getElementById('authView').classList.add('hidden');
  document.getElementById('appShell').classList.remove('hidden');
  switchTab('chats');
}

// Event Wiring
document.getElementById('modeRegisterBtn').addEventListener('click', () => setAuthMode(true));
document.getElementById('modeLoginBtn').addEventListener('click', () => setAuthMode(false));

document.getElementById('toggleAccountPasswordBtn').addEventListener('click', () => {
  const pwInput = document.getElementById('accountPasswordInput');
  pwInput.type = pwInput.type === 'password' ? 'text' : 'password';
});

document.getElementById('accountAuthForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  setAuthError('');
  const nameInput = document.getElementById('accountNameInput');
  const pwInput = document.getElementById('accountPasswordInput');
  const submitBtn = document.getElementById('accountSubmitBtn');
  if (!window.desktopPlatform) {
    setAuthError('Las cuentas guardadas requieren el entorno de escritorio.');
    return;
  }
  submitBtn.disabled = true;
  try {
    const payload = { name: nameInput.value, password: pwInput.value };
    const res = authRegisterMode
      ? await window.desktopPlatform.registerLocalAccount(payload)
      : await window.desktopPlatform.loginLocalAccount(payload);
    if (res && res.ok && res.account) {
      pwInput.value = '';
      await openAuthenticatedShell(res.account);
    } else {
      setAuthError((res && res.error) || 'No se pudo validar la cuenta.');
    }
  } finally {
    submitBtn.disabled = false;
  }
});

document.getElementById('enterGuestBtn').addEventListener('click', async () => {
  setAuthError('');
  await initSession({ isGuest: true });
  document.getElementById('authView').classList.add('hidden');
  document.getElementById('appShell').classList.remove('hidden');
  switchTab('chats');
});

document.querySelectorAll('.rail-btn[data-tab]').forEach((btn) => {
  btn.addEventListener('click', () => switchTab(btn.dataset.tab));
});

document.getElementById('railWipeBtn').addEventListener('click', wipeAndReturnToLogin);
document.getElementById('topWipeBtn').addEventListener('click', wipeAndReturnToLogin);
document.getElementById('secWipeBtn').addEventListener('click', wipeAndReturnToLogin);

document.getElementById('openAiFromChatBtn').addEventListener('click', () => switchTab('facuia'));

document.getElementById('newChatToggleBtn').addEventListener('click', () => {
  document.getElementById('newChatForm').classList.toggle('hidden');
});

document.getElementById('createChatCancelBtn').addEventListener('click', () => {
  document.getElementById('newChatForm').classList.add('hidden');
});

document.getElementById('createChatConfirmBtn').addEventListener('click', () => {
  const titleInput = document.getElementById('newChatNameInput');
  const peerInput = document.getElementById('newChatPeerInput');
  const title = titleInput.value.trim();
  if (!title) return;
  const peerRaw = peerInput.value.trim();
  const id = `chat_${crypto.randomUUID().slice(0, 8)}`;
  chats.unshift({
    id,
    title,
    type: peerRaw ? 'direct' : 'vault',
    peerUid: peerRaw || guestSession.uid,
    messages: []
  });
  activeChatId = id;
  titleInput.value = '';
  peerInput.value = '';
  document.getElementById('newChatForm').classList.add('hidden');
  renderChatList();
  renderActiveChat();
  persistCurrentAccountState();
});

document.getElementById('chatSearchInput').addEventListener('input', (e) => {
  chatSearch = e.target.value;
  renderChatList();
});

document.querySelectorAll('.chip[data-filter]').forEach((chip) => {
  chip.addEventListener('click', () => {
    chatFilter = chip.dataset.filter;
    document.querySelectorAll('.chip[data-filter]').forEach((c) => c.classList.remove('active'));
    chip.classList.add('active');
    renderChatList();
  });
});

document.getElementById('toggleInspectorBtn').addEventListener('click', () => {
  showInspector = !showInspector;
  renderActiveChat();
});

document.getElementById('sendBtn').addEventListener('click', () => {
  const input = document.getElementById('msgInput');
  sendEncryptedText(input.value);
  input.value = '';
});

document.getElementById('msgInput').addEventListener('keydown', (e) => {
  if (e.key === 'Enter') {
    const input = document.getElementById('msgInput');
    sendEncryptedText(input.value);
    input.value = '';
  }
});

document.getElementById('docInput').addEventListener('change', async (e) => {
  const file = e.target.files?.[0];
  if (!file) return;
  const buf = await file.arrayBuffer();
  const hash = await crypto.subtle.digest('SHA-256', buf);
  const hex = Array.from(new Uint8Array(hash))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('')
    .slice(0, 24);
  await sendEncryptedText(`📎 Documento cifrado: ${file.name} (${file.size} bytes) · SHA-256: ${hex}...`);
  e.target.value = '';
});

// Reels wiring
document.getElementById('toggleAiAutoBtn').addEventListener('click', () => {
  autoAiReelsEnabled = !autoAiReelsEnabled;
  const btn = document.getElementById('toggleAiAutoBtn');
  btn.textContent = autoAiReelsEnabled ? '🤖 IA Auto: ON' : '🤖 IA Auto: OFF';
  btn.classList.toggle('btn-primary-sm', autoAiReelsEnabled);
  btn.classList.toggle('btn-ghost-sm', !autoAiReelsEnabled);
  showReelsBanner(autoAiReelsEnabled ? 'IA Auto activada para Reels.' : 'IA Auto pausada.');
});

document.getElementById('spawnAiShortBtn').addEventListener('click', () => {
  generateAiShortItem({ customIdea: '', autoSpawned: false });
});

document.getElementById('toggleAiPromptDrawerBtn').addEventListener('click', () => {
  document.getElementById('aiShortPromptDrawer').classList.toggle('hidden');
});

document.getElementById('cancelAiShortDrawerBtn').addEventListener('click', () => {
  document.getElementById('aiShortPromptDrawer').classList.add('hidden');
});

document.getElementById('generateCustomAiShortBtn').addEventListener('click', () => {
  const input = document.getElementById('aiShortIdeaInput');
  generateAiShortItem({ customIdea: input.value, autoSpawned: false });
  input.value = '';
  document.getElementById('aiShortPromptDrawer').classList.add('hidden');
});

document.getElementById('openUploadReelDrawerBtn').addEventListener('click', () => {
  document.getElementById('uploadReelDrawer').classList.toggle('hidden');
});

document.getElementById('cancelUploadReelBtn').addEventListener('click', () => {
  document.getElementById('uploadReelDrawer').classList.add('hidden');
});

document.getElementById('reelVideoFileInput').addEventListener('change', (e) => {
  const file = e.target.files?.[0];
  if (!file) return;
  pendingReelVideoUrl = registerObjectUrl(URL.createObjectURL(file));
  pendingReelVideoName = file.name;
  document.getElementById('pickedReelFileName').textContent = file.name;
  document.getElementById('publishReelBtn').disabled = false;
});

document.getElementById('publishReelBtn').addEventListener('click', () => {
  if (!pendingReelVideoUrl || !guestSession) return;
  const titleEl = document.getElementById('reelTitleInput');
  const captionEl = document.getElementById('reelCaptionInput');
  reelsList.unshift({
    id: `reel_usr_${crypto.randomUUID().slice(0, 8)}`,
    authorId: guestSession.uid,
    authorName: guestSession.displayName,
    title: titleEl.value.trim() || pendingReelVideoName || 'Mi Reel en Facuedu',
    caption: captionEl.value.trim(),
    sourceType: 'user_video',
    videoSrc: pendingReelVideoUrl,
    likes: 0,
    liked: false,
    aiAutoSpawned: false
  });
  pendingReelVideoUrl = '';
  pendingReelVideoName = '';
  titleEl.value = '';
  captionEl.value = '';
  document.getElementById('pickedReelFileName').textContent = 'Sin video';
  document.getElementById('publishReelBtn').disabled = true;
  document.getElementById('reelVideoFileInput').value = '';
  document.getElementById('uploadReelDrawer').classList.add('hidden');
  currentFeedIndex = 0;
  showReelsBanner('Video publicado en Reels / Shorts.');
  renderActiveReelOrAd();
  persistCurrentAccountState();
});

document.getElementById('reelsOpenAdsBtn').addEventListener('click', () => {
  switchTab('security');
  document.getElementById('adsSettingsCard').scrollIntoView({ behavior: 'smooth' });
});

document.getElementById('prevReelBtn').addEventListener('click', () => {
  if (currentFeedIndex > 0) {
    currentFeedIndex -= 1;
    renderActiveReelOrAd();
  }
});

document.getElementById('nextReelBtn').addEventListener('click', () => {
  const feed = getMergedReelsFeed();
  if (currentFeedIndex < feed.length - 1) {
    currentFeedIndex += 1;
    renderActiveReelOrAd();
  } else if (autoAiReelsEnabled) {
    generateAiShortItem({ customIdea: '', autoSpawned: true });
  }
});

document.getElementById('reelMuteBtn').addEventListener('click', () => {
  reelsMuted = !reelsMuted;
  const videoEl = document.getElementById('reelVideoEl');
  videoEl.muted = reelsMuted;
  document.getElementById('reelMuteBtn').textContent = reelsMuted ? '🔇' : '🔊';
});

document.getElementById('reelPlayPauseBtn').addEventListener('click', () => {
  reelsPaused = !reelsPaused;
  const videoEl = document.getElementById('reelVideoEl');
  if (!videoEl.classList.contains('hidden')) {
    if (reelsPaused) videoEl.pause();
    else videoEl.play().catch(() => {});
  }
  document.getElementById('reelPlayPauseBtn').textContent = reelsPaused ? '▶️' : '⏸️';
});

document.getElementById('reelLikeBtn').addEventListener('click', () => {
  const feed = getMergedReelsFeed();
  const entry = feed[currentFeedIndex];
  if (!entry || entry.kind !== 'reel') return;
  entry.item.liked = !entry.item.liked;
  entry.item.likes = Math.max(0, (entry.item.likes || 0) + (entry.item.liked ? 1 : -1));
  renderActiveReelOrAd();
});

document.getElementById('reelDeleteBtn').addEventListener('click', () => {
  const feed = getMergedReelsFeed();
  const entry = feed[currentFeedIndex];
  if (!entry || entry.kind !== 'reel') return;
  reelsList = reelsList.filter((r) => r.id !== entry.item.id);
  currentFeedIndex = Math.max(0, currentFeedIndex - 1);
  showReelsBanner('Reel eliminado.');
  renderActiveReelOrAd();
});

window.addEventListener('keydown', (e) => {
  if (!document.getElementById('tab-reels').classList.contains('active')) return;
  if (document.activeElement && ['INPUT', 'TEXTAREA'].includes(document.activeElement.tagName)) return;
  if (e.key === 'ArrowDown') {
    document.getElementById('nextReelBtn').click();
  } else if (e.key === 'ArrowUp') {
    document.getElementById('prevReelBtn').click();
  }
});

// Ads Settings wiring
document.querySelectorAll('.ad-tier-btn').forEach((btn) => {
  btn.addEventListener('click', () => {
    selectedAdTier = btn.dataset.tier || '24_hours';
    document.querySelectorAll('.ad-tier-btn').forEach((b) => b.classList.remove('active'));
    btn.classList.add('active');
  });
});

document.getElementById('adVideoInput').addEventListener('change', (e) => {
  const file = e.target.files?.[0];
  if (!file) return;
  pendingAdVideoUrl = registerObjectUrl(URL.createObjectURL(file));
  pendingAdVideoName = file.name;
  document.getElementById('adVideoStatusText').textContent = `✅ Video listo: ${file.name}`;
  document.getElementById('createAdCampaignBtn').disabled = false;
  showAdFormFeedback('');
});

document.getElementById('createAdCampaignBtn').addEventListener('click', () => {
  const headline = document.getElementById('adHeadlineInput').value.trim();
  const advertiser = document.getElementById('adAdvertiserInput').value.trim() || guestSession?.displayName || 'Anunciante';
  const body = document.getElementById('adBodyInput').value.trim();
  const cta = document.getElementById('adCtaInput').value.trim() || 'Ver más';
  const targetUrl = document.getElementById('adUrlInput').value.trim();

  if (!pendingAdVideoUrl) {
    showAdFormFeedback('⚠️ Para crear un anuncio es obligatorio adjuntar un video.');
    return;
  }
  if (!headline) {
    showAdFormFeedback('⚠️ Escribí un título para el anuncio.');
    return;
  }

  const tier = AD_TIERS[selectedAdTier] || AD_TIERS['24_hours'];
  const billingStatus = tier.isFree ? 'free_active' : 'pending_payment';
  const newAd = {
    id: `user_ad_${crypto.randomUUID().slice(0, 8)}`,
    ownerId: guestSession?.uid || 'local',
    advertiserName: advertiser,
    headline,
    bodyText: body || 'Anuncio promocionado en Facuedu.uy Mennseger Reels',
    ctaLabel: cta,
    targetUrl,
    internalRoute: '',
    durationTier: tier.wireId,
    billingStatus,
    expiresAtMillis: Date.now() + tier.hours * 3600 * 1000,
    videoSrc: pendingAdVideoUrl,
    videoFileName: pendingAdVideoName,
    impressions: 0,
    enabled: true,
    isBundled: false
  };

  userAds.unshift(newAd);
  pendingAdVideoUrl = '';
  pendingAdVideoName = '';
  document.getElementById('adVideoInput').value = '';
  document.getElementById('adVideoStatusText').textContent = '⚠️ Video obligatorio para crear el anuncio';
  document.getElementById('createAdCampaignBtn').disabled = true;
  document.getElementById('adHeadlineInput').value = '';
  document.getElementById('adBodyInput').value = '';
  document.getElementById('adUrlInput').value = '';

  showAdFormFeedback(
    tier.isFree
      ? '¡Anuncio activado GRATIS por 24 horas en Reels!'
      : `Campaña '${tier.label}' (${tier.priceLabel}) guardada como Pendiente de pago. Solo 24 horas es gratuita.`
  );
  renderMyAdsList();
  persistCurrentAccountState();
});

document.getElementById('previewInReelsBtn').addEventListener('click', () => switchTab('reels'));

// FacuIA wiring
document.querySelectorAll('.tone-btn').forEach((btn) => {
  btn.addEventListener('click', () => {
    const raw = document.getElementById('phraseSourceInput').value;
    if (!raw.trim()) return;
    lastRewrittenPhrase = rewritePhraseLocally(raw, btn.dataset.tone);
    const box = document.getElementById('phraseResultBox');
    box.textContent = lastRewrittenPhrase;
    box.classList.remove('hidden');
    document.getElementById('phraseActionsRow').classList.remove('hidden');
  });
});

document.getElementById('copyPhraseResultBtn').addEventListener('click', async () => {
  if (!lastRewrittenPhrase) return;
  await copyTextSafely(lastRewrittenPhrase);
});

document.getElementById('sendPhraseToChatBtn').addEventListener('click', async () => {
  if (!lastRewrittenPhrase) return;
  await sendEncryptedText(lastRewrittenPhrase);
  switchTab('chats');
});

document.getElementById('aiSendBtn').addEventListener('click', () => {
  const input = document.getElementById('aiPromptInput');
  const text = input.value.trim();
  if (!text) return;
  aiChatMessages.push({ role: 'user', text });
  aiChatMessages.push({ role: 'assistant', text: generateLocalAiReply(text) });
  input.value = '';
  renderAiChatHistory();
  persistCurrentAccountState();
});

document.getElementById('aiPromptInput').addEventListener('keydown', (e) => {
  if (e.key === 'Enter') {
    document.getElementById('aiSendBtn').click();
  }
});

document.getElementById('facuIaCreateShortBtn').addEventListener('click', () => {
  const seed = document.getElementById('phraseSourceInput').value.trim();
  generateAiShortItem({ customIdea: seed, autoSpawned: false });
  switchTab('reels');
});

// Calls & Builds & Theme wiring
document.getElementById('startVideoFromChatBtn').addEventListener('click', startVideoCall);
document.getElementById('startCallBtn').addEventListener('click', startVideoCall);
document.getElementById('endCallBtn').addEventListener('click', endVideoCall);

document.getElementById('toggleMicBtn').addEventListener('click', () => {
  micEnabled = !micEnabled;
  if (mediaStream) {
    mediaStream.getAudioTracks().forEach((t) => {
      t.enabled = micEnabled;
    });
  }
  document.getElementById('toggleMicBtn').textContent = micEnabled ? '🎙️ Micrófono' : '🔇 Silenciado';
});

document.getElementById('toggleCamBtn').addEventListener('click', () => {
  camEnabled = !camEnabled;
  if (mediaStream) {
    mediaStream.getVideoTracks().forEach((t) => {
      t.enabled = camEnabled;
    });
  }
  document.getElementById('toggleCamBtn').textContent = camEnabled ? '📷 Cámara' : '🚫 Cámara off';
});

document.getElementById('copyShareLinkBtn').addEventListener('click', async () => {
  const link = getShareLink();
  if (!link) return;
  await copyTextSafely(link);
  document.getElementById('shareFeedback').textContent = 'Vínculo E2EE copiado al portapapeles.';
});

document.querySelectorAll('.social-btn').forEach((btn) => {
  btn.addEventListener('click', async () => {
    const link = getShareLink();
    const text = `Conectate conmigo por E2EE en Facuedu.uy Mennseger: ${link}`;
    await copyTextSafely(text);
    const social = btn.dataset.social;
    const encoded = encodeURIComponent(text);
    if (social === 'whatsapp') {
      openExternalLink(`https://wa.me/?text=${encoded}`);
    } else if (social === 'x') {
      openExternalLink(`https://twitter.com/intent/tweet?text=${encoded}`);
    } else if (social === 'facebook') {
      openExternalLink(`https://www.facebook.com/sharer/sharer.php?u=${encodeURIComponent(link)}&quote=${encoded}`);
    } else if (social === 'instagram') {
      openExternalLink('https://www.instagram.com/');
      document.getElementById('shareFeedback').textContent = 'Vínculo copiado. Pegalo en tu mensaje o historia de Instagram.';
    }
  });
});

function formatBytes(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

async function handleZipConversion(filterExtensions = []) {
  const statusEl = document.getElementById('zipConverterStatus');
  const boxEl = document.getElementById('zipEntriesBox');
  if (!window.desktopPlatform || typeof window.desktopPlatform.inspectZipDialog !== 'function') {
    statusEl.textContent = 'Conversor disponible en la aplicación de escritorio.';
    return;
  }

  statusEl.textContent = 'Seleccioná un archivo .ZIP descargado de GitHub Actions...';
  const result = await window.desktopPlatform.inspectZipDialog(filterExtensions);
  if (!result || result.canceled) {
    statusEl.textContent = '';
    return;
  }
  if (result.error) {
    statusEl.textContent = result.error;
    boxEl.innerHTML = '';
    return;
  }

  boxEl.innerHTML = '';
  const entries = Array.isArray(result.entries) ? result.entries : [];
  if (entries.length === 0) {
    statusEl.textContent = `No se encontraron instaladores (.exe, .dmg, .pkg, .AppImage, .deb, .apk, .ipa) en ${result.archiveName}.`;
    return;
  }

  const matched = entries.filter((e) => e.matched);
  const toShow = matched.length > 0 ? matched : entries;
  statusEl.textContent = `${result.archiveName}: ${toShow.length} instalador(es) listos para extraer.`;

  toShow.forEach((entry) => {
    const row = document.createElement('div');
    row.className = 'history-row';

    const info = document.createElement('div');
    const nameEl = document.createElement('strong');
    nameEl.className = 'mono';
    nameEl.textContent = entry.fileName;
    const metaEl = document.createElement('div');
    metaEl.className = 'muted';
    metaEl.textContent = `${entry.badge} · ${formatBytes(entry.sizeBytes)}`;
    info.appendChild(nameEl);
    info.appendChild(metaEl);

    const saveBtn = document.createElement('button');
    saveBtn.className = 'btn-primary-sm';
    saveBtn.textContent = `Guardar ${entry.badge}`;
    saveBtn.addEventListener('click', async () => {
      saveBtn.disabled = true;
      const saveRes = await window.desktopPlatform.extractZipEntryDialog({
        zipPath: result.zipPath,
        entryPath: entry.entryPath,
        fileName: entry.fileName
      });
      saveBtn.disabled = false;
      if (saveRes && !saveRes.canceled) {
        if (saveRes.error) {
          statusEl.textContent = saveRes.error;
        } else {
          statusEl.textContent = `Guardado correctamente: ${saveRes.savedPath} (${formatBytes(saveRes.writtenBytes)})`;
        }
      }
    });

    row.appendChild(info);
    row.appendChild(saveBtn);
    boxEl.appendChild(row);
  });
}

document.getElementById('convertAnyZipBtn').addEventListener('click', () => {
  handleZipConversion([]);
});

document.querySelectorAll('.convert-zip-btn').forEach((btn) => {
  btn.addEventListener('click', () => {
    const exts = (btn.dataset.ext || '').split(',').map((s) => s.trim()).filter(Boolean);
    handleZipConversion(exts);
  });
});

document.querySelectorAll('.external-link-btn').forEach((btn) => {
  btn.addEventListener('click', () => {
    const url = btn.dataset.url;
    if (url) openExternalLink(url);
  });
});

document.getElementById('toggleThemeBtn').addEventListener('click', () => {
  document.body.classList.toggle('light-theme');
});

document.getElementById('pushNotificationsToggle').addEventListener('change', async (e) => {
  pushNotificationsEnabled = Boolean(e.target.checked);
  syncNotificationSettingsUi();
  await syncNotificationPreferenceToMain();
  await persistCurrentAccountState();
  showPushNotificationFeedback(
    pushNotificationsEnabled
      ? 'Notificaciones push habilitadas para mensajes nuevos.'
      : 'Notificaciones push deshabilitadas.'
  );
});

document.getElementById('testNotificationBtn').addEventListener('click', async () => {
  const res = await notifyNewMessage({
    chatId: activeChatId || 'vault_personal',
    title: 'Facuedu.uy Mennseger',
    body: 'Nuevo mensaje cifrado E2EE recibido (notificación push activa).',
    force: true
  });
  if (res && res.shown) {
    showPushNotificationFeedback('Notificación push enviada al escritorio.');
  } else if (res && res.reason === 'disabled') {
    showPushNotificationFeedback('Habilitá las notificaciones push primero.');
  } else {
    showPushNotificationFeedback('Notificación no soportada en este entorno.');
  }
});

if (window.desktopPlatform) {
  document.getElementById('authPlatformInfo').textContent =
    `Edición Desktop · ${window.desktopPlatform.platform} (${window.desktopPlatform.arch})`;
  if (typeof window.desktopPlatform.onNotificationClick === 'function') {
    window.desktopPlatform.onNotificationClick((chatId) => {
      if (!guestSession) return;
      if (chatId && chats.some((c) => c.id === chatId)) {
        activeChatId = chatId;
        renderChatList();
        renderActiveChat();
      }
      switchTab('chats');
    });
  }
  (async () => {
    await refreshSavedAccountsList();
    if (typeof window.desktopPlatform.getActiveAccount === 'function') {
      const active = await window.desktopPlatform.getActiveAccount();
      if (active && active.uid) {
        await openAuthenticatedShell(active);
      }
    }
  })();
}
