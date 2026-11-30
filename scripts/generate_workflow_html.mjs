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
const runId = process.env.GITHUB_RUN_ID || '';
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
const workflowUrl = runId
  ? `https://github.com/${repoSlug}/actions/runs/${runId}`
  : `https://github.com/${repoSlug}/actions/workflows/build.yml`;

const html = `<!doctype html>
<html lang="es">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Facuedu.uy Mennseger · Web &amp; Workflow Downloads</title>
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
    .logo { width: 58px; height: 58px; border-radius: 16px; object-fit: cover; }
    .muted { color: var(--muted); font-size: 0.86rem; line-height: 1.45; }
    .pill {
      display: inline-flex; align-items: center; padding: 4px 10px; border-radius: 999px;
      background: rgba(0,223,182,0.15); color: var(--primary); font-size: 0.75rem; font-weight: 700;
    }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 12px; }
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
      border-radius: 12px; color: var(--text); padding: 10px 12px; font-size: 0.9rem;
    }
    .chat-box { display: grid; grid-template-columns: 280px 1fr; gap: 14px; min-height: 360px; }
    @media (max-width: 760px) { .chat-box { grid-template-columns: 1fr; } }
    .sidebar { background: var(--surface-2); border-radius: 16px; padding: 12px; display: flex; flex-direction: column; gap: 8px; }
    .thread { background: var(--surface-2); border-radius: 16px; padding: 14px; display: flex; flex-direction: column; gap: 10px; }
    .messages { flex: 1; min-height: 220px; max-height: 340px; overflow-y: auto; display: flex; flex-direction: column; gap: 8px; }
    .msg { max-width: 78%; padding: 10px 12px; border-radius: 14px; font-size: 0.88rem; }
    .msg.mine { align-self: flex-end; background: rgba(0,223,182,0.18); border: 1px solid rgba(0,223,182,0.35); }
    .msg.incoming { align-self: flex-start; background: var(--surface); border: 1px solid var(--border); }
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
            <p class="muted" id="heroSub">Build HTML descargable desde GitHub Workflows · Colegios &amp; E2EE</p>
          </div>
        </div>
        <div class="row">
          <button class="chip active" id="langEsBtn" type="button">Español</button>
          <button class="chip" id="langEnBtn" type="button">English</button>
          <a class="btn btn-ghost" href="${workflowUrl}" target="_blank" rel="noopener noreferrer" id="workflowLinkBtn">GitHub Workflow (#${runNumber} · ${shortSha})</a>
        </div>
      </div>
    </header>

    <section class="card">
      <div class="between">
        <div>
          <h2 id="downloadsTitle">Descargas directas de este Workflow (${repoSlug})</h2>
          <p class="muted" id="downloadsDesc">Instaladores compilados automáticamente por GitHub Actions para Android, iOS, Windows, macOS, Linux y este HTML.</p>
        </div>
        <span class="pill">09X XXX XXX · E2EE</span>
      </div>
      <div class="grid">
        <div class="tile">
          <strong>Android (.apk)</strong>
          <span class="muted">Android 7.0+ (API 24–36)</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-Android.apk" target="_blank" rel="noopener noreferrer">Descargar .APK</a>
        </div>
        <div class="tile">
          <strong>Windows (.exe)</strong>
          <span class="muted">NSIS Installer x64</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-Setup-1.0.0.exe" target="_blank" rel="noopener noreferrer">Descargar .EXE</a>
        </div>
        <div class="tile">
          <strong>macOS (.dmg / .pkg)</strong>
          <span class="muted">Universal Intel + Apple Silicon</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-1.0.0-universal.dmg" target="_blank" rel="noopener noreferrer">Descargar .DMG</a>
          <a class="btn btn-secondary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-1.0.0-universal.pkg" target="_blank" rel="noopener noreferrer">Descargar .PKG</a>
        </div>
        <div class="tile">
          <strong>Linux &amp; Ubuntu</strong>
          <span class="muted">.AppImage y .deb amd64</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-1.0.0-x86_64.AppImage" target="_blank" rel="noopener noreferrer">Descargar .AppImage</a>
          <a class="btn btn-secondary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-1.0.0-amd64.deb" target="_blank" rel="noopener noreferrer">Descargar .DEB</a>
        </div>
        <div class="tile">
          <strong>iOS (.ipa)</strong>
          <span class="muted">Compilado Xcode macOS</span>
          <a class="btn btn-primary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-iOS.ipa" target="_blank" rel="noopener noreferrer">Descargar .IPA</a>
        </div>
        <div class="tile">
          <strong>Web Portal (.html)</strong>
          <span class="muted">Archivo único portable offline</span>
          <a class="btn btn-secondary" href="https://github.com/${repoSlug}/releases/latest/download/Facuedu.uy-Mennseger-Workflow.html" target="_blank" rel="noopener noreferrer">Descargar .HTML</a>
        </div>
      </div>
    </section>

    <section class="card" id="studyAuthCard">
      <h2 id="studyTitle">Versión Estudio · Colegio Santa Elena</h2>
      <p class="muted" id="studyDesc">Iniciá sesión solo con tu nombre (sin contraseña, guardado en este dispositivo) y elegí tu sede para hablar con tus maestras.</p>
      <div class="grid">
        <button type="button" class="tile" id="campusMvdBtn" style="text-align:left;cursor:pointer;border-color:var(--primary)">
          <strong>Sede Montevideo (Malvín)</strong>
          <span class="muted">Avda. Gral. Rivera 4212 · Inicial 4327</span>
        </button>
        <button type="button" class="tile" id="campusLagBtn" style="text-align:left;cursor:pointer">
          <strong>Sede Lagomar (Ciudad de la Costa)</strong>
          <span class="muted">Rambla Costanera Km 21 y 1/2</span>
        </button>
      </div>
      <div class="row">
        <input type="text" id="studentNameInput" placeholder="Tu nombre y apellido" style="flex:1;min-width:200px" />
        <button class="btn btn-primary" id="enterStudyBtn" type="button">Entrar al estudio</button>
      </div>
      <p id="studyStatus" class="muted"></p>
    </section>

    <section class="card hidden" id="webMessengerCard">
      <div class="between">
        <div>
          <strong id="sessionHeadline">-</strong>
          <div class="mono muted" id="sessionPhoneLine">-</div>
        </div>
        <button class="btn btn-ghost" id="signOutWebBtn" type="button">Cambiar cuenta / sede</button>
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
            <input type="text" id="webMsgInput" placeholder="Escribí tu mensaje o consulta..." style="flex:1" />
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
        ? 'Downloadable HTML build from GitHub Workflows · Study & E2EE'
        : 'Build HTML descargable desde GitHub Workflows · Colegios & E2EE';
      document.getElementById('downloadsTitle').textContent = lang === 'en'
        ? 'Direct Downloads from this Workflow (${repoSlug})'
        : 'Descargas directas de este Workflow (${repoSlug})';
      document.getElementById('downloadsDesc').textContent = lang === 'en'
        ? 'Installers automatically built by GitHub Actions for Android, iOS, Windows, macOS, Linux, and this portable HTML.'
        : 'Instaladores compilados automáticamente por GitHub Actions para Android, iOS, Windows, macOS, Linux y este HTML.';
      document.getElementById('studyTitle').textContent = lang === 'en'
        ? 'Study Edition · Santa Elena School'
        : 'Versión Estudio · Colegio Santa Elena';
      document.getElementById('studyDesc').textContent = lang === 'en'
        ? 'Sign in with just your name (no password, saved on device) and pick your campus to chat with your teachers.'
        : 'Iniciá sesión solo con tu nombre (sin contraseña, guardado en este dispositivo) y elegí tu sede para hablar con tus maestras.';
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
              ? 'Hi ' + session.name + '! I am ' + t.name + ' (' + t.subjectEn + '). Message me any homework question!'
              : '¡Hola ' + session.name + '! Soy ' + t.name + ' (' + t.subjectEs + '). Escribime cuando tengas dudas o tareas.'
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
      const campusLabel = session.campus === 'lagomar' ? 'Sede Lagomar' : 'Sede Montevideo (Malvín)';
      document.getElementById('sessionHeadline').textContent = session.name + ' · Colegio Santa Elena (' + campusLabel + ')';
      document.getElementById('sessionPhoneLine').textContent = (lang === 'en' ? 'Your number: ' : 'Tu número: ') + session.phone;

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

    document.getElementById('enterStudyBtn').onclick = () => {
      const name = document.getElementById('studentNameInput').value.trim();
      if (name.length < 2) {
        document.getElementById('studyStatus').textContent = lang === 'en' ? 'Enter your name (at least 2 chars).' : 'Ingresá tu nombre (mínimo 2 letras).';
        return;
      }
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
      session = null;
      localStorage.removeItem('facuedu_html_study_session');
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
