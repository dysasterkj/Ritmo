// Ajustes, ecualizador, temporizador y perfiles
import { $, esc, h, invoke, emit, on, toast, fmt } from './util.js';
import { S, pref, setPref, setWords, undislike, removeDownload, loadAll } from './store.js';
import * as P from './player.js';
import * as eng from './engine.js';
import { dialog, ask, prompt, avatarHtml, avatarB64, clearAvatar, ICONS } from './common.js';
import { go } from './views.js';
import { setAmbient, AMBIENT_NAMES } from './lights.js';

export const LYR = [['Amarillo', '#FFD600'], ['Verde', '#2BE36A'], ['Rosa', '#FF5FA2'], ['Celeste', '#38BDF8'], ['Naranja', '#FF8A3D'], ['Blanco', '#FFFFFF']];
export const lyricColor = () => LYR[pref('lyric_color', 0)] ? LYR[pref('lyric_color', 0)][1] : LYR[0][1];
export const applyAccent = () => document.documentElement.style.setProperty('--accent', lyricColor());

const sw = (id, on_) => `<button class="sw ${on_ ? 'on' : ''}" id="${id}"></button>`;
const size = (n) => n > 1e9 ? (n / 1e9).toFixed(2) + ' GB' : n > 1e6 ? (n / 1e6).toFixed(1) + ' MB' : Math.round(n / 1e3) + ' KB';

