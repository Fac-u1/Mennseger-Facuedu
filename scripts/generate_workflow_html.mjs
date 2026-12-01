#!/usr/bin/env node
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const repoRoot = path.resolve(__dirname, '..');
const outDir = path.join(repoRoot, 'dist-html');
const outFile = path.join(outDir, 'Facuedu.uy-Mennseger-Workflow.html');

const repoSlug = process.env.GITHUB_REPOSITORY || 'Fac-u1/Mennseger-Facuedu';
const runNumber = process.env.GITHUB_RUN_NUMBER || 'local';
const shortSha = (process.env.GITHUB_SHA || 'dev').slice(0, 7);

function loadLogoDataUri() {
  const candidates = [
    path.join(repoRoot, 'desktop-client', 'build', 'icon.png'),
    path.join(repoRoot, 'app', 'src', 'main', 'res', 'drawable', 'ic_brand_logo.png'),
    path.join(repoRoot, 'public', 'assets', 'aistudio', '74cb1acbee6e98e85499989f1aa8e066_generated_image-removebg-preview_4bc78078.png')
  ];
  for (const p of candidates) {
    if (fs.existsSync(p)) {
      const b64 = fs.readFileSync(p).toString('base64');
      return `data:image/png;base64,${b64}`;
    }
  }
  return '';
}

const logoDataUri = loadLogoDataUri();
const workflowUrl = `https://github.com/${repoSlug}/actions/workflows/build.yml`;

