// Piezas de interfaz compartidas: filas de canciones, menús, diálogos y avatares
import { $, esc, fmt, h, thumb, thumbHq, toast, emit, invoke, mainArtistOf } from './util.js';
import { S, isLiked, isThumb, isDownloaded, toggleLiked, toggleThumb, dislike, undoDislike, pref, setPref, createPlaylist, addToPlaylist, enqueueDownload, S as ST } from './store.js';
import * as P from './player.js';


const PATHS = {
  play: 'M8 5v14l11-7z', pause: 'M6 5h4v14H6zm8 0h4v14h-4z', next: 'M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z', prev: 'M6 6h2v12H6zm3.5 6l8.5 6V6z',
  shuffle: 'M10.59 9.17L5.41 4 4 5.41l5.17 5.17 1.42-1.41zM14.5 4l2.04 2.04L4 18.59 5.41 20 17.96 7.46 20 9.5V4h-5.5zm.33 9.41l-1.41 1.41 3.13 3.13L14.5 20H20v-5.5l-2.04 2.04-3.13-3.13z',
  repeat: 'M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z',
  repeat1: 'M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4zm-4-2V9h-1l-2 1v1h1.5v4H13z',
  queue: 'M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z',
  mic: 'M12 14c1.66 0 3-1.34 3-3V5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z',
  eq: 'M10 20h4V4h-4v16zm-6 0h4v-8H4v8zM16 9v11h4V9h-4z',
  timer: 'M15 1H9v2h6V1zm-4 13h2V8h-2v6zm8.03-6.61l1.42-1.42c-.43-.51-.9-.99-1.41-1.41l-1.42 1.42C16.07 4.74 14.12 4 12 4c-4.97 0-9 4.03-9 9s4.02 9 9 9 9-4.03 9-9c0-2.12-.74-4.07-1.97-5.61zM12 20c-3.87 0-7-3.13-7-7s3.13-7 7-7 7 3.13 7 7-3.13 7-7 7z',
  mix: 'M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z',
  vol: 'M3 9v6h4l5 5V4L7 9H3zm13.5 3A4.5 4.5 0 0 0 14 7.97v8.05c1.48-.73 2.5-2.25 2.5-4.02z',
  up: 'M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z', down: 'M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z',
  heart: 'M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z',
  heart0: 'M16.5 3c-1.74 0-3.41.81-4.5 2.09C10.91 3.81 9.24 3 7.5 3 4.42 3 2 5.42 2 8.5c0 3.78 3.4 6.86 8.55 11.54L12 21.35l1.45-1.32C18.6 15.36 22 12.28 22 8.5 22 5.42 19.58 3 16.5 3zm-4.4 15.55l-.1.1-.1-.1C7.14 14.24 4 11.39 4 8.5 4 6.5 5.5 5 7.5 5c1.54 0 3.04.99 3.57 2.36h1.87C13.46 5.99 14.96 5 16.5 5c2 0 3.5 1.5 3.5 3.5 0 2.89-3.14 5.74-7.9 10.05z',
};
export const ico = (n, s = 22) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="currentColor" aria-hidden="true"><path d="${PATHS[n]}"/></svg>`;

export const ic = (name) => ({
  play: '▶', pause: '⏸', next: '⏭', prev: '⏮', more: '⋯', heart: '♥', heart0: '♡', up: '👍', down: '👎', queue: '☰', close: '✕',
  shuffle: '🔀', repeat: '🔁', repeat1: '🔂', down2: '⬇', plus: '＋', search: '🔍', home: '🏠', lib: '🎵', set: '⚙', lyr: '🎤', radio: '📻',
}[name] || name);

export function dialog(inner, { wide = false, cls = '' } = {}) {
  const sc = h(`<div class="scrim"><div class="glass dlg ${wide ? 'wide' : ''} ${cls}">${inner}</div></div>`);
  $('#layer').appendChild(sc);
  const close = () => { sc.remove(); document.removeEventListener('keydown', onKey, true); };
  const onKey = (e) => { if (e.key === 'Escape') { e.stopPropagation(); close(); } };
  document.addEventListener('keydown', onKey, true);
  sc.addEventListener('mousedown', (e) => { if (e.target === sc) close(); });
  const el = sc.firstElementChild;
  el.querySelectorAll('[data-close]').forEach((b) => b.addEventListener('click', close));
  return { el, close, q: (s) => el.querySelector(s), qa: (s) => [...el.querySelectorAll(s)] };
}
export function ask(title, text, okLabel = 'Aceptar') {
  return new Promise((res) => {
    const d = dialog(`<h3>${esc(title)}</h3><p class="sub">${text}</p><div class="acts"><button class="btn" data-close>Cancelar</button><button class="btn pri" id="ok">${esc(okLabel)}</button></div>`);
    d.q('#ok').onclick = () => { d.close(); res(true); };
    d.el.querySelector('[data-close]').addEventListener('click', () => res(false));
  });
}
export function prompt(title, value = '', placeholder = '', okLabel = 'Guardar') {
  return new Promise((res) => {
    const d = dialog(`<h3>${esc(title)}</h3><input type="text" class="field" id="v" placeholder="${esc(placeholder)}" value="${esc(value)}"><div class="acts"><button class="btn" data-close>Cancelar</button><button class="btn pri" id="ok">${esc(okLabel)}</button></div>`);
    const v = d.q('#v'); v.focus(); v.select();
    const done = () => { const x = v.value.trim(); d.close(); res(x || null); };
    d.q('#ok').onclick = done; v.onkeydown = (e) => { if (e.key === 'Enter') done(); };
    d.el.querySelector('[data-close]').addEventListener('click', () => res(null));
  });
}

let menuEl = null;
export function closeMenu() { if (menuEl) { menuEl.remove(); menuEl = null; } }
export function menu(x, y, items) {
  closeMenu();
  const m = h('<div class="menu"></div>');
  for (const it of items) {
    if (it === '-') { m.appendChild(h('<hr>')); continue; }
    if (!it) continue;
    const b = h(`<button><span class="mi">${it.icon || ''}</span><span>${esc(it.label)}</span></button>`);
    b.onclick = () => { closeMenu(); it.fn(); };
    m.appendChild(b);
  }
  $('#layer').appendChild(m); m.style.pointerEvents = 'auto';
  menuEl = m;
  const r = m.getBoundingClientRect();
  m.style.left = Math.min(x, innerWidth - r.width - 10) + 'px';
  m.style.top = Math.min(y, innerHeight - r.height - 10) + 'px';
  setTimeout(() => document.addEventListener('mousedown', function f(e) { if (!m.contains(e.target)) { closeMenu(); document.removeEventListener('mousedown', f); } }), 0);
  return m;
}

// ---------------- Menú de una canción
export function songMenu(t, x, y, extra = []) {
  const cur = P.now();
  menu(x, y, [
    { icon: '▶', label: 'Reproducir ahora', fn: () => P.playSong(t) },
    { icon: '⏭', label: 'Reproducir a continuación', fn: () => P.playNext(t) },
    { icon: '☰', label: 'Añadir a la cola', fn: () => P.addToQueue(t) },
    { icon: '＋', label: 'Añadir a una playlist…', fn: () => playlistPicker([t]) },
    '-',
    { icon: isLiked(t.id) ? '♥' : '♡', label: isLiked(t.id) ? 'Quitar de favoritas' : 'Favorita', fn: () => toggleLiked(t) },
    { icon: '👍', label: isThumb(t.id) ? 'Quitar «me gusta»' : 'Me gusta', fn: () => toggleThumb(t) },
    { icon: '👎', label: 'No recomendar', fn: () => { const u = dislike(t); toast('No se recomendará más'); if (cur && cur.id === t.id) P.next(); void u; } },
    '-',
    { icon: '📻', label: 'Iniciar mix de esta canción', fn: () => P.playSong(t) },
    { icon: '⬇', label: isDownloaded(t.id) ? 'Ya descargada · volver a descargar…' : 'Descargar…', fn: () => downloadDialog([t]) },
    { icon: '🎬', label: 'Descargar video…', fn: () => downloadDialog([t], true) },
    { icon: '👤', label: 'Ir al artista', fn: () => emit('artist', mainArtistOf(t.artist)) },
    { icon: 'ℹ', label: 'Créditos y detalles', fn: () => creditsDialog(t) },
    '-',
    { icon: '🔗', label: 'Copiar enlace', fn: () => { navigator.clipboard.writeText('https://youtu.be/' + t.id); toast('Enlace copiado'); } },
    { icon: '▷', label: 'Abrir en YouTube', fn: () => invoke('openExternal', 'https://www.youtube.com/watch?v=' + t.id) },
    { icon: '⚑', label: 'Denunciar (en YouTube)', fn: () => invoke('openExternal', 'https://www.youtube.com/watch?v=' + t.id) },
    ...(extra.length ? ['-', ...extra] : []),
  ]);
}

// ---------------- Filas y tarjetas
export function rowHtml(t, i, { num = false, on = false, keep = false } = {}) {
  const dlIcon = isDownloaded(t.id) ? '<span class="dl" title="Descargada">⬇</span>' : '';
  return `<div class="tr ${on ? 'on' : ''}" data-i="${i}" data-id="${t.id}">
    ${num ? `<span class="num">${on ? '<span class="eq-anim"><b></b><b></b><b></b></span>' : i + 1}</span>` : ''}
    <div class="th"><img loading="lazy" src="${thumb(t.id)}" style="width:100%;height:100%;object-fit:cover;transform:scale(1.34)"></div>
    <div class="tx"><div class="tt">${esc(t.title)}</div><div class="ta">${esc(t.artist)}</div></div>
    ${dlIcon}
    <button class="ib sm like ${isLiked(t.id) ? 'on keep' : ''}" title="Favorita">${isLiked(t.id) ? '♥' : '♡'}</button>
    <button class="ib sm more" title="Más opciones">⋯</button>
    <span class="du">${t.dur ? fmt(t.dur) : ''}</span>
  </div>`;
}
export function cardHtml(t, i) {
  const on = P.now() && P.now().id === t.id;
  return `<div class="card ${on ? 'on' : ''}" data-i="${i}" data-id="${t.id}">
    <div class="cv"><img loading="lazy" src="${thumbHq(t.id)}"><div class="play">▶</div></div>
    <div class="t">${esc(t.title)}</div><div class="a">${esc(t.artist)}</div></div>`;
}
/** Conecta clics de filas/tarjetas dentro de root. mode: 'song' (suena y sigue la radio) o 'list' (se reproduce la lista). */
export function wireTracks(root, getList, { mode = 'song', extra = () => [] } = {}) {
  root.addEventListener('click', (e) => {
    const row = e.target.closest('[data-id]'); if (!row || !root.contains(row)) return;
    const list = getList(); const t = list.find((x) => x.id === row.dataset.id) || list[+row.dataset.i]; if (!t) return;
    if (e.target.closest('.like')) { const v = toggleLiked(t); const b = e.target.closest('.like'); b.textContent = v ? '♥' : '♡'; b.classList.toggle('on', v); b.classList.toggle('keep', v); return; }
    if (e.target.closest('.more')) { const r = e.target.closest('.more').getBoundingClientRect(); songMenu(t, r.left - 200, r.bottom, extra(t, +row.dataset.i)); return; }
    if (mode === 'list') P.playQueue(list, list.indexOf(t) >= 0 ? list.indexOf(t) : +row.dataset.i);
    else P.playSong(t);
  });
  root.addEventListener('contextmenu', (e) => {
    const row = e.target.closest('[data-id]'); if (!row) return; e.preventDefault();
    const list = getList(); const t = list.find((x) => x.id === row.dataset.id); if (t) songMenu(t, e.clientX, e.clientY, extra(t, +row.dataset.i));
  });
}

// ---------------- Playlists
export function playlistPicker(tracks) {
  const d = dialog(`<h3>Añadir a una playlist</h3><div id="pl" style="max-height:44vh;overflow:auto"></div><div class="row" style="margin-top:10px"><input class="field" id="nn" placeholder="Nueva playlist…"><button class="btn pri" id="mk">Crear</button></div><div class="acts"><button class="btn" data-close>Cerrar</button></div>`);
  const draw = () => {
    d.q('#pl').innerHTML = S.lib.playlists.length ? S.lib.playlists.map((p) => `<div class="qline" data-p="${p.id}"><span>🎵</span><span class="grow">${esc(p.name)}</span><span class="sub">${p.tracks.length}</span></div>`).join('') : '<p class="sub">Aún no tienes playlists.</p>';
    d.qa('[data-p]').forEach((el) => { el.onclick = () => { const n = addToPlaylist(el.dataset.p, tracks); toast(n ? `Añadida a «${S.lib.playlists.find((p) => p.id === el.dataset.p).name}»` : 'Ya estaba en la playlist'); d.close(); }; });
  };
  draw();
  d.q('#mk').onclick = () => { const n = d.q('#nn').value.trim(); if (!n) return; createPlaylist(n, tracks); toast(`Playlist «${n}» creada`); d.close(); };
  d.q('#nn').onkeydown = (e) => { if (e.key === 'Enter') d.q('#mk').click(); };
}

// ---------------- Descargar
export function downloadDialog(tracks, video = false) {
  let kind = video ? 'video' : 'audio'; let where = 'off'; let fmt_ = 'mp3'; let q = 'high';
  const hasFfmpeg = S.engine.hasFfmpeg;
  const d = dialog(`<h3>Descargar ${tracks.length > 1 ? tracks.length + ' canciones' : '«' + esc(tracks[0].title) + '»'}</h3>
    <p class="sub">Elige qué bajar y dónde dejarlo.</p>
    <div class="opt" id="k"><button class="optb" data-v="audio">🎵 Audio</button><button class="optb" data-v="video">🎬 Video</button></div>
    <div class="opt" id="w"><button class="optb" data-v="off">📴 Sin conexión (privado en Ritmo)</button><button class="optb" data-v="loc">📁 Archivo en mi PC</button><button class="optb" data-v="both">Ambos</button></div>
    <div id="fa"><p class="sub" style="margin:10px 0 2px">Formato del archivo</p><div class="opt" id="f"><button class="optb" data-v="mp3">MP3</button><button class="optb" data-v="m4a">M4A</button><button class="optb" data-v="opus">Opus</button></div>
    <p class="sub" style="margin:10px 0 2px">Calidad</p><div class="opt" id="q"><button class="optb" data-v="best">Máxima</button><button class="optb" data-v="high">Alta</button><button class="optb" data-v="low">Ahorro</button></div></div>
    <div id="fv"><p class="sub" style="margin:10px 0 2px">Calidad del video</p><div class="opt" id="hh"><button class="optb" data-v="480">480p</button><button class="optb" data-v="720">720p</button><button class="optb" data-v="1080">1080p</button></div></div>
    ${hasFfmpeg ? '' : '<p class="sub">⚠ Falta ffmpeg en este equipo: el MP3 y el video con sonido pueden fallar.</p>'}
    <div class="acts"><button class="btn" data-close>Cancelar</button><button class="btn pri" id="go">Descargar</button></div>`);
  let height = pref('video_h', 720);
  const sync = () => {
    for (const [id, v] of [['k', kind], ['w', where], ['f', fmt_], ['q', q], ['hh', String(height)]]) d.qa(`#${id} .optb`).forEach((b) => b.classList.toggle('on', b.dataset.v === v));
    d.q('#fa').style.display = kind === 'audio' && where !== 'off' ? '' : 'none';
    d.q('#fv').style.display = kind === 'video' ? '' : 'none';
  };
  const bind = (id, set) => d.qa(`#${id} .optb`).forEach((b) => { b.onclick = () => { set(b.dataset.v); sync(); }; });
  bind('k', (v) => { kind = v; }); bind('w', (v) => { where = v; }); bind('f', (v) => { fmt_ = v; }); bind('q', (v) => { q = v; }); bind('hh', (v) => { height = +v; setPref('video_h', height); });
  sync();
  d.q('#go').onclick = () => { enqueueDownload(tracks, { video: kind === 'video', offline: where !== 'loc', local: where !== 'off', format: fmt_, quality: q, height }); d.close(); };
}