export async function Settings() {
  const el = $('#main');
  const info = S.engine;
  const profs = S.profiles;
  const avs = {};
  for (const p of profs.list) avs[p.id] = p.spec === 'photo' ? await avatarB64(p.id) : null;
  el.innerHTML = `<div class="page"><h1>Ajustes</h1><div class="cards">
  <div class="glass scard"><h3>👤 Perfiles</h3><p>Cada perfil tiene sus propias favoritas, recientes, playlists y gustos.</p>
    ${profs.list.map((p) => `<div class="li" data-pf="${p.id}" style="cursor:pointer">${avatarHtml(p, 38, avs[p.id])}<div class="grow"><b>${esc(p.name)}</b><div class="sub">${p.id === profs.current ? 'En uso' : 'Tocar para cambiar'}</div></div><button class="btn sm" data-ed="${p.id}">Editar</button></div>`).join('')}
    <div style="margin-top:10px"><button class="btn sm" id="addp">＋ Nuevo perfil</button></div></div>

  <div class="glass scard"><h3>🧩 Widgets</h3><p>Mini reproductores flotantes que se quedan sobre el escritorio (también desde el icono de la bandeja). Arrástralos donde quieras; recuerdan su posición.</p>
    <div class="row wrap"><button class="btn" data-wg="s">Pequeño</button><button class="btn" data-wg="m">Mediano</button><button class="btn" data-wg="l">Grande</button></div></div>

  <div class="glass scard"><h3>💾 Respaldo</h3><p>Un solo archivo con todos tus perfiles (nombre y foto), favoritas, recientes, playlists, gustos y ajustes. Es el mismo formato de la app del teléfono: puedes pasar tu biblioteca de un lado a otro. No incluye el audio descargado.</p>
    <div class="row wrap"><button class="btn" id="bk">Guardar respaldo</button><button class="btn" id="rs">Restaurar respaldo</button></div></div>

  <div class="glass scard"><h3>⬆ Actualizaciones</h3><p>Ritmo para PC · versión ${esc(info.version)}</p><div id="upd" class="sub">Toca «Buscar» para ver si hay una versión nueva.</div>
    <div class="row wrap" style="margin-top:8px"><button class="btn" id="cu">Buscar actualización</button><button class="btn" id="ye">Actualizar motor ahora</button></div>
    <p style="margin-top:8px">Si YouTube deja de responder, actualiza el motor (yt-dlp). También se actualiza solo cada 24 h.</p><div id="yst" class="sub"></div></div>

  <div class="glass scard"><h3>🎛 Mix DJ</h3><p>Mezcla el final de una canción con el inicio de la siguiente, sin silencios.</p>
    <div class="li"><div class="grow">Mix DJ activado</div>${sw('mix', pref('mix_on', 0) === 1)}</div>
    <div class="li"><div class="grow">Duración de la mezcla: <b id="ms">${pref('mix_sec', 8)} s</b></div><input type="range" id="msr" min="3" max="20" value="${pref('mix_sec', 8)}" style="width:150px"></div>
    <div class="li"><div class="grow">Igualar el ritmo (BPM, aproximado)</div>${sw('beat', pref('mix_beat', 1) === 1)}</div>
    <div class="li"><div class="grow">Estilo</div><select class="field" id="cv" style="width:auto"><option value="3">Limpia (recomendada)</option><option value="0">Suave</option><option value="1">Corte rápido</option><option value="2">Lineal</option></select></div></div>

  <div class="glass scard"><h3>⬇ Descargas</h3>
    <div class="li"><div class="grow">Descargar al marcar ♥ favorita<div class="sub">Se guarda para oír sin conexión</div></div>${sw('adl', pref('auto_dl', 1) === 1)}</div>
    <div class="li"><div class="grow">Descargar mis 👍 «Me gusta»</div>${sw('tdl', pref('thumb_dl', 0) === 1)}</div>
    <div class="li"><div class="grow">Calidad del video</div><select class="field" id="vh" style="width:auto"><option>480</option><option>720</option><option>1080</option></select></div></div>

  <div class="glass scard"><h3>🎤 Letra</h3><p>Color con que se pinta la letra mientras suena (modo karaoke).</p>
    <div class="row wrap" id="lc">${LYR.map(([n, c], i) => `<button class="chip ${pref('lyric_color', 0) === i ? 'on' : ''}" data-c="${i}"><span class="dotc" style="background:${c};width:12px;height:12px;border:0;margin-right:6px;vertical-align:-1px"></span>${n}</button>`).join('')}</div>
    <p style="margin-top:12px;font-size:20px;font-weight:700"><span style="color:var(--accent)">♪ Así se ve la línea </span><span style="color:rgba(255,255,255,.5)">que suena</span></p></div>

  <div class="glass scard"><h3>💡 Luces del fondo</h3><p>Luces que laten con la música detrás de todo.</p><div class="row wrap" id="amb">${AMBIENT_NAMES.map((n, i) => `<button class="chip ${pref('ambient', 0) === i ? 'on' : ''}" data-a="${i}">${n}</button>`).join('')}</div></div>

  <div class="glass scard"><h3>🗂 Almacenamiento</h3><div id="sto"><span class="spinner"></span></div></div>

  <div class="glass scard"><h3>🛡 Filtro de contenido</h3><p>Palabras que no quieres en las sugerencias (separadas por coma). Las búsquedas que haces tú no se filtran.</p>
    <textarea class="field" id="words" style="min-height:70px">${esc(S.taste.words)}</textarea>
    <h3 style="margin-top:14px;font-size:15px">Canciones con 👎</h3><div id="dis"></div></div>

  <div class="glass scard"><h3>💚 Acerca de Ritmo</h3><p>Ritmo es una app personal de música: sin cuentas, sin anuncios y sin telemetría. El catálogo viene de YouTube.</p>
    <div class="li"><div class="grow"><b>Creada por Kelvin</b><div class="sub">Tienes preguntas o ideas: escríbeme por Instagram</div></div><button class="btn" id="ig">Instagram · @Kjota_</button></div>
    <p style="margin-top:10px;font-size:12px">Ritmo no está afiliada a YouTube ni a Google. Úsala solo con contenido que tengas derecho a escuchar.</p></div>
  </div></div>`;

  $('#cv').value = String(pref('mix_curve', 3)); $('#vh').value = String(pref('video_h', 720));
  const tog = (id, key, def) => { const b = $('#' + id); b.onclick = () => { const v = pref(key, def) === 1 ? 0 : 1; setPref(key, v); b.classList.toggle('on', v === 1); }; };
  tog('mix', 'mix_on', 0); tog('beat', 'mix_beat', 1); tog('adl', 'auto_dl', 1); tog('tdl', 'thumb_dl', 0);
  $('#msr').oninput = (e) => { $('#ms').textContent = e.target.value + ' s'; setPref('mix_sec', +e.target.value); };
  $('#cv').onchange = (e) => setPref('mix_curve', +e.target.value); $('#vh').onchange = (e) => setPref('video_h', +e.target.value);
  el.querySelectorAll('#lc [data-c]').forEach((b) => { b.onclick = () => { setPref('lyric_color', +b.dataset.c); applyAccent(); Settings(); }; });
  el.querySelectorAll('#amb [data-a]').forEach((b) => { b.onclick = () => { setAmbient(+b.dataset.a); Settings(); }; });
  $('#ig').onclick = () => invoke('openExternal', 'https://www.instagram.com/kjota_/');
  $('#words').onchange = (e) => { setWords(e.target.value); toast('Filtro guardado'); };

  // Perfiles
  el.querySelectorAll('[data-pf]').forEach((r) => { r.onclick = (e) => { if (e.target.closest('[data-ed]')) return; if (r.dataset.pf !== profs.current) invoke('prof:switch', r.dataset.pf); }; });
  el.querySelectorAll('[data-ed]').forEach((b) => { b.onclick = () => profileDialog(profs.list.find((p) => p.id === b.dataset.ed)); });
  $('#addp').onclick = () => profileDialog(null);
  // Widgets
  document.querySelectorAll('[data-wg]').forEach((b) => { b.onclick = async () => { const on_ = await invoke('widget:toggle', b.dataset.wg); toast(on_ ? 'Widget abierto' : 'Widget cerrado'); }; });
  // Respaldo
  $('#bk').onclick = async () => { const t = await invoke('backup:build'); const f = await invoke('backup:save', t, `ritmo-respaldo-${new Date().toISOString().slice(0, 10)}.json`); if (f) toast('Respaldo guardado en ' + f, 5000); };
  $('#rs').onclick = async () => {
    const t = await invoke('backup:open'); if (!t) return;
    if (!(await ask('Restaurar respaldo', 'Se mezclarán tus perfiles, favoritas, playlists y ajustes con los del archivo (los del archivo mandan) y Ritmo se recargará. ¿Seguir?', 'Restaurar'))) return;
    try { if (!(await invoke('backup:restore', t))) toast('Ese archivo no es un respaldo de Ritmo'); } catch (e) { toast('No se pudo restaurar: ' + e.message); }
  };
  // Actualizaciones
  $('#cu').onclick = async () => {
    const u = $('#upd'); u.textContent = 'Buscando…';
    const r = await invoke('update:check').catch(() => ({ error: 'Sin conexión' }));
    if (r.error) { u.textContent = r.error; return; }
    if (!r.available) { u.textContent = `Tienes la última versión (${r.current}).`; return; }
    u.innerHTML = `<b>Hay una versión nueva: ${esc(r.latest)}</b><div style="white-space:pre-wrap;margin:6px 0;user-select:text">${esc((r.notes || '').slice(0, 600))}</div><button class="btn pri" id="ins">Descargar e instalar</button><div class="prog" style="margin-top:8px"><i id="upg" style="width:0"></i></div>`;
    window.api.on('update:progress', (x) => { const b = $('#upg'); if (b) b.style.width = (x * 100) + '%'; });
    $('#ins').onclick = () => { $('#ins').disabled = true; invoke('update:install', r.url).catch((e) => toast('No se pudo actualizar: ' + e.message)); };
  };
  $('#ye').onclick = async () => { $('#yst').textContent = 'Actualizando el motor…'; try { const r = await invoke('engine:update', true); $('#yst').textContent = r.message || r.error || 'Listo'; } catch (e) { $('#yst').textContent = 'No se pudo: ' + e.message; } };

  // Almacenamiento
  invoke('storage').then((s) => {
    const total = s.music + s.videos + s.lyrics || 1;
    $('#sto').innerHTML = `<div class="bar2"><i style="width:${100 * s.music / total}%;background:var(--green)"></i><i style="width:${100 * s.videos / total}%;background:var(--violet)"></i><i style="width:${100 * s.lyrics / total}%;background:var(--orange)"></i></div>
      <p>Canciones ${size(s.music)} · Videos ${size(s.videos)} · Letras ${size(s.lyrics)}</p>
      <div class="row wrap"><button class="btn sm" data-o="music">Abrir canciones privadas</button><button class="btn sm" data-o="pubmusic">Abrir Música/Ritmo</button><button class="btn sm" data-o="pubvideo">Abrir Videos/Ritmo</button><button class="btn sm" id="cl">Borrar letras</button></div>
      <div style="max-height:200px;overflow:auto;margin-top:8px">${s.files.map((f) => { const t = S.lib.downloads.find((x) => x.id === f.id); return `<div class="li"><div class="grow" style="min-width:0"><div class="tt" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(t ? t.title : f.name)}</div><div class="sub">${size(f.size)}</div></div><button class="btn sm red" data-rm="${f.id}">Borrar</button></div>`; }).join('')}</div>`;
    $('#sto').querySelectorAll('[data-o]').forEach((b) => { b.onclick = () => invoke('openFolder', b.dataset.o); });
    $('#sto').querySelectorAll('[data-rm]').forEach((b) => { b.onclick = () => { removeDownload(b.dataset.rm); Settings(); }; });
    $('#cl').onclick = async () => { await invoke('cache:clear'); toast('Letras borradas'); Settings(); };
  });
  drawDis();
  function drawDis() {
    const ids = S.taste.ids;
    $('#dis').innerHTML = ids.length ? ids.map((id) => { const m = S.taste.meta[id] || []; return `<div class="li"><div class="grow" style="min-width:0"><div class="tt" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(m[0] || id)}</div><div class="sub">${esc(m[1] || '')}</div></div><button class="btn sm" data-u="${id}">Quitar 👎</button></div>`; }).join('') : '<p class="sub">Ninguna. Usa 👎 en una canción que no quieras que vuelva a sonar.</p>';
    $('#dis').querySelectorAll('[data-u]').forEach((b) => { b.onclick = () => { undislike(b.dataset.u); drawDis(); }; });
  }
}

