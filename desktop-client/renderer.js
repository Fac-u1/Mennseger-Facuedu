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

// Bilingual & Santa Elena Study helpers
let currentLang = localStorage.getItem('facuedu_lang') === 'en' ? 'en' : 'es';
let selectedStudyCampus = null;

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
  const d = digitsOnly(raw);
  if (d.length === 9 && d.startsWith('09')) return formatShortPhoneNumber(d);
  if (d.length === 8 && d.startsWith('9')) return formatShortPhoneNumber(`0${d}`);
  if (d.length === 11 && d.startsWith('598')) return formatShortPhoneNumber(`0${d.slice(3)}`);
  return null;
}

function deriveShortPhoneNumber(seed) {
  const str = String(seed || 'facuedu');
  let h1 = 2166136261;
  for (let i = 0; i < str.length; i++) {
    h1 ^= str.charCodeAt(i);
    h1 = Math.imul(h1, 16777619);
  }
  const unsigned = h1 >>> 0;
  const third = 1 + (unsigned % 9);
  const mid = 100 + ((unsigned >>> 4) % 900);
  const tail = (unsigned >>> 14) % 1000;
  return formatShortPhoneNumber(`09${third}${String(mid).padStart(3, '0')}${String(tail).padStart(3, '0')}`);
}

const SANTA_ELENA_CAMPUSES = {
  montevideo_malvin: {
    id: 'montevideo_malvin',
    labelEs: 'Sede Montevideo (Malvín)',
    labelEn: 'Montevideo Campus (Malvín)',
    shortEs: 'Montevideo · Malvín',
    shortEn: 'Montevideo · Malvín',
    addressEs: 'Avda. Gral. Rivera 4212 · Inicial 4327',
    addressEn: 'Avda. Gral. Rivera 4212 · Early Years 4327'
  },
  lagomar: {
    id: 'lagomar',
    labelEs: 'Sede Lagomar (Ciudad de la Costa)',
    labelEn: 'Lagomar Campus (Ciudad de la Costa)',
    shortEs: 'Lagomar · Ciudad de la Costa',
    shortEn: 'Lagomar · Ciudad de la Costa',
    addressEs: 'Rambla Costanera Km 21 y 1/2',
    addressEn: 'Rambla Costanera Km 21.5'
  }
};

const SANTA_ELENA_TEACHERS = [
  {
    uid: 'teacher_mvd_valeria',
    phoneNumber: '098 214 101',
    name: 'Maestra Valeria',
    subjectEs: 'Lengua y Literatura',
    subjectEn: 'Language & Literature',
    campus: 'montevideo_malvin',
    welcomeEs: '¡Hola {name}! Soy tu Maestra Valeria de Lengua (Sede Montevideo · Malvín). Escribime por acá si tenés dudas con lecturas, redacción o tareas.',
    welcomeEn: "Hi {name}! I'm Ms. Valeria, your Language teacher (Montevideo · Malvín Campus). Message me here with reading, writing, or homework questions."
  },
  {
    uid: 'teacher_mvd_sofia',
    phoneNumber: '098 214 102',
    name: 'Maestra Sofía',
    subjectEs: 'Matemática y Ciencias',
    subjectEn: 'Math & Science',
    campus: 'montevideo_malvin',
    welcomeEs: '¡Hola {name}! Soy la Maestra Sofía de Matemática y Ciencias (Sede Montevideo · Malvín). ¿En qué ejercicio o tema te puedo ayudar hoy?',
    welcomeEn: "Hello {name}! I'm Ms. Sofía, Math & Science (Montevideo · Malvín Campus). Which problem or topic can I help you with today?"
  },
  {
    uid: 'teacher_mvd_camila',
    phoneNumber: '098 214 103',
    name: 'Teacher Camila',
    subjectEs: 'Inglés (English)',
    subjectEn: 'English',
    campus: 'montevideo_malvin',
    welcomeEs: 'Hi {name}! Soy Teacher Camila de Inglés en Santa Elena Montevideo. Practiquemos vocabulario, gramática o pronunciación cuando quieras.',
    welcomeEn: "Hi {name}! I'm Teacher Camila for English at Santa Elena Montevideo. Let's practice vocabulary, grammar, or speaking anytime."
  },
  {
    uid: 'teacher_mvd_lucia',
    phoneNumber: '098 214 104',
    name: 'Maestra Lucía',
    subjectEs: 'Historia y Geografía',
    subjectEn: 'History & Geography',
    campus: 'montevideo_malvin',
    welcomeEs: '¡Bienvenido/a {name}! Soy la Maestra Lucía de Historia y Geografía (Montevideo · Malvín). Mandame tus consultas del proyecto o clase.',
    welcomeEn: "Welcome {name}! I'm Ms. Lucía for History & Geography (Montevideo · Malvín). Send me your class or project questions anytime."
  },
  {
    uid: 'teacher_lag_carolina',
    phoneNumber: '098 315 201',
    name: 'Maestra Carolina',
    subjectEs: 'Lengua y Comunicación',
    subjectEn: 'Language & Communication',
    campus: 'lagomar',
    welcomeEs: '¡Hola {name}! Soy tu Maestra Carolina en Sede Lagomar (Ciudad de la Costa). Consultame por tareas, lecturas o entregas cuando necesites.',
    welcomeEn: "Hi {name}! I'm Ms. Carolina at Lagomar Campus (Ciudad de la Costa). Ask me about readings, assignments, or class notes anytime."
  },
  {
    uid: 'teacher_lag_mariana',
    phoneNumber: '098 315 202',
    name: 'Maestra Mariana',
    subjectEs: 'Matemática y Ciencias',
    subjectEn: 'Math & Science',
    campus: 'lagomar',
    welcomeEs: '¡Hola {name}! Soy la Maestra Mariana de Matemática y Ciencias (Sede Lagomar). Pasame la cuenta o experimento y lo repasamos juntos.',
    welcomeEn: "Hi {name}! I'm Ms. Mariana for Math & Science (Lagomar Campus). Send me the exercise or lab question and we'll solve it together."
  },
  {
    uid: 'teacher_lag_natalia',
    phoneNumber: '098 315 203',
    name: 'Teacher Natalia',
    subjectEs: 'Inglés (English)',
    subjectEn: 'English',
    campus: 'lagomar',
    welcomeEs: 'Hello {name}! Soy Teacher Natalia de Inglés en Santa Elena Lagomar. Podés escribirme en español o inglés para practicar.',
    welcomeEn: "Hello {name}! I'm Teacher Natalia for English at Santa Elena Lagomar. Feel free to write in Spanish or English to practice."
  },
  {
    uid: 'teacher_lag_fernanda',
    phoneNumber: '098 315 204',
    name: 'Maestra Fernanda',
    subjectEs: 'Ciencias Sociales y Proyecto',
    subjectEn: 'Social Studies & Projects',
    campus: 'lagomar',
    welcomeEs: '¡Hola {name}! Soy la Maestra Fernanda en Sede Lagomar. Estoy acá para ayudarte con resúmenes, mapas y trabajos de clase.',
    welcomeEn: "Hi {name}! I'm Ms. Fernanda at Lagomar Campus. I'm here to help you with summaries, maps, and class projects."
  }
];