// ---------------- Créditos
export async function creditsDialog(t) {
  const d = dialog(`<h3>${esc(t.title)}</h3><p class="sub">${esc(t.artist)}</p><div id="c"><span class="spinner"></span> Leyendo detalles…</div><div class="acts"><button class="btn" data-close>Cerrar</button></div>`);
  try {
    const i = await invoke('songInfo', t.id);
    if (!i) throw new Error('sin datos');
    const rows = [['Artistas', i.artists], ['Álbum', i.album], ['Año', i.year], ['Género', i.genre], ['Canal', i.channel], ['Subida', i.uploadDate], ['Reproducciones', i.views ? i.views.toLocaleString('es') : null], ['Sello', i.label], ['Lanzamiento', i.released], ...i.credits].filter((r) => r[1]);
    d.q('#c').innerHTML = rows.length ? rows.map((r) => `<div class="li row" style="padding:6px 0;border-top:1px solid rgba(255,255,255,.07)"><span class="sub" style="width:150px">${esc(r[0])}</span><span class="grow" style="user-select:text">${esc(r[1])}</span></div>`).join('') + (i.copyright ? `<p class="sub">${esc(i.copyright)}</p>` : '') : '<p class="sub">YouTube no trae más detalles de esta canción.</p>';
  } catch { d.q('#c').innerHTML = '<p class="sub">No pude leer los detalles (¿sin conexión?).</p>'; }
}

// ---------------- Avatares y perfiles
const avCache = new Map();
export async function avatarB64(id) { if (!avCache.has(id)) avCache.set(id, await invoke('prof:avatar:get', id)); return avCache.get(id); }
export const clearAvatar = (id) => avCache.delete(id);
const ICONS = { music: '🎵', headphones: '🎧', guitar: '🎸', mic: '🎤', fire: '🔥', star: '⭐', heart: '💚', rocket: '🚀', moon: '🌙', sun: '☀️', car: '🚗', truck: '🚚' };
export function avatarHtml(p, size = 38, b64 = null) {
  const spec = p.spec || 'letter';
  let inner = esc((p.name || '?').trim().charAt(0).toUpperCase());
  if (spec === 'photo' && b64) inner = `<img src="data:image/jpeg;base64,${b64}">`;
  else if (spec.startsWith('icon:')) inner = ICONS[spec.slice(5)] || inner;
  else if (spec.startsWith('sym:')) inner = esc(spec.slice(4));
  return `<div class="avatar" style="width:${size}px;height:${size}px;font-size:${size * 0.46}px">${inner}</div>`;
}
export { ICONS };