// ---------------- Perfil (crear / editar)
function profileDialog(p) {
  const isNew = !p;
  let spec = p ? p.spec || 'letter' : 'letter';
  let photo = null; // base64 nuevo
  const d = dialog(`<h3>${isNew ? 'Nuevo perfil' : 'Editar perfil'}</h3>
    <div class="row" style="margin:10px 0"><div id="pv"></div><input class="field" id="nm" placeholder="Nombre" value="${esc(p ? p.name : '')}"></div>
    <p class="sub">Imagen</p><div class="row wrap" id="sp"><button class="optb" data-s="letter">Inicial</button><button class="optb" id="ph">📷 Foto…</button>${Object.entries(ICONS).map(([k, v]) => `<button class="optb" data-s="icon:${k}">${v}</button>`).join('')}</div>
    <input type="file" id="fi" accept="image/*" style="display:none">
    <div class="acts">${!isNew && S.profiles.list.length > 1 ? '<button class="btn red" id="del" style="margin-right:auto">Eliminar</button>' : ''}<button class="btn" data-close>Cancelar</button><button class="btn pri" id="ok">Guardar</button></div>`);
  const draw = async () => { const b = spec === 'photo' ? (photo || (p && await avatarB64(p.id))) : null; d.q('#pv').innerHTML = avatarHtml({ name: d.q('#nm').value || '?', spec }, 64, b); d.qa('#sp [data-s]').forEach((x) => x.classList.toggle('on', x.dataset.s === spec)); };
  draw();
  d.q('#nm').oninput = draw;
  d.qa('#sp [data-s]').forEach((b) => { b.onclick = () => { spec = b.dataset.s; draw(); }; });
  d.q('#ph').onclick = () => d.q('#fi').click();
  d.q('#fi').onchange = (e) => {
    const f = e.target.files[0]; if (!f) return;
    const img = new Image(); img.onload = () => {
      const c = document.createElement('canvas'); c.width = c.height = 256; const x = c.getContext('2d');
      const s = Math.min(img.width, img.height); x.drawImage(img, (img.width - s) / 2, (img.height - s) / 2, s, s, 0, 0, 256, 256);
      photo = c.toDataURL('image/jpeg', 0.85).split(',')[1]; spec = 'photo'; draw();
    };
    img.src = URL.createObjectURL(f);
  };
  const del = d.q('#del'); if (del) del.onclick = async () => { if (await ask('Eliminar perfil', `Se borrarán las favoritas y playlists de «${esc(p.name)}». ¿Seguro?`, 'Eliminar')) { d.close(); await invoke('prof:delete', p.id); if (S.profiles.current === p.id) location.reload(); else { S.profiles = await invoke('prof:state'); go('settings'); } } };
  d.q('#ok').onclick = async () => {
    const name = d.q('#nm').value.trim(); if (!name) return;
    const st = await invoke('prof:state');
    let id = p ? p.id : 'p' + Date.now().toString(36);
    if (spec === 'photo' && !photo && !(p && await avatarB64(p.id))) spec = 'letter';
    if (isNew) st.list.push({ id, name, spec }); else Object.assign(st.list.find((x) => x.id === id), { name, spec });
    await invoke('prof:set', st);
    if (photo) { await invoke('prof:avatar:set', id, photo); clearAvatar(id); }
    S.profiles = st; d.close(); emit('profiles'); go('settings');
  };
}