function buildOfflineTeacherReply(teacher, studentName, studentMessage) {
  const campus = SANTA_ELENA_CAMPUSES[teacher.campus];
  const snippet = String(studentMessage || '').trim().slice(0, 80);
  if (currentLang === 'en') {
    return `Got it, ${studentName}! As your ${teacher.subjectEn} teacher at ${campus.shortEn}, I reviewed your note: "${snippet}". Break it into clear steps first, check your Santa Elena notebook examples, and send me your draft whenever you're ready!`;
  }
  return `¡Recibido, ${studentName}! Como tu ${teacher.name} de ${teacher.subjectEs} (${campus.shortEs}), ya vi tu consulta: "${snippet}". Te sugiero anotar los datos clave primero, repasar el ejemplo del cuaderno y mandarme tu avance si querés que lo revisemos.`;
}

const I18N = {
  es: {
    authSubtitle: 'Mensajería cifrada E2EE, Versión Estudio Colegio Santa Elena, Reels con IA y números cortos 09X XXX XXX.',
    modeRegister: 'Nueva cuenta',
    modeLogin: 'Iniciar sesión',
    modeStudy: 'Santa Elena',
    savedAccounts: 'Cuentas guardadas en este equipo:',
    savedStudy: 'Estudiantes guardados:',
    studyIntroTitle: 'Versión Estudio · Colegio Santa Elena',
    studyIntroDesc: 'Entrá solo con tu nombre (sin contraseña, guardado en este equipo) y elegí tu sede para hablar con tus maestras.',
    studyNamePh: 'Tu nombre y apellido (ej: Sofía Méndez)',
    studyEnterBtn: 'Entrar al estudio',
    guestBtn: 'Entrar en Modo Prueba (Invitado)',
    authNote: 'Las cuentas guardadas y Santa Elena Estudio quedan en este equipo. En Modo Invitado todo vive en RAM y se borra al cerrar.',
    railChats: 'Chats',
    railReels: 'Reels',
    railCalls: 'Llamadas',
    railFacuIa: 'FacuIA',
    railBuilds: 'Bajar',
    railConfig: 'Config',
    railExit: 'Salir',
    filterAll: 'Todos',
    filterDirect: 'Directos',
    filterTeachers: 'Maestras',
    filterVault: 'Bóveda',
    newChatBtn: '+ Nuevo',
    searchChatsPh: 'Buscar chats...',
    msgPlaceholder: 'Escribí un mensaje cifrado AES-256-GCM...',
    sendBtn: 'Enviar',
    secLangTitle: 'Idioma de la aplicación',
    secLangDesc: 'Cambiá entre Español e Inglés en cualquier momento.',
    secStudyTitle: 'Colegio Santa Elena · Local',
    secPhoneLabel: 'Número corto (WhatsApp)',
    secAccountLabel: 'Cuenta',
    secTypeLabel: 'Correo / Tipo',
    campusError: 'Elegí en cuál local del Colegio Santa Elena estás (Montevideo o Lagomar).',
    nameError: 'Ingresá tu nombre (entre 2 y 50 caracteres).'
  },
  en: {
    authSubtitle: 'E2EE encrypted messaging, Santa Elena School Study Edition, AI Reels, and short 09X XXX XXX numbers.',
    modeRegister: 'New account',
    modeLogin: 'Sign in',
    modeStudy: 'Santa Elena',
    savedAccounts: 'Saved accounts on this computer:',
    savedStudy: 'Saved students:',
    studyIntroTitle: 'Study Edition · Santa Elena School',
    studyIntroDesc: 'Sign in with just your name (no password, saved on this device) and pick your campus to chat with your teachers.',
    studyNamePh: 'Your full name (e.g. Sofía Méndez)',
    studyEnterBtn: 'Enter Study Mode',
    guestBtn: 'Enter Trial Mode (Guest)',
    authNote: 'Saved accounts and Santa Elena Study stay on this device. Guest Mode lives only in RAM and wipes on exit.',
    railChats: 'Chats',
    railReels: 'Reels',
    railCalls: 'Calls',
    railFacuIa: 'FacuIA',
    railBuilds: 'Get App',
    railConfig: 'Settings',
    railExit: 'Exit',
    filterAll: 'All',
    filterDirect: 'Direct',
    filterTeachers: 'Teachers',
    filterVault: 'Vault',
    newChatBtn: '+ New',
    searchChatsPh: 'Search chats...',
    msgPlaceholder: 'Write an AES-256-GCM encrypted message...',
    sendBtn: 'Send',
    secLangTitle: 'App language',
    secLangDesc: 'Switch between Spanish and English anytime.',
    secStudyTitle: 'Santa Elena School · Campus',
    secPhoneLabel: 'Short number (WhatsApp-style)',
    secAccountLabel: 'Account',
    secTypeLabel: 'Account type',
    campusError: 'Choose which Santa Elena School campus you attend (Montevideo or Lagomar).',
    nameError: 'Enter your name (between 2 and 50 characters).'
  }
};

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