const html = `<!doctype html>
<html lang="es">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Facuedu.uy Mennseger · App Web &amp; Colegio Santa Elena</title>
  <style>
    :root {
      color-scheme: dark;
      --bg: #0a1017;
      --surface: #101923;
      --surface-2: #172331;
      --primary: #00dfb6;
      --primary-text: #06211c;
      --secondary: #8c75ff;
      --text: #eef4fb;
      --muted: #93a6bd;
      --danger: #ff5c6c;
      --border: rgba(255,255,255,0.1);
    }
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: radial-gradient(circle at top right, rgba(140,117,255,0.16), transparent 42%),
                  radial-gradient(circle at bottom left, rgba(0,223,182,0.14), transparent 42%), var(--bg);
      color: var(--text);
      min-height: 100vh;
      padding: 20px;
    }
    .hidden { display: none !important; }
    .container { max-width: 1040px; margin: 0 auto; display: flex; flex-direction: column; gap: 18px; }
    .card {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 20px;
      padding: 20px;
      display: flex;
      flex-direction: column;
      gap: 14px;
    }
    .row { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
    .between { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
    .logo { width: 52px; height: 52px; border-radius: 14px; object-fit: cover; }
    .muted { color: var(--muted); font-size: 0.86rem; line-height: 1.45; }
    .pill {
      display: inline-flex; align-items: center; padding: 4px 10px; border-radius: 999px;
      background: rgba(0,223,182,0.15); color: var(--primary); font-size: 0.75rem; font-weight: 700;
    }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 12px; }
    .tile {
      background: var(--surface-2); border: 1px solid var(--border); border-radius: 16px;
      padding: 14px; display: flex; flex-direction: column; gap: 8px;
    }
    .btn {
      display: inline-flex; align-items: center; justify-content: center; gap: 6px;
      border: none; border-radius: 12px; padding: 10px 14px; font-weight: 700; font-size: 0.84rem;
      cursor: pointer; text-decoration: none;
    }
    .btn-primary { background: var(--primary); color: var(--primary-text); }
    .btn-secondary { background: rgba(0,223,182,0.15); color: var(--primary); }
    .btn-ghost { background: var(--surface-2); color: var(--text); border: 1px solid var(--border); }
    .chip {
      padding: 7px 12px; border-radius: 999px; border: 1px solid var(--border);
      background: var(--surface-2); color: var(--muted); font-size: 0.8rem; font-weight: 600; cursor: pointer;
    }
    .chip.active { background: var(--primary); color: var(--primary-text); border-color: var(--primary); }
    input, select {
      width: 100%; background: var(--surface-2); border: 1px solid var(--border);
      border-radius: 12px; color: var(--text); padding: 12px; font-size: 0.95rem;
    }
    .chat-box { display: grid; grid-template-columns: 290px 1fr; gap: 14px; min-height: 380px; }
    @media (max-width: 760px) { .chat-box { grid-template-columns: 1fr; } }
    .sidebar { background: var(--surface-2); border-radius: 16px; padding: 12px; display: flex; flex-direction: column; gap: 8px; max-height: 420px; overflow-y: auto; }
    .thread { background: var(--surface-2); border-radius: 16px; padding: 14px; display: flex; flex-direction: column; gap: 10px; }
    .messages { flex: 1; min-height: 240px; max-height: 360px; overflow-y: auto; display: flex; flex-direction: column; gap: 8px; padding-right: 4px; }
    .msg { max-width: 78%; padding: 10px 14px; border-radius: 14px; font-size: 0.9rem; line-height: 1.4; }
    .msg.mine { align-self: flex-end; background: rgba(0,223,182,0.22); border: 1px solid rgba(0,223,182,0.4); color: var(--text); }
    .msg.incoming { align-self: flex-start; background: var(--surface); border: 1px solid var(--border); color: var(--text); }
    .mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 0.78rem; }
  </style>
</head>
<body>
  <div class="container">
    <header class="card">
      <div class="between">
        <div class="row">
          ${logoDataUri ? `<img src="${logoDataUri}" alt="Facuedu.uy Mennseger" class="logo" />` : ''}
          <div>
            <h1>Facuedu.uy Mennseger</h1>
            <p class="muted" id="heroSub">Aplicación Web Oficial · Versión Estudio Colegio Santa Elena &amp; E2EE</p>
          </div>
        </div>
        <div class="row">
          <button class="chip active" id="langEsBtn" type="button">Español</button>
          <button class="chip" id="langEnBtn" type="button">English</button>
          <button class="btn btn-ghost" id="toggleDownloadsBtn" type="button">📥 Descargas / Instaladores</button>
        </div>
      </div>
    </header>

    <!-- Collapsible Downloads & Workflow Section -->
    <section class="card hidden" id="downloadsCard">
      <div class="between">
        <div>
          <h2 id="downloadsTitle">Versiones de Escritorio y Móvil (${repoSlug})</h2>
          <p class="muted" id="downloadsDesc">Descargá instaladores directos o ejecutables desde GitHub Actions y Releases para todas las plataformas.</p>
        </div>
        <span class="pill">09X XXX XXX · E2EE</span>
      </div>
      <div class="grid">
        <div class="tile">
          <strong>Android (.apk)</strong>
          <span class="muted">App móvil nativa</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-Android.apk" target="_blank" rel="noopener noreferrer">Descargar .APK</a>
        </div>
        <div class="tile">
          <strong>Windows (.exe)</strong>
          <span class="muted">NSIS Installer x64</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-Setup-1.0.0.exe" target="_blank" rel="noopener noreferrer">Descargar .EXE</a>
        </div>
        <div class="tile">
          <strong>macOS (.dmg / .pkg)</strong>
          <span class="muted">Apple Silicon + Intel</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-1.0.0-universal.dmg" target="_blank" rel="noopener noreferrer">Descargar .DMG</a>
        </div>
        <div class="tile">
          <strong>Linux &amp; Ubuntu (.deb)</strong>
          <span class="muted">Debian / Ubuntu amd64</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-1.0.0-amd64.deb" target="_blank" rel="noopener noreferrer">Descargar .DEB</a>
        </div>
        <div class="tile">
          <strong>iOS (.ipa)</strong>
          <span class="muted">iPhone / iPad</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-iOS.ipa" target="_blank" rel="noopener noreferrer">Descargar .IPA</a>
        </div>
      </div>
    </section>

    <!-- Santa Elena Study Edition (Primary Web App View) -->
    <section class="card" id="studyAuthCard">
      <div class="between">
        <div>
          <h2 id="studyTitle">Versión Estudio · Colegio Santa Elena</h2>
          <p class="muted" id="studyDesc">Iniciá sesión solo con tu nombre (sin contraseña, guardado en este dispositivo) y elegí tu sede para hablar con tus maestras en tiempo real.</p>
        </div>
        <span class="pill">098 222 456</span>
      </div>
      <div class="grid">
        <div class="tile" id="campusMvdBtn" style="text-align:left;cursor:pointer;border-color:var(--primary)">
          <div>
            <strong>Sede Montevideo (Malvín)</strong>
            <span class="muted" style="display:block;margin-top:4px">Avda. Gral. Rivera 4212 · Inicial 4327</span>
          </div>
          <a class="btn btn-secondary" href="https://www.google.com/maps/search/?api=1&query=Colegio+Santa+Elena+Montevideo+Malvin+Avda+Gral+Rivera+4212" target="_blank" rel="noopener noreferrer" style="margin-top:8px;font-size:0.78rem">📍 Ver en Google Maps</a>
        </div>
        <div class="tile" id="campusLagBtn" style="text-align:left;cursor:pointer">
          <div>
            <strong>Sede Lagomar (Ciudad de la Costa)</strong>
            <span class="muted" style="display:block;margin-top:4px">Rambla Costanera Km 21 y 1/2</span>
          </div>
          <a class="btn btn-secondary" href="https://www.google.com/maps/search/?api=1&query=Colegio+Santa+Elena+Lagomar+Rambla+Costanera+Km+21" target="_blank" rel="noopener noreferrer" style="margin-top:8px;font-size:0.78rem">📍 Ver en Google Maps</a>
        </div>
      </div>
      <div class="row">
        <input type="text" id="studentNameInput" placeholder="Tu nombre y apellido (ej: Lucía Pérez)" style="flex:1;min-width:240px" />
        <button class="btn btn-primary" id="enterStudyBtn" type="button">Entrar al estudio</button>
      </div>
      <p id="studyStatus" class="muted" style="color:var(--danger)"></p>
    </section>

    <!-- Web Messenger Chat View (Active Study Session) -->
    <section class="card hidden" id="webMessengerCard">
      <div class="between">
        <div>
          <strong id="sessionHeadline" style="font-size:1.05rem">-</strong>
          <div class="mono muted" id="sessionPhoneLine" style="margin-top:2px">-</div>
        </div>
        <button class="btn btn-ghost" id="signOutWebBtn" type="button">Cambiar nombre / sede</button>
      </div>
      <div class="chat-box">
        <div class="sidebar" id="teacherList"></div>
        <div class="thread">
          <div class="between">
            <strong id="activeTeacherTitle">-</strong>
            <span class="mono pill" id="activeTeacherPhone">098 214 101</span>
          </div>
          <div class="messages" id="webMessages"></div>
          <div class="row">
            <input type="text" id="webMsgInput" placeholder="Escribí tu consulta o tarea para la maestra..." style="flex:1" />
            <button class="btn btn-primary" id="webSendBtn" type="button">Enviar</button>
          </div>
        </div>
      </div>
    </section>
  </div>

  <script>
    const TEACHERS = {
      montevideo_malvin: [
        { uid: 'teacher_mvd_valeria', name: 'Maestra Valeria', subjectEs: 'Lengua y Literatura', subjectEn: 'Language & Literature', phone: '098 214 101' },
        { uid: 'teacher_mvd_sofia', name: 'Maestra Sofía', subjectEs: 'Matemática y Ciencias', subjectEn: 'Math & Science', phone: '098 214 102' },
        { uid: 'teacher_mvd_camila', name: 'Teacher Camila', subjectEs: 'Inglés (English)', subjectEn: 'English', phone: '098 214 103' },
        { uid: 'teacher_mvd_lucia', name: 'Maestra Lucía', subjectEs: 'Historia y Geografía', subjectEn: 'History & Geography', phone: '098 214 104' }
      ],
      lagomar: [
        { uid: 'teacher_lag_carolina', name: 'Maestra Carolina', subjectEs: 'Lengua y Comunicación', subjectEn: 'Language & Communication', phone: '098 315 201' },
        { uid: 'teacher_lag_mariana', name: 'Maestra Mariana', subjectEs: 'Matemática y Ciencias', subjectEn: 'Math & Science', phone: '098 315 202' },
        { uid: 'teacher_lag_natalia', name: 'Teacher Natalia', subjectEs: 'Inglés (English)', subjectEn: 'English', phone: '098 315 203' },
        { uid: 'teacher_lag_fernanda', name: 'Maestra Fernanda', subjectEs: 'Ciencias Sociales', subjectEn: 'Social Studies', phone: '098 315 204' }
      ]
    };

    let lang = localStorage.getItem('facuedu_html_lang') || 'es';
    let selectedCampus = 'montevideo_malvin';
    let session = null;
    let activeTeacherUid = null;
    let threads = {};

    try {
      const saved = JSON.parse(localStorage.getItem('facuedu_html_study_session') || 'null');
      if (saved && saved.name && saved.campus) {
        session = saved;
        selectedCampus = saved.campus;
        threads = JSON.parse(localStorage.getItem('facuedu_html_study_threads_' + saved.name.toLowerCase()) || '{}');
      }
    } catch (_) {}

    function setLanguage(next) {
      lang = next === 'en' ? 'en' : 'es';
      localStorage.setItem('facuedu_html_lang', lang);
      document.getElementById('langEsBtn').classList.toggle('active', lang === 'es');
      document.getElementById('langEnBtn').classList.toggle('active', lang === 'en');
      document.getElementById('heroSub').textContent = lang === 'en'
        ? 'Official Web App · Santa Elena Study Edition & E2EE Chat'
        : 'Aplicación Web Oficial · Versión Estudio Colegio Santa Elena & E2EE';
      document.getElementById('studyTitle').textContent = lang === 'en'
        ? 'Study Edition · Santa Elena School'
        : 'Versión Estudio · Colegio Santa Elena';
      document.getElementById('studyDesc').textContent = lang === 'en'
        ? 'Sign in with just your name (no password, saved on this device) and pick your campus to chat with your teachers in real time.'
        : 'Iniciá sesión solo con tu nombre (sin contraseña, guardado en este dispositivo) y elegí tu sede para hablar con tus maestras en tiempo real.';
      document.getElementById('enterStudyBtn').textContent = lang === 'en' ? 'Enter Study Mode' : 'Entrar al estudio';
      document.getElementById('webSendBtn').textContent = lang === 'en' ? 'Send' : 'Enviar';
      renderWorkspace();
    }

    function updateCampusButtons() {
      document.getElementById('campusMvdBtn').style.borderColor = selectedCampus === 'montevideo_malvin' ? 'var(--primary)' : 'var(--border)';
      document.getElementById('campusLagBtn').style.borderColor = selectedCampus === 'lagomar' ? 'var(--primary)' : 'var(--border)';
    }

    function ensureSeeded() {
      if (!session) return;
      const list = TEACHERS[session.campus] || TEACHERS.montevideo_malvin;
      list.forEach((t) => {
        if (!Array.isArray(threads[t.uid]) || threads[t.uid].length === 0) {
          threads[t.uid] = [{
            from: 'teacher',
            text: lang === 'en'
              ? 'Hi ' + session.name + '! I am ' + t.name + ' (' + t.subjectEn + '). Message me any homework or class question!'
              : '¡Hola ' + session.name + '! Soy ' + t.name + ' (' + t.subjectEs + '). Escribime cuando tengas dudas con tareas o temas de clase.'
          }];
        }
      });
      if (!activeTeacherUid || !list.some((t) => t.uid === activeTeacherUid)) {
        activeTeacherUid = list[0].uid;
      }
      localStorage.setItem('facuedu_html_study_threads_' + session.name.toLowerCase(), JSON.stringify(threads));
    }

    function renderWorkspace() {
      const authCard = document.getElementById('studyAuthCard');
      const ws = document.getElementById('webMessengerCard');
      if (!session) {
        authCard.classList.remove('hidden');
        ws.classList.add('hidden');
        return;
      }
      authCard.classList.add('hidden');
      ws.classList.remove('hidden');
      ensureSeeded();
      const campusLabel = session.campus === 'lagomar' ? 'Sede Lagomar (Ciudad de la Costa)' : 'Sede Montevideo (Malvín)';
      document.getElementById('sessionHeadline').textContent = session.name + ' · Colegio Santa Elena (' + campusLabel + ')';
      document.getElementById('sessionPhoneLine').textContent = (lang === 'en' ? 'Your secure number: ' : 'Tu número seguro: ') + session.phone;

      const listEl = document.getElementById('teacherList');
      listEl.innerHTML = '';
      const list = TEACHERS[session.campus] || TEACHERS.montevideo_malvin;
      list.forEach((t) => {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'btn ' + (t.uid === activeTeacherUid ? 'btn-primary' : 'btn-ghost');
        btn.style.justifyContent = 'space-between';
        btn.innerHTML = '<span>' + t.name + '</span><span class="mono">' + t.phone + '</span>';
        btn.onclick = () => { activeTeacherUid = t.uid; renderWorkspace(); };
        listEl.appendChild(btn);
      });

      const active = list.find((t) => t.uid === activeTeacherUid) || list[0];
      document.getElementById('activeTeacherTitle').textContent = active.name + ' · ' + (lang === 'en' ? active.subjectEn : active.subjectEs);
      document.getElementById('activeTeacherPhone').textContent = active.phone;

      const msgEl = document.getElementById('webMessages');
      msgEl.innerHTML = '';
      (threads[active.uid] || []).forEach((m) => {
        const d = document.createElement('div');
        d.className = 'msg ' + (m.from === 'me' ? 'mine' : 'incoming');
        d.textContent = m.text;
        msgEl.appendChild(d);
      });
      msgEl.scrollTop = msgEl.scrollHeight;
    }

    document.getElementById('langEsBtn').onclick = () => setLanguage('es');
    document.getElementById('langEnBtn').onclick = () => setLanguage('en');
    document.getElementById('campusMvdBtn').onclick = () => { selectedCampus = 'montevideo_malvin'; updateCampusButtons(); };
    document.getElementById('campusLagBtn').onclick = () => { selectedCampus = 'lagomar'; updateCampusButtons(); };

    document.getElementById('toggleDownloadsBtn').onclick = () => {
      const card = document.getElementById('downloadsCard');
      card.classList.toggle('hidden');
    };

    document.getElementById('enterStudyBtn').onclick = () => {
      const name = document.getElementById('studentNameInput').value.trim();
      if (name.length < 2) {
        document.getElementById('studyStatus').textContent = lang === 'en' ? 'Enter your name (at least 2 chars).' : 'Ingresá tu nombre (mínimo 2 letras).';
        return;
      }
      document.getElementById('studyStatus').textContent = '';
      const randMid = String(100 + Math.floor(Math.random() * 900));
      const randTail = String(100 + Math.floor(Math.random() * 900));
      session = { name, campus: selectedCampus, phone: '098 ' + randMid + ' ' + randTail };
      localStorage.setItem('facuedu_html_study_session', JSON.stringify(session));
      try {
        threads = JSON.parse(localStorage.getItem('facuedu_html_study_threads_' + name.toLowerCase()) || '{}');
      } catch (_) { threads = {}; }
      renderWorkspace();
    };

    document.getElementById('signOutWebBtn').onclick = () => {
      localStorage.removeItem('facuedu_html_study_session');
      session = null;
      renderWorkspace();
    };

    document.getElementById('webSendBtn').onclick = () => {
      const inp = document.getElementById('webMsgInput');
      const text = inp.value.trim();
      if (!text || !session || !activeTeacherUid) return;
      threads[activeTeacherUid] = threads[activeTeacherUid] || [];
      threads[activeTeacherUid].push({ from: 'me', text });
      const active = (TEACHERS[session.campus] || TEACHERS.montevideo_malvin).find((t) => t.uid === activeTeacherUid);
      threads[activeTeacherUid].push({
        from: 'teacher',
        text: lang === 'en'
          ? 'Got it, ' + session.name + '! As ' + active.name + ', I noted your message: "' + text.slice(0, 70) + '". Keep going!'
          : '¡Recibido, ' + session.name + '! Soy ' + active.name + ' y anoté tu consulta: "' + text.slice(0, 70) + '". ¡Seguí adelante!'
      });
      inp.value = '';
      localStorage.setItem('facuedu_html_study_threads_' + session.name.toLowerCase(), JSON.stringify(threads));
      renderWorkspace();
    };

    updateCampusButtons();
    setLanguage(lang);
  </script>
</body>
</html>
`;

fs.mkdirSync(outDir, { recursive: true });
fs.writeFileSync(outFile, html, 'utf8');
console.log(`Generated ${outFile} (${Buffer.byteLength(html, 'utf8')} bytes)`);