// ---------------- Ecualizador
const PRESETS = ['Normal', 'Bajos', 'Agudos', 'Rock', 'Voz', 'Pop'];
const FREQ = ['60 Hz', '230 Hz', '910 Hz', '3.6 kHz', '14 kHz'];
function presetDb(idx, i, n = 5) {
  const f = i / (n - 1);
  return [0, 6 * (1 - f) * (1 - f), 6 * f * f, 5 * Math.abs(2 * f - 1) - 1.5, 4 * (1 - Math.abs(2 * f - 1)) - 1 - 2 * f * f, 3 * Math.abs(2 * f - 1) - 0.5][idx] || 0;
}
export function eqDialog() {
  const d = dialog(`<h3>Ecualizador</h3><div class="li" style="border:0"><div class="grow">Activado</div>${sw('eon', pref('eq_on', 0) === 1)}</div>
    <div class="row wrap" id="pr">${PRESETS.map((n, i) => `<button class="chip ${pref('eq_preset', 0) === i ? 'on' : ''}" data-p="${i}">${n}</button>`).join('')}</div>
    <div class="eqs">${FREQ.map((f, i) => `<div class="eqb"><span id="ev${i}">${(pref('eq_b' + i, 0) / 100).toFixed(1)} dB</span><input type="range" orient="vertical" min="-1500" max="1500" step="50" value="${pref('eq_b' + i, 0)}" data-b="${i}"><span>${f}</span></div>`).join('')}</div>
    <div class="li"><div class="grow">Graves reforzados</div><input type="range" id="bs" min="0" max="1000" step="50" value="${pref('bass', 0)}" style="width:200px"></div>
    <div class="li"><div class="grow">Volumen extra</div><input type="range" id="ld" min="0" max="1500" step="100" value="${pref('loud', 0)}" style="width:200px"></div>
    <p class="sub">Se aplica a todo lo que suena, también durante el Mix DJ.</p>
    <div class="acts"><button class="btn" id="rz">Restablecer</button><button class="btn pri" data-close>Listo</button></div>`);
  const apply = () => eng.applyFx();
  d.q('#eon').onclick = (e) => { const v = pref('eq_on', 0) === 1 ? 0 : 1; setPref('eq_on', v); e.currentTarget.classList.toggle('on', v === 1); apply(); };
  d.qa('[data-b]').forEach((r) => { r.oninput = () => { setPref('eq_b' + r.dataset.b, +r.value); setPref('eq_preset', -1); d.q('#ev' + r.dataset.b).textContent = (r.value / 100).toFixed(1) + ' dB'; d.qa('#pr .chip').forEach((c) => c.classList.remove('on')); if (pref('eq_on', 0) !== 1) { setPref('eq_on', 1); d.q('#eon').classList.add('on'); } apply(); }; });
  d.qa('#pr [data-p]').forEach((c) => { c.onclick = () => { const k = +c.dataset.p; for (let i = 0; i < 5; i++) { const v = Math.round(presetDb(k, i) * 100); S.prefs['eq_b' + i] = v; const r = d.q(`[data-b="${i}"]`); r.value = v; d.q('#ev' + i).textContent = (v / 100).toFixed(1) + ' dB'; } setPref('eq_preset', k); setPref('eq_on', 1); d.q('#eon').classList.add('on'); d.qa('#pr .chip').forEach((x) => x.classList.toggle('on', x === c)); apply(); }; });
  d.q('#bs').oninput = (e) => { setPref('bass', +e.target.value); if (pref('eq_on', 0) !== 1) { setPref('eq_on', 1); d.q('#eon').classList.add('on'); } apply(); };
  d.q('#ld').oninput = (e) => { setPref('loud', +e.target.value); if (pref('eq_on', 0) !== 1) { setPref('eq_on', 1); d.q('#eon').classList.add('on'); } apply(); };
  d.q('#rz').onclick = () => { for (let i = 0; i < 5; i++) S.prefs['eq_b' + i] = 0; S.prefs.bass = 0; S.prefs.loud = 0; setPref('eq_preset', 0); apply(); d.close(); eqDialog(); };
}

// ---------------- Temporizador
export function sleepDialog() {
  const left = P.Sleep.left();
  const d = dialog(`<h3>Temporizador de apagado</h3><p class="sub">${P.Sleep.mode === 'min' ? `Se apaga en ${Math.ceil(left / 60)} min.` : P.Sleep.mode === 'song' ? 'Se detiene al terminar la canción.' : 'La música se detiene sola, con fundido.'}</p>
    <div class="opt">${[15, 30, 45, 60, 90].map((m) => `<button class="optb" data-m="${m}">${m} min</button>`).join('')}<button class="optb" data-m="song">Al terminar la canción</button></div>
    <div class="acts">${P.Sleep.mode ? '<button class="btn red" id="cn" style="margin-right:auto">Cancelar temporizador</button>' : ''}<button class="btn" data-close>Cerrar</button></div>`);
  d.qa('[data-m]').forEach((b) => { b.onclick = () => { b.dataset.m === 'song' ? P.Sleep.set('song') : P.Sleep.set('min', +b.dataset.m); d.close(); }; });
  const c = d.q('#cn'); if (c) c.onclick = () => { P.Sleep.cancel(); d.close(); };
}