const SVG_ICONS = {
  volumeUp: '<svg class="ui-icon" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z"/></svg>',
  volumeOff: '<svg class="ui-icon" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M16.5 12c0-1.77-1.02-3.29-2.5-4.03v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3L3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06c1.38-.31 2.63-.95 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4L9.91 6.09 12 8.18V4z"/></svg>',
  play: '<svg class="ui-icon" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M8 5v14l11-7z"/></svg>',
  pause: '<svg class="ui-icon" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/></svg>',
  mic: '<svg class="ui-icon ui-icon-sm" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 14c1.66 0 2.99-1.34 2.99-3L15 5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z"/></svg>',
  micOff: '<svg class="ui-icon ui-icon-sm" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19 11h-1.7c0 .74-.16 1.43-.43 2.05l1.23 1.23c.56-.98.9-2.09.9-3.28zm-4.02.17c0-.06.02-.11.02-.17V5c0-1.66-1.34-3-3-3S9 3.34 9 5v.18l5.98 5.99zM4.27 3L3 4.27l6.01 6.01V11c0 1.66 1.33 3 2.99 3 .22 0 .44-.03.65-.08l1.66 1.66c-.71.33-1.5.52-2.31.52-2.76 0-5.3-2.1-5.3-5.1H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c.91-.13 1.77-.45 2.54-.9L19.73 21 21 19.73 4.27 3z"/></svg>',
  cam: '<svg class="ui-icon ui-icon-sm" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M17 10.5V7c0-.55-.45-1-1-1H4c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h12c.55 0 1-.45 1-1v-3.5l4 4v-11l-4 4z"/></svg>',
  camOff: '<svg class="ui-icon ui-icon-sm" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M21 6.5l-4 4V7c0-.55-.45-1-1-1H9.82L21 17.18V6.5zM3.27 2L2 3.27 4.73 6H4c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h12c.21 0 .39-.08.54-.18L19.73 21 21 19.73 3.27 2z"/></svg>',
  eye: '<svg class="ui-icon" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z"/></svg>',
  eyeOff: '<svg class="ui-icon" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2z"/></svg>'
};

function getInitials(label) {
  const words = String(label || '')
    .trim()
    .split(/\s+/)
    .filter(Boolean);
  if (words.length === 0) return 'FM';
  if (words.length === 1) return words[0].slice(0, 2).toUpperCase();
  return (words[0][0] + words[1][0]).toUpperCase();
}

function setButtonIconLabel(btn, iconSvg, label) {
  if (!btn) return;
  btn.innerHTML = iconSvg;
  btn.appendChild(document.createTextNode(` ${label}`));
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
  const phoneNumber =
    normalizeShortNumberOrNull(savedAccount?.phoneNumber) || deriveShortPhoneNumber(uid);
  const accountKind =
    !isGuest && savedAccount?.accountKind === 'santa_elena_study'
      ? 'santa_elena_study'
      : 'standard';
  const campusId =
    accountKind === 'santa_elena_study' && SANTA_ELENA_CAMPUSES[savedAccount?.campusId]
      ? savedAccount.campusId
      : null;
  const email = isGuest ? '' : phoneNumber;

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
    phoneNumber,
    accountKind,
    campusId,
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
            peerPhone: phoneNumber,
            messages: []
          }
        ];

  if (accountKind === 'santa_elena_study' && campusId) {
    ensureStudyTeachersSeeded(campusId, displayName);
  }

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
  persistCurrentAccountState();
}

function ensureStudyTeachersSeeded(campusId, studentName) {
  const teachers = SANTA_ELENA_TEACHERS.filter((t) => t.campus === campusId);
  teachers.forEach((t) => {
    const existing = chats.find((c) => c.peerUid === t.uid || c.id === `study_${t.uid}`);
    if (!existing) {
      const welcome = (currentLang === 'en' ? t.welcomeEn : t.welcomeEs).replace('{name}', studentName);
      chats.push({
        id: `study_${t.uid}`,
        title: `${t.name} · ${currentLang === 'en' ? t.subjectEn : t.subjectEs}`,
        type: 'teacher',
        peerUid: t.uid,
        peerPhone: t.phoneNumber,
        campusId,
        messages: [
          {
            incoming: true,
            senderName: t.name,
            plaintext: welcome,
            ciphertextPreview: 'E2EE-SANTA-ELENA',
            ivPreview: '098-SEED',
            time: new Date().toLocaleTimeString()
          }
        ]
      });
    }
  });
}

function getShareLink() {
  if (!guestSession) return '';
  return `facuedumessenger://connect?uid=${encodeURIComponent(guestSession.uid)}&name=${encodeURIComponent(guestSession.displayName)}&phone=${encodeURIComponent(guestSession.phoneNumber || '')}&fp=${encodeURIComponent(guestSession.fingerprint)}`;
}

function syncSessionViews() {
  if (!guestSession) return;
  const topbar = document.getElementById('sessionTopbar');
  const topWipeBtn = document.getElementById('topWipeBtn');
  const secWipeBtn = document.getElementById('secWipeBtn');
  const secSignOutTitle = document.getElementById('secSignOutTitle');
  const secSignOutDesc = document.getElementById('secSignOutDesc');
  const studyCard = document.getElementById('secSantaElenaCard');
  const campusInfo = guestSession.campusId ? SANTA_ELENA_CAMPUSES[guestSession.campusId] : null;

  if (guestSession.isGuest) {
    topbar.classList.remove('saved-topbar');
    document.getElementById('guestBannerText').textContent =
      currentLang === 'en'
        ? `${guestSession.displayName} · Ephemeral Guest Mode (wipes on close)`
        : `${guestSession.displayName} · Modo Invitado Efímero (se borra al cerrar)`;
    topWipeBtn.textContent = currentLang === 'en' ? 'Wipe & exit' : 'Eliminar cuenta y salir';
    secSignOutTitle.textContent = currentLang === 'en' ? 'Wipe Guest Account' : 'Eliminar cuenta de invitado';
    secSignOutDesc.textContent =
      currentLang === 'en'
        ? 'Destroys ECDH keys, messages, calls, and session cache immediately.'
        : 'Destruye claves ECDH, mensajes, llamadas y caché de la sesión inmediatamente.';
    secWipeBtn.textContent = currentLang === 'en' ? 'Wipe guest & exit' : 'Eliminar cuenta invitado y salir';
    document.getElementById('secEmail').textContent =
      currentLang === 'en' ? 'Temporary RAM session' : 'Sesión temporal en memoria RAM';
    if (studyCard) studyCard.classList.add('hidden');
  } else if (guestSession.accountKind === 'santa_elena_study') {
    topbar.classList.add('saved-topbar');
    const campusTitle = campusInfo
      ? (currentLang === 'en' ? campusInfo.labelEn : campusInfo.labelEs)
      : 'Santa Elena';
    document.getElementById('guestBannerText').textContent =
      `Santa Elena Estudio · ${guestSession.displayName} · ${campusTitle}`;
    topWipeBtn.textContent = currentLang === 'en' ? 'Sign out' : 'Cerrar sesión';
    secSignOutTitle.textContent = currentLang === 'en' ? 'Sign out' : 'Cerrar sesión';
    secSignOutDesc.textContent =
      currentLang === 'en'
        ? 'Your study chats stay saved on this computer by name and campus.'
        : 'Tus chats con maestras quedan guardados en este equipo solo con tu nombre y sede.';
    secWipeBtn.textContent = currentLang === 'en' ? 'Sign out' : 'Cerrar sesión';
    document.getElementById('secEmail').textContent = `Colegio Santa Elena · ${campusTitle}`;
    if (studyCard) {
      studyCard.classList.remove('hidden');
      document.getElementById('secSantaElenaCampusLabel').textContent =
        campusInfo
          ? `${currentLang === 'en' ? campusInfo.labelEn : campusInfo.labelEs} · ${currentLang === 'en' ? campusInfo.addressEn : campusInfo.addressEs}`
          : '-';
      document.getElementById('switchCampusMvdBtn').classList.toggle('active', guestSession.campusId === 'montevideo_malvin');
      document.getElementById('switchCampusLagBtn').classList.toggle('active', guestSession.campusId === 'lagomar');
    }
  } else {
    topbar.classList.add('saved-topbar');
    document.getElementById('guestBannerText').textContent =
      currentLang === 'en'
        ? `Saved account · ${guestSession.displayName}`
        : `Cuenta guardada · ${guestSession.displayName}`;
    topWipeBtn.textContent = currentLang === 'en' ? 'Sign out' : 'Cerrar sesión';
    secSignOutTitle.textContent = currentLang === 'en' ? 'Sign out of account' : 'Cerrar sesión de mi cuenta';
    secSignOutDesc.textContent =
      currentLang === 'en'
        ? 'Your data stays saved on this computer and you can sign back in with your name and password.'
        : 'Tus datos quedan guardados en este equipo y podés volver a entrar con tu nombre y contraseña.';
    secWipeBtn.textContent = currentLang === 'en' ? 'Sign out' : 'Cerrar sesión';
    document.getElementById('secEmail').textContent =
      currentLang === 'en' ? 'Saved account (name & password)' : 'Cuenta con nombre y contraseña guardada';
    if (studyCard) studyCard.classList.add('hidden');
  }

  document.getElementById('secDisplayName').textContent = guestSession.displayName;
  const secAvatar = document.getElementById('secAvatarCircle');
  if (secAvatar) secAvatar.textContent = getInitials(guestSession.displayName);
  document.getElementById('secPhoneNumber').textContent = guestSession.phoneNumber || '098 222 456';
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
  setButtonIconLabel(document.getElementById('toggleMicBtn'), SVG_ICONS.mic, 'Micrófono');
  setButtonIconLabel(document.getElementById('toggleCamBtn'), SVG_ICONS.cam, 'Cámara');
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

    const avatar = document.createElement('span');
    avatar.className = `avatar-circle${chat.type === 'vault' ? ' vault' : ''}`;
    avatar.textContent = getInitials(chat.title);

    const body = document.createElement('div');
    body.className = 'chat-item-body';
    const title = document.createElement('strong');
    title.textContent = chat.title;
    const sub = document.createElement('small');
    const last = chat.messages[chat.messages.length - 1];
    const phoneDisplay = chat.peerPhone || normalizeShortNumberOrNull(chat.peerUid) || deriveShortPhoneNumber(chat.peerUid || chat.id);
    sub.textContent = last
      ? last.plaintext
      : chat.type === 'vault'
        ? (currentLang === 'en' ? 'Encrypted vault' : 'Bóveda cifrada')
        : phoneDisplay;
    body.appendChild(title);
    body.appendChild(sub);

    btn.appendChild(avatar);
    btn.appendChild(body);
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
  const activeAvatar = document.getElementById('activeChatAvatar');
  if (activeAvatar) {
    activeAvatar.textContent = getInitials(chat.title);
    activeAvatar.className = `avatar-circle${chat.type === 'vault' ? ' vault' : ''}`;
  }
  document.getElementById('activeChatTitle').textContent = chat.title;
  const phoneDisplay = chat.peerPhone || normalizeShortNumberOrNull(chat.peerUid) || deriveShortPhoneNumber(chat.peerUid || chat.id);
  document.getElementById('activeChatSubtitle').textContent =
    chat.type === 'vault'
      ? `AES-256-GCM · ${guestSession?.phoneNumber || phoneDisplay}`
      : chat.type === 'teacher'
        ? `Santa Elena · ${phoneDisplay} · AES-256-GCM`
        : `${phoneDisplay} · AES-256-GCM`;

  const container = document.getElementById('messagesList');
  container.innerHTML = '';
  if (chat.messages.length === 0) {
    const empty = document.createElement('p');
    empty.className = 'muted';
    empty.textContent =
      currentLang === 'en'
        ? 'Write a message or attach a file to encrypt it with AES-256-GCM.'
        : 'Escribí un mensaje o adjuntá un archivo para cifrarlo con AES-256-GCM.';
    container.appendChild(empty);
    return;
  }

  chat.messages.forEach((m) => {
    const card = document.createElement('div');
    card.className = `msg-card${m.incoming ? ' incoming' : ''}`;
    if (m.incoming && m.senderName) {
      const senderEl = document.createElement('div');
      senderEl.className = 'msg-sender';
      senderEl.textContent = m.senderName;
      card.appendChild(senderEl);
    }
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
  const cleanText = String(plaintext || '').trim();
  if (!guestSession || !chat || !cleanText) return;
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const encoded = new TextEncoder().encode(cleanText);
  const ciphertext = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv },
    guestSession.aesKey,
    encoded
  );
  chat.messages.push({
    incoming: false,
    senderName: guestSession.displayName,
    plaintext: cleanText,
    ciphertextPreview: toBase64(ciphertext).slice(0, 32) + '...',
    ivPreview: toBase64(iv),
    time: new Date().toLocaleTimeString()
  });
  renderChatList();
  renderActiveChat();
  persistCurrentAccountState();

  // If chatting with a Santa Elena teacher, trigger an interactive reply
  const teacher = SANTA_ELENA_TEACHERS.find(
    (t) => t.uid === chat.peerUid || chat.title.toLowerCase().includes(t.name.toLowerCase())
  );
  if (teacher) {
    const targetChatId = chat.id;
    const replyText = buildOfflineTeacherReply(teacher, guestSession.displayName, cleanText);
    setTimeout(() => {
      if (guestSession) {
        receiveIncomingEncryptedMessage({
          chatId: targetChatId,
          senderName: teacher.name,
          plaintext: replyText
        });
      }
    }, 650);
  }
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
    incoming: true,
    senderName: senderName || targetChat.title,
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
    title: `${senderName || targetChat.title}`,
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

    // Center AI Studio vector sparkle emblem
    const cx = w / 2;
    const cy = h * 0.32;
    const spR = 26;
    ctx.save();
    ctx.fillStyle = c1;
    ctx.beginPath();
    ctx.moveTo(cx, cy - spR);
    ctx.quadraticCurveTo(cx + 4, cy - 4, cx + spR, cy);
    ctx.quadraticCurveTo(cx + 4, cy + 4, cx, cy + spR);
    ctx.quadraticCurveTo(cx - 4, cy + 4, cx - spR, cy);
    ctx.quadraticCurveTo(cx - 4, cy - 4, cx, cy - spR);
    ctx.closePath();
    ctx.fill();
    ctx.restore();

    ctx.fillStyle = 'rgba(255,255,255,0.94)';
    ctx.font = 'bold 26px sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText('FacuIA Short', w / 2, h * 0.40);
    ctx.fillStyle = 'rgba(220,235,248,0.82)';
    ctx.font = '18px sans-serif';
    ctx.fillText(reel.title.slice(0, 34), w / 2, h * 0.45);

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
    document.getElementById('reelCaptionText').textContent = 'Subí un video o tocá Sorpresa IA para crear un Short.';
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

  muteBtn.innerHTML = reelsMuted ? SVG_ICONS.volumeOff : SVG_ICONS.volumeUp;
  playBtn.innerHTML = reelsPaused ? SVG_ICONS.play : SVG_ICONS.pause;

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
    badgeEl.textContent = reel.sourceType === 'ai_generated' ? 'SHORT IA' : 'VIDEO USUARIO';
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
      showReelsBanner(`Nuevo Short IA publicado: "${title}"`);
    } else {
      showReelsBanner('FacuIA agregó un nuevo Short automático al feed.');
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
    meta.textContent = `${statusLabel} · Video: ${ad.videoFileName} · ${ad.impressions} vistas`;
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
      return `¡Bo! Te cuento: ${clean}. Avisame qué te parece.`;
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
    roleEl.textContent = msg.role === 'user' ? 'Vos' : 'FacuIA';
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

let authMode = 'register'; // 'register' | 'login' | 'study'

function setAuthMode(mode) {
  authMode = mode === 'login' || mode === 'study' ? mode : 'register';
  document.getElementById('modeRegisterBtn').classList.toggle('active', authMode === 'register');
  document.getElementById('modeLoginBtn').classList.toggle('active', authMode === 'login');
  document.getElementById('modeSantaElenaBtn').classList.toggle('active', authMode === 'study');

  const standardWrap = document.getElementById('standardAuthWrap');
  const studyForm = document.getElementById('studyAuthForm');
  if (authMode === 'study') {
    standardWrap.classList.add('hidden');
    studyForm.classList.remove('hidden');
  } else {
    standardWrap.classList.remove('hidden');
    studyForm.classList.add('hidden');
  }

  const submitBtn = document.getElementById('accountSubmitBtn');
  if (submitBtn) {
    submitBtn.textContent =
      authMode === 'register'
        ? (currentLang === 'en' ? 'Create and save account' : 'Crear y guardar cuenta')
        : (currentLang === 'en' ? 'Sign in' : 'Entrar a mi cuenta');
  }
  setAuthError('');
}

function selectStudyCampus(campusId) {
  selectedStudyCampus = SANTA_ELENA_CAMPUSES[campusId] ? campusId : null;
  document.getElementById('campusMontevideoBtn').classList.toggle('active', selectedStudyCampus === 'montevideo_malvin');
  document.getElementById('campusLagomarBtn').classList.toggle('active', selectedStudyCampus === 'lagomar');
  setAuthError('');
}

function applyLanguageUi() {
  const t = I18N[currentLang] || I18N.es;
  document.documentElement.lang = currentLang;

  const setTxt = (id, val) => {
    const el = document.getElementById(id);
    if (el) el.textContent = val;
  };

  setTxt('authSubtitleText', t.authSubtitle);
  setTxt('modeRegisterBtn', t.modeRegister);
  setTxt('modeLoginBtn', t.modeLogin);
  setTxt('modeSantaElenaBtn', t.modeStudy);
  setTxt('savedAccountsLabel', t.savedAccounts);
  setTxt('savedStudyLabel', t.savedStudy);
  setTxt('studyIntroTitle', t.studyIntroTitle);
  setTxt('studyIntroDesc', t.studyIntroDesc);
  const studyNameEl = document.getElementById('studyNameInput');
  if (studyNameEl) studyNameEl.placeholder = t.studyNamePh;
  setTxt('studySubmitBtn', t.studyEnterBtn);
  setTxt('enterGuestBtn', t.guestBtn);
  setTxt('authNoteText', t.authNote);

  setTxt('campusMvdTitle', currentLang === 'en' ? SANTA_ELENA_CAMPUSES.montevideo_malvin.labelEn : SANTA_ELENA_CAMPUSES.montevideo_malvin.labelEs);
  setTxt('campusMvdAddr', currentLang === 'en' ? SANTA_ELENA_CAMPUSES.montevideo_malvin.addressEn : SANTA_ELENA_CAMPUSES.montevideo_malvin.addressEs);
  setTxt('campusLagTitle', currentLang === 'en' ? SANTA_ELENA_CAMPUSES.lagomar.labelEn : SANTA_ELENA_CAMPUSES.lagomar.labelEs);
  setTxt('campusLagAddr', currentLang === 'en' ? SANTA_ELENA_CAMPUSES.lagomar.addressEn : SANTA_ELENA_CAMPUSES.lagomar.addressEs);

  const railLabels = {
    chats: t.railChats,
    reels: t.railReels,
    calls: t.railCalls,
    facuia: t.railFacuIa,
    builds: t.railBuilds,
    security: t.railConfig
  };
  document.querySelectorAll('.rail-btn[data-tab]').forEach((btn) => {
    const span = btn.querySelector('span:last-child');
    if (span && railLabels[btn.dataset.tab]) span.textContent = railLabels[btn.dataset.tab];
  });
  const exitSpan = document.querySelector('#railWipeBtn span:last-child');
  if (exitSpan) exitSpan.textContent = t.railExit;

  setTxt('filterAllChip', t.filterAll);
  setTxt('filterDirectChip', t.filterDirect);
  setTxt('filterTeachersChip', t.filterTeachers);
  setTxt('filterVaultChip', t.filterVault);
  setTxt('newChatToggleBtn', t.newChatBtn);
  const searchEl = document.getElementById('chatSearchInput');
  if (searchEl) searchEl.placeholder = t.searchChatsPh;
  const msgEl = document.getElementById('msgInput');
  if (msgEl) msgEl.placeholder = t.msgPlaceholder;
  setTxt('secLanguageTitle', t.secLangTitle);
  setTxt('secLanguageDesc', t.secLangDesc);
  setTxt('secSantaElenaTitle', t.secStudyTitle);
  setTxt('secLabelPhone', t.secPhoneLabel);
  setTxt('secLabelAccount', t.secAccountLabel);
  setTxt('secLabelType', t.secTypeLabel);

  ['authLangEsBtn', 'settingsLangEsBtn'].forEach((id) => {
    document.getElementById(id)?.classList.toggle('active', currentLang === 'es');
  });
  ['authLangEnBtn', 'settingsLangEnBtn'].forEach((id) => {
    document.getElementById(id)?.classList.toggle('active', currentLang === 'en');
  });

  setAuthMode(authMode);
  if (guestSession) {
    syncSessionViews();
  }
}

function selectAppLanguage(lang, markSelected = true) {
  currentLang = lang === 'en' ? 'en' : 'es';
  localStorage.setItem('facuedu_lang', currentLang);
  if (markSelected) {
    localStorage.setItem('facuedu_lang_selected', '1');
    document.getElementById('firstLaunchLangModal')?.classList.add('hidden');
  }
  applyLanguageUi();
}

async function refreshSavedAccountsList() {
  const wrap = document.getElementById('savedAccountsWrap');
  const list = document.getElementById('savedAccountsList');
  const studyWrap = document.getElementById('savedStudyAccountsWrap');
  const studyList = document.getElementById('savedStudyAccountsList');
  if (!wrap || !list) return;
  if (!window.desktopPlatform || typeof window.desktopPlatform.listLocalAccounts !== 'function') {
    wrap.classList.add('hidden');
    if (studyWrap) studyWrap.classList.add('hidden');
    return;
  }
  const accounts = await window.desktopPlatform.listLocalAccounts();
  list.innerHTML = '';
  if (studyList) studyList.innerHTML = '';

  const standardAccounts = Array.isArray(accounts)
    ? accounts.filter((a) => a.accountKind !== 'santa_elena_study')
    : [];
  const studyAccounts = Array.isArray(accounts)
    ? accounts.filter((a) => a.accountKind === 'santa_elena_study')
    : [];

  if (standardAccounts.length === 0) {
    wrap.classList.add('hidden');
  } else {
    wrap.classList.remove('hidden');
    standardAccounts.forEach((acct) => {
      const chip = document.createElement('button');
      chip.type = 'button';
      chip.className = 'chip';
      chip.textContent = `${acct.displayName} · ${acct.phoneNumber || ''}`;
      chip.addEventListener('click', () => {
        setAuthMode('login');
        document.getElementById('accountNameInput').value = acct.displayName;
        document.getElementById('accountPasswordInput').focus();
      });
      list.appendChild(chip);
    });
  }

  if (studyWrap && studyList) {
    if (studyAccounts.length === 0) {
      studyWrap.classList.add('hidden');
    } else {
      studyWrap.classList.remove('hidden');
      studyAccounts.forEach((acct) => {
        const campus = SANTA_ELENA_CAMPUSES[acct.campusId];
        const campusShort = campus ? (currentLang === 'en' ? campus.shortEn : campus.shortEs) : '';
        const chip = document.createElement('button');
        chip.type = 'button';
        chip.className = 'chip';
        chip.textContent = `${acct.displayName}${campusShort ? ` · ${campusShort}` : ''}`;
        chip.addEventListener('click', () => {
          setAuthMode('study');
          document.getElementById('studyNameInput').value = acct.displayName;
          if (acct.campusId) selectStudyCampus(acct.campusId);
        });
        studyList.appendChild(chip);
      });
    }
  }
}

async function openAuthenticatedShell(account) {
  await initSession({ isGuest: false, savedAccount: account });
  document.getElementById('authView').classList.add('hidden');
  document.getElementById('appShell').classList.remove('hidden');
  switchTab('chats');
}

// Event Wiring
document.getElementById('chooseSpanishFirstBtn').addEventListener('click', () => selectAppLanguage('es', true));
document.getElementById('chooseEnglishFirstBtn').addEventListener('click', () => selectAppLanguage('en', true));
document.getElementById('authLangEsBtn').addEventListener('click', () => selectAppLanguage('es', true));
document.getElementById('authLangEnBtn').addEventListener('click', () => selectAppLanguage('en', true));
document.getElementById('settingsLangEsBtn').addEventListener('click', () => selectAppLanguage('es', true));
document.getElementById('settingsLangEnBtn').addEventListener('click', () => selectAppLanguage('en', true));

document.getElementById('modeRegisterBtn').addEventListener('click', () => setAuthMode('register'));
document.getElementById('modeLoginBtn').addEventListener('click', () => setAuthMode('login'));
document.getElementById('modeSantaElenaBtn').addEventListener('click', () => setAuthMode('study'));

document.getElementById('campusMontevideoBtn').addEventListener('click', () => selectStudyCampus('montevideo_malvin'));
document.getElementById('campusLagomarBtn').addEventListener('click', () => selectStudyCampus('lagomar'));

document.getElementById('toggleAccountPasswordBtn').addEventListener('click', () => {
  const pwInput = document.getElementById('accountPasswordInput');
  const show = pwInput.type === 'password';
  pwInput.type = show ? 'text' : 'password';
  document.getElementById('toggleAccountPasswordBtn').innerHTML = show ? SVG_ICONS.eyeOff : SVG_ICONS.eye;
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
    const res = authMode === 'register'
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

document.getElementById('studyAuthForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  setAuthError('');
  const t = I18N[currentLang] || I18N.es;
  const nameInput = document.getElementById('studyNameInput');
  const name = nameInput.value.trim();
  if (!selectedStudyCampus) {
    setAuthError(t.campusError);
    return;
  }
  if (name.length < 2 || name.length > 50) {
    setAuthError(t.nameError);
    return;
  }
  const submitBtn = document.getElementById('studySubmitBtn');
  submitBtn.disabled = true;
  try {
    if (window.desktopPlatform && typeof window.desktopPlatform.registerStudyAccount === 'function') {
      const res = await window.desktopPlatform.registerStudyAccount({
        name,
        campusId: selectedStudyCampus
      });
      if (res && res.ok && res.account) {
        await openAuthenticatedShell(res.account);
      } else {
        setAuthError((res && res.error) || t.campusError);
      }
    } else {
      await openAuthenticatedShell({
        uid: `study_${crypto.randomUUID().replace(/-/g, '').slice(0, 12)}`,
        displayName: name,
        phoneNumber: deriveShortPhoneNumber(name),
        accountKind: 'santa_elena_study',
        campusId: selectedStudyCampus
      });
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
  const normalizedPhone = normalizeShortNumberOrNull(peerRaw) || deriveShortPhoneNumber(peerRaw || title);
  const teacherMatch = SANTA_ELENA_TEACHERS.find(
    (t) => t.uid === peerRaw || t.phoneNumber === normalizedPhone
  );
  const id = teacherMatch ? `study_${teacherMatch.uid}` : `chat_${crypto.randomUUID().slice(0, 8)}`;
  chats.unshift({
    id,
    title: teacherMatch ? `${teacherMatch.name} · ${currentLang === 'en' ? teacherMatch.subjectEn : teacherMatch.subjectEs}` : title,
    type: teacherMatch ? 'teacher' : (peerRaw ? 'direct' : 'vault'),
    peerUid: teacherMatch ? teacherMatch.uid : (peerRaw || guestSession.uid),
    peerPhone: teacherMatch ? teacherMatch.phoneNumber : (peerRaw ? normalizedPhone : guestSession.phoneNumber),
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
  await sendEncryptedText(`Documento cifrado: ${file.name} (${file.size} bytes) · SHA-256: ${hex}...`);
  e.target.value = '';
});

// Reels wiring
document.getElementById('toggleAiAutoBtn').addEventListener('click', () => {
  autoAiReelsEnabled = !autoAiReelsEnabled;
  const btn = document.getElementById('toggleAiAutoBtn');
  btn.textContent = autoAiReelsEnabled ? 'IA Auto: ON' : 'IA Auto: OFF';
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
  document.getElementById('reelMuteBtn').innerHTML = reelsMuted ? SVG_ICONS.volumeOff : SVG_ICONS.volumeUp;
});

document.getElementById('reelPlayPauseBtn').addEventListener('click', () => {
  reelsPaused = !reelsPaused;
  const videoEl = document.getElementById('reelVideoEl');
  if (!videoEl.classList.contains('hidden')) {
    if (reelsPaused) videoEl.pause();
    else videoEl.play().catch(() => {});
  }
  document.getElementById('reelPlayPauseBtn').innerHTML = reelsPaused ? SVG_ICONS.play : SVG_ICONS.pause;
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
  const statusEl = document.getElementById('adVideoStatusText');
  statusEl.textContent = `Video listo: ${file.name}`;
  statusEl.classList.remove('status-warn');
  statusEl.classList.add('status-ok');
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
    showAdFormFeedback('Para crear un anuncio es obligatorio adjuntar un video.');
    return;
  }
  if (!headline) {
    showAdFormFeedback('Escribí un título para el anuncio.');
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
  const statusEl = document.getElementById('adVideoStatusText');
  statusEl.textContent = 'Video obligatorio para crear el anuncio';
  statusEl.classList.remove('status-ok');
  statusEl.classList.add('status-warn');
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
  setButtonIconLabel(
    document.getElementById('toggleMicBtn'),
    micEnabled ? SVG_ICONS.mic : SVG_ICONS.micOff,
    micEnabled ? 'Micrófono' : 'Silenciado'
  );
});

document.getElementById('toggleCamBtn').addEventListener('click', () => {
  camEnabled = !camEnabled;
  if (mediaStream) {
    mediaStream.getVideoTracks().forEach((t) => {
      t.enabled = camEnabled;
    });
  }
  setButtonIconLabel(
    document.getElementById('toggleCamBtn'),
    camEnabled ? SVG_ICONS.cam : SVG_ICONS.camOff,
    camEnabled ? 'Cámara' : 'Cámara off'
  );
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
    statusEl.textContent = `No se encontraron instaladores (.exe, .dmg, .pkg, .AppImage, .deb, .apk, .ipa, .html) en ${result.archiveName}.`;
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

document.getElementById('copyPhoneNumberBtn')?.addEventListener('click', async () => {
  if (!guestSession?.phoneNumber) return;
  await copyTextSafely(guestSession.phoneNumber);
  const btn = document.getElementById('copyPhoneNumberBtn');
  if (btn) {
    btn.textContent = currentLang === 'en' ? 'Copied' : 'Copiado';
    setTimeout(() => {
      btn.textContent = currentLang === 'en' ? 'Copy' : 'Copiar';
    }, 1500);
  }
});

async function handleSwitchStudyCampus(newCampus) {
  if (!guestSession || guestSession.accountKind !== 'santa_elena_study') return;
  guestSession.campusId = newCampus;
  if (window.desktopPlatform && typeof window.desktopPlatform.updateStudyCampus === 'function') {
    await window.desktopPlatform.updateStudyCampus({ uid: guestSession.uid, campusId: newCampus });
  }
  ensureStudyTeachersSeeded(newCampus, guestSession.displayName);
  syncSessionViews();
  persistCurrentAccountState();
}

document.getElementById('switchCampusMvdBtn')?.addEventListener('click', () => handleSwitchStudyCampus('montevideo_malvin'));
document.getElementById('switchCampusLagBtn')?.addEventListener('click', () => handleSwitchStudyCampus('lagomar'));

if (localStorage.getItem('facuedu_lang_selected') !== '1') {
  document.getElementById('firstLaunchLangModal')?.classList.remove('hidden');
}
applyLanguageUi();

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
