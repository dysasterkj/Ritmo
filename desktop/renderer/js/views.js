// Pantallas: Inicio, Buscar, Biblioteca, Artista, Importar
import { $, esc, h, invoke, emit, on, thumb, thumbHq, toast, debounce, fmt, shuffle, pick, norm, mainArtistOf } from './util.js';
import { S, pref, setPref, save, addQuery, addSearchTrack, removeQuery, createPlaylist, addMood, removeMood, clean, slim, removeFromPlaylist, movePlaylistTrack, renamePlaylist, deletePlaylist, removeDownload, dislike, rememberMeta } from './store.js';
import * as P from './player.js';
import { GENERAL, POOLS, MOODS, TWISTS } from './pools.js';
import { rowHtml, cardHtml, wireTracks, dialog, prompt, ask, playlistPicker, downloadDialog, songMenu, menu } from './common.js';

export const R = { page: 'home', arg: null };
const main = () => $('#main');

export function go(page, arg = null) { R.page = page; R.arg = arg; emit('route'); render(); main().scrollTop = 0; }
export function render() {
  const f = { home: Home, search: Search, library: Library, playlist: PlaylistView, settings: () => import('./settings.js').then((m) => m.Settings()) }[R.page] || Home;
  f();
}
on('lib', () => { if (['library', 'playlist'].includes(R.page)) render(); });
on('now', () => markPlaying());
function markPlaying() {
  const id = P.now() && P.now().id;
  document.querySelectorAll('#main [data-id]').forEach((el) => el.classList.toggle('on', el.dataset.id === id));
}

// ======================================================= INICIO
const home = { mood: 0, shelves: [], loading: false, token: 0, loaded: false };
const gate = (n) => { let run = 0; const q = []; return async (fn) => { if (run >= n) await new Promise((r) => q.push(r)); run++; try { return await fn(); } finally { run--; const x = q.shift(); if (x) x(); } }; };

async function buildShelves(force) {
  const tok = ++home.token; home.loading = true; home.loaded = true;
  const mood = home.mood; const custom = mood >= MOODS.length ? S.moods[mood - MOODS.length] : null;
  const defs = [];
  if (mood === 0) {
    const y = new Date().getFullYear();
    defs.push({ t: 'Nuevos lanzamientos', q: `nuevos lanzamientos música ${y}`, n: 20 }, { t: 'Ranking · Top Chile', q: `top canciones más escuchadas chile ${y}`, n: 20, rank: true }, { t: 'Ranking · Top global', q: `top 50 global canciones más escuchadas ${y}`, n: 20, rank: true });
  }
  const pool = mood === 0 ? GENERAL : custom
    ? ['canciones', 'nuevo', 'clásicos', 'mix', 'top éxitos', 'playlist'].map((w, i) => ({ t: i ? `${custom.name} · ${w}` : custom.name, q: `${custom.query} ${w}` }))
    : [...(POOLS[mood] || []), ...shuffle(GENERAL).slice(0, 2)];
  const prev = new Set(home.shelves.map((s) => s.title));
  const picks = [...shuffle(pool.filter((d) => !prev.has(d.t))), ...shuffle(pool.filter((d) => prev.has(d.t)))].slice(0, mood === 0 ? 7 : 6);
  picks.forEach((d) => defs.push({ t: d.t, q: d.q + pick(TWISTS), n: 16, shuffle: true }));
  home.shelves = defs.map((d) => ({ title: d.t, tracks: null, rank: !!d.rank }));
  if (force || true) drawHome();
  const g = gate(3);
  await Promise.all(defs.map((d, k) => g(async () => {
    try {
      let r = await invoke('search', d.q, 25);
      r = clean(r); if (d.shuffle) r = shuffle(r);
      if (tok !== home.token) return;
      home.shelves[k].tracks = r.slice(0, d.n || 16);
      drawHome();
    } catch { if (tok === home.token) { home.shelves[k].tracks = []; drawHome(); } }
  })));
  if (tok !== home.token) return;
  home.loading = false;
  home.shelves = home.shelves.filter((s) => s.tracks && s.tracks.length);
  drawHome();
  if (mood === 0 && home.shelves.length) invoke('store:write', 'home_cache.json', JSON.stringify({ v: 2, shelves: home.shelves }));
}
async function Home() {
  const el = main();
  if (!home.loaded) {
    home.loaded = true;
    try {
      const c = JSON.parse(await invoke('store:read', 'home_cache.json') || 'null');
      if (c && c.v === 2 && c.shelves.length) { home.shelves = c.shelves; }
    } catch { /* sin caché */ }
    if (!home.shelves.length) { buildShelves(); }
  }
  drawHome(true);
}
function moodTile(name, i) {
  const grad = ['#1DB954,#2EE6C5', '#FF8A3D,#FF5FA2', '#3B82F6,#2EE6C5', '#FF5FA2,#8B7BFF', '#FF5FA2,#FF8A3D', '#8B7BFF,#3B82F6', '#2EE6C5,#1DB954'][i % 7];
  return `<button class="mood" data-mood="${i}" style="background:linear-gradient(135deg,${grad.split(',').map((c) => c + '55').join(',')})">${esc(name)}</button>`;
}
function drawHome(first = false) {
  if (R.page !== 'home') return;
  const el = main();
  const scroll = el.scrollTop;
  const chips = [...MOODS, ...S.moods.map((m) => m.name)];
  const liked = S.lib.thumbs.slice(0, 16);
  const rec = S.lib.recent;
  const shelfHtml = (s, k) => {
    if (!s.tracks) return `<div class="shelf-h"><h2>${esc(s.title)}</h2></div><div class="scroller">${'<div class="card"><div class="skeleton" style="aspect-ratio:1"></div></div>'.repeat(7)}</div>`;
    if (s.rank) return `<div class="shelf-h"><h2>${esc(s.title)}</h2></div><div class="rank" data-k="${k}">${s.tracks.slice(0, 12).map((t, i) => rowHtml(t, i, { num: true, on: P.now() && P.now().id === t.id })).join('')}</div>`;
    return `<div class="shelf-h"><h2>${esc(s.title)}</h2><button class="btn sm" data-all="${k}">▶ Reproducir</button></div><div class="scroller" data-k="${k}">${s.tracks.map((t, i) => cardHtml(t, i)).join('')}</div>`;
  };
  const extra = [];
  if (home.mood === 0 && liked.length) extra.push({ title: 'Te gustaron', tracks: liked });
  const all = [...extra, ...home.shelves];
  el.innerHTML = `<div class="page">
    <div class="top"><div class="grow"><h1>${greeting()}</h1><div class="sub">Música sin cuentas ni anuncios · todo desde YouTube</div></div>
      <button class="btn" id="rf" title="Buscar otras sugerencias">↻ Actualizar</button></div>
    <div class="chips" id="chips">${chips.map((c, i) => `<button class="chip ${home.mood === i ? 'on' : ''}" data-m="${i}" ${i >= MOODS.length ? 'title="Clic derecho para borrar"' : ''}>${esc(c)}</button>`).join('')}<button class="chip" id="addm">＋ Crear</button></div>
    ${home.mood === 0 && rec.length ? `<div class="shelf-h"><h2>Para seguir escuchando</h2></div><div class="scroller" data-k="rec">${rec.slice(0, 14).map((t, i) => cardHtml(t, i)).join('')}</div>` : ''}
    ${all.map((s, k) => shelfHtml(s, k)).join('')}
    ${home.mood === 0 ? `<div class="shelf-h"><h2>Estados de ánimo y momentos</h2></div><div class="mood-grid">${[...MOODS.slice(1), ...S.moods.map((m) => m.name)].map((m, i) => moodTile(m, i)).join('')}<button class="mood add" id="addm2">＋ Crear el tuyo</button></div>` : ''}
    ${!all.length && !home.loading ? '<p class="sub">No pude cargar sugerencias. Revisa tu conexión y pulsa «Actualizar».</p>' : ''}
  </div>`;
  el.scrollTop = scroll;
  const lists = { rec: rec.slice(0, 14) };
  all.forEach((s, k) => { if (s.tracks) lists[k] = s.tracks; });
  $('#rf').onclick = () => { home.shelves = []; drawHome(); buildShelves(true); };
  el.querySelectorAll('[data-m]').forEach((b) => { b.onclick = () => { home.mood = +b.dataset.m; home.shelves = []; drawHome(); buildShelves(); }; b.oncontextmenu = (e) => { e.preventDefault(); const i = +b.dataset.m; if (i >= MOODS.length) menu(e.clientX, e.clientY, [{ icon: '🗑', label: `Borrar «${S.moods[i - MOODS.length].name}»`, fn: () => { removeMood(i - MOODS.length); home.mood = 0; home.shelves = []; buildShelves(); } }]); }; });
  el.querySelectorAll('.mood[data-mood]').forEach((b) => { b.onclick = () => { const i = +b.dataset.mood; home.mood = i + 1; home.shelves = []; drawHome(); buildShelves(); el.scrollTop = 0; }; });
  const mk = async () => { const n = await prompt('Crear estado de ánimo', '', 'Ej.: Cuarteto, Música para cocinar…', 'Crear'); if (!n) return; addMood(n, n); home.mood = MOODS.length + S.moods.length - 1; home.shelves = []; drawHome(); buildShelves(); };
  $('#addm').onclick = mk; const a2 = $('#addm2'); if (a2) a2.onclick = mk;
  el.querySelectorAll('[data-all]').forEach((b) => { b.onclick = () => P.playQueue(lists[b.dataset.all], 0); });
  el.querySelectorAll('[data-k]').forEach((box) => wireTracks(box, () => lists[box.dataset.k] || [], { mode: 'song' }));
}
function greeting() { const hr = new Date().getHours(); return hr < 6 ? 'Buenas noches' : hr < 13 ? 'Buenos días' : hr < 20 ? 'Buenas tardes' : 'Buenas noches'; }

// ======================================================= BUSCAR
const srch = { q: '', res: null, loading: false, tok: 0 };
export function Search() {
  const el = main();
  el.innerHTML = `<div class="page"><h1>Buscar</h1>
    <div class="search-box glass sm"><span>🔍</span><input id="q" placeholder="Canciones, artistas, álbumes…" value="${esc(srch.q)}" autocomplete="off"><button class="ib sm" id="x" title="Borrar" style="${srch.q ? '' : 'display:none'}">✕</button></div>
    <div id="out"></div></div>`;
  const q = $('#q'); q.focus(); q.setSelectionRange(q.value.length, q.value.length);
  const run = async (txt) => {
    srch.q = txt; $('#x').style.display = txt ? '' : 'none';
    if (!txt.trim()) { srch.res = null; draw(); return; }
    const tok = ++srch.tok; srch.loading = true; draw();
    try { const r = await invoke('search', txt, 30, 25 * 60); if (tok !== srch.tok) return; srch.res = r; rememberMeta(r); }
    catch (e) { if (tok !== srch.tok) return; srch.res = []; toast('No pude buscar: ' + String(e.message).slice(0, 100)); }
    srch.loading = false; draw();
  };
  const deb = debounce(run, 550);
  q.oninput = () => { srch.q = q.value; $('#x').style.display = q.value ? '' : 'none'; if (!q.value.trim()) { srch.res = null; draw(); } else deb(q.value); };
  q.onkeydown = (e) => { if (e.key === 'Enter') { addQuery(q.value); run(q.value); } };
  $('#x').onclick = () => { q.value = ''; run(''); q.focus(); };
  function draw() {
    const out = $('#out'); if (!out) return;
    if (srch.loading) { out.innerHTML = '<div style="padding:20px"><span class="spinner"></span> Buscando…</div>'; return; }
    if (srch.res) {
      out.innerHTML = srch.res.length ? `<div class="row" style="margin:14px 0 6px"><button class="btn pri" id="pa">▶ Reproducir todo</button><button class="btn" id="ps">🔀 Aleatorio</button></div><div id="rl">${srch.res.map((t, i) => rowHtml(t, i, { on: P.now() && P.now().id === t.id })).join('')}</div>` : '<p class="sub" style="padding:20px">No encontré nada. Prueba con otras palabras.</p>';
      if (srch.res.length) {
        $('#pa').onclick = () => P.playQueue(srch.res, 0); $('#ps').onclick = () => P.playShuffled(srch.res);
        const box = $('#rl'); wireTracks(box, () => srch.res, { mode: 'song' });
        box.addEventListener('click', (e) => { const r = e.target.closest('[data-id]'); if (r && !e.target.closest('.like,.more')) addSearchTrack(srch.res.find((t) => t.id === r.dataset.id)); });
      }
      return;
    }
    out.innerHTML = `${S.searchTracks.length ? `<h2>Búsquedas recientes</h2><div class="recent-covers">${S.searchTracks.map((t) => `<div class="rc" data-id="${t.id}"><div class="cv" style="position:relative;aspect-ratio:1;overflow:hidden;border-radius:10px"><img src="${thumbHq(t.id)}" style="position:absolute;inset:0;width:100%;height:100%;object-fit:cover;transform:scale(1.34)"></div><div class="t">${esc(t.title)}</div></div>`).join('')}</div>` : ''}
      ${S.searchQueries.map((s) => `<div class="qline" data-q="${esc(s)}"><span class="sub">🕘</span><span class="grow">${esc(s)}</span><button class="ib sm" data-fill="${esc(s)}" title="Rellenar">↖</button><button class="ib sm" data-del="${esc(s)}" title="Quitar">✕</button></div>`).join('')}
      ${!S.searchTracks.length && !S.searchQueries.length ? '<p class="sub" style="padding:24px">Escribe para buscar música. Se reproduce desde YouTube, sin anuncios.</p>' : ''}`;
    out.querySelectorAll('.rc').forEach((c) => { c.onclick = () => P.playSong(S.searchTracks.find((t) => t.id === c.dataset.id)); });
    out.querySelectorAll('[data-q]').forEach((l) => { l.onclick = () => { q.value = l.dataset.q; run(l.dataset.q); }; });
    out.querySelectorAll('[data-fill]').forEach((b) => { b.onclick = (e) => { e.stopPropagation(); q.value = b.dataset.fill; q.focus(); }; });
    out.querySelectorAll('[data-del]').forEach((b) => { b.onclick = (e) => { e.stopPropagation(); removeQuery(b.dataset.del); draw(); }; });
  }
  draw();
}

// ======================================================= BIBLIOTECA
const lib = { tab: 'liked' };
const TABS = [['liked', '♥ Favoritas'], ['downloads', '⬇ Descargadas'], ['recent', '🕘 Recientes'], ['thumbs', '👍 Te gustaron'], ['playlists', '🎵 Playlists']];
export function Library() {
  const el = main();
  const list = lib.tab === 'playlists' ? [] : S.lib[lib.tab];
  el.innerHTML = `<div class="page"><div class="top"><h1 class="grow">Biblioteca</h1>
    <button class="btn" id="imp">⬇ Importar playlist</button></div>
    <div class="chips">${TABS.map(([k, n]) => `<button class="chip ${lib.tab === k ? 'on' : ''}" data-t="${k}">${n}${k !== 'playlists' ? ` · ${S.lib[k].length}` : ` · ${S.lib.playlists.length}`}</button>`).join('')}</div>
    <div id="body"></div></div>`;
  el.querySelectorAll('[data-t]').forEach((b) => { b.onclick = () => { lib.tab = b.dataset.t; Library(); }; });
  $('#imp').onclick = importDialog;
  const body = $('#body');
  if (lib.tab === 'playlists') {
    body.innerHTML = `<div class="row" style="margin:6px 0 12px"><button class="btn pri" id="np">＋ Nueva playlist</button></div>
      <div class="cards" style="grid-template-columns:repeat(auto-fill,minmax(230px,1fr))">${S.lib.playlists.map((p) => `<div class="glass sm scard" style="cursor:pointer;padding:14px" data-p="${p.id}"><div style="font-size:30px">🎵</div><b>${esc(p.name)}</b><div class="sub">${p.tracks.length} canciones</div></div>`).join('')}</div>
      ${S.lib.playlists.length ? '' : '<p class="sub">Crea una playlist o importa una de YouTube, Spotify o Deezer.</p>'}`;
    $('#np').onclick = async () => { const n = await prompt('Nueva playlist', '', 'Nombre'); if (n) { createPlaylist(n); } };
    body.querySelectorAll('[data-p]').forEach((c) => { c.onclick = () => go('playlist', c.dataset.p); });
    return;
  }
  if (!list.length) { body.innerHTML = `<p class="sub" style="padding:20px">${{ liked: 'Toca ♥ en una canción para guardarla aquí (y se descarga sola).', downloads: 'Aquí aparecen las canciones que descargas para oír sin conexión.', recent: 'Todavía no escuchaste nada.', thumbs: 'Las canciones con 👍 aparecen aquí y mejoran tus recomendaciones.' }[lib.tab]}</p>`; return; }
  body.innerHTML = `<div class="row" style="margin:4px 0 10px"><button class="btn pri" id="pa">▶ Reproducir</button><button class="btn" id="ps">🔀 Aleatorio</button><button class="btn" id="dl">⬇ Descargar todo</button>${lib.tab === 'downloads' ? '<button class="btn" id="of">📁 Abrir carpeta</button>' : ''}</div><div id="rl">${list.map((t, i) => rowHtml(t, i, { num: true, on: P.now() && P.now().id === t.id })).join('')}</div>`;
  $('#pa').onclick = () => P.playQueue(list, 0); $('#ps').onclick = () => P.playShuffled(list); $('#dl').onclick = () => downloadDialog(list);
  const of = $('#of'); if (of) of.onclick = () => invoke('openFolder', 'music');
  wireTracks($('#rl'), () => list, { mode: 'list', extra: (t) => lib.tab === 'downloads' ? [{ icon: '🗑', label: 'Borrar descarga', fn: () => removeDownload(t.id) }] : [] });
}

function PlaylistView() {
  const p = S.lib.playlists.find((x) => x.id === R.arg);
  if (!p) return go('library');
  const el = main();
  el.innerHTML = `<div class="page"><button class="btn sm" id="bk">← Biblioteca</button>
    <div class="top" style="margin-top:12px"><div class="grow"><h1>${esc(p.name)}</h1><div class="sub">${p.tracks.length} canciones</div></div>
    <button class="btn pri" id="pa">▶ Reproducir</button><button class="btn" id="ps">🔀</button><button class="btn" id="dl">⬇</button><button class="btn" id="rn">✎ Renombrar</button><button class="btn red" id="rm">🗑</button></div>
    <div id="rl">${p.tracks.map((t, i) => rowHtml(t, i, { num: true, on: P.now() && P.now().id === t.id })).join('')}</div>${p.tracks.length ? '' : '<p class="sub">Vacía. Añade canciones desde el menú ⋯ de cualquier canción.</p>'}</div>`;
  $('#bk').onclick = () => go('library');
  $('#pa').onclick = () => P.playQueue(p.tracks, 0); $('#ps').onclick = () => P.playShuffled(p.tracks); $('#dl').onclick = () => downloadDialog(p.tracks);
  $('#rn').onclick = async () => { const n = await prompt('Renombrar playlist', p.name); if (n) renamePlaylist(p.id, n); };
  $('#rm').onclick = async () => { if (await ask('Borrar playlist', `¿Borrar «${esc(p.name)}»? Las canciones no se borran de ningún otro lugar.`, 'Borrar')) { deletePlaylist(p.id); go('library'); } };
  wireTracks($('#rl'), () => p.tracks, { mode: 'list', extra: (t, i) => [{ icon: '↑', label: 'Subir', fn: () => movePlaylistTrack(p.id, i, i - 1) }, { icon: '↓', label: 'Bajar', fn: () => movePlaylistTrack(p.id, i, i + 1) }, { icon: '✕', label: 'Quitar de la playlist', fn: () => removeFromPlaylist(p.id, t.id) }] });
}

// ======================================================= ARTISTA
on('artist', (name) => artistDialog(name));
export async function artistDialog(name) {
  const d = dialog(`<div class="row"><div class="grow"><h3 style="font-size:26px;margin:0">${esc(name)}</h3><div class="sub">Artista</div></div><button class="ib" data-close>✕</button></div>
    <div class="row" style="margin:12px 0"><button class="btn pri" id="pl">▶ Reproducir</button><button class="btn" id="mx">📻 Mezclar</button><button class="btn red" id="no">🚫 No recomendar</button></div>
    <h2>Populares</h2><div id="pop"><span class="spinner"></span></div><h2>Álbumes y playlists</h2><div id="alb"><span class="spinner"></span></div>`, { wide: true });
  let tracks = [];
  invoke('search', name + ' canciones', 25, 720).then((r) => {
    tracks = r.filter((t) => norm(t.artist + t.title).includes(norm(name).split(' ')[0])).slice(0, 15);
    if (tracks.length < 5) tracks = r.slice(0, 15);
    d.q('#pop').innerHTML = tracks.map((t, i) => rowHtml(t, i, { num: true })).join('');
    wireTracks(d.q('#pop'), () => tracks, { mode: 'list' });
  }).catch(() => { d.q('#pop').innerHTML = '<p class="sub">Sin conexión.</p>'; });
  invoke('artistAlbums', name).then((a) => {
    d.q('#alb').innerHTML = a.length ? `<div class="scroller">${a.map((x) => `<div class="card" data-a="${x.id}"><div class="cv">${x.thumb ? `<img src="${esc(x.thumb)}">` : ''}</div><div class="t">${esc(x.title)}</div></div>`).join('')}</div>` : '<p class="sub">No encontré álbumes.</p>';
    d.qa('[data-a]').forEach((c) => { c.onclick = async () => { toast('Cargando álbum…'); try { const t = await invoke('playlistTracks', c.dataset.a); if (t.length) { P.playQueue(t, 0); d.close(); } else toast('Álbum vacío'); } catch { toast('No pude abrir el álbum'); } }; });
  }).catch(() => { d.q('#alb').innerHTML = '<p class="sub">Sin conexión.</p>'; });
  d.q('#pl').onclick = () => { if (tracks.length) { P.playQueue(tracks, 0); d.close(); } };
  d.q('#mx').onclick = () => { if (tracks.length) { P.playSong(tracks[0]); d.close(); } };
  d.q('#no').onclick = () => { if (tracks.length) { dislike(tracks[0]); toast(`No se recomendará a ${name}`); d.close(); } };
}

// ======================================================= IMPORTAR
export function importDialog() {
  const d = dialog(`<h3>Importar playlist</h3><p class="sub">Pega el enlace de YouTube, YouTube Music, Spotify, Deezer, SoundCloud… o una lista de canciones («Artista - Canción», una por línea).</p>
    <textarea id="t" placeholder="https://open.spotify.com/playlist/…"></textarea><div id="st" class="sub" style="margin-top:8px"></div><div class="prog" id="pg" style="display:none;margin-top:8px"><i style="width:0"></i></div>
    <div class="acts"><button class="btn" data-close>Cerrar</button><button class="btn pri" id="go">Importar</button></div>`);
  d.q('#t').focus();
  const off = window.api.on('import:progress', (p) => { d.q('#st').textContent = p.message + (p.total ? ` (${p.done}/${p.total})` : ''); d.q('#pg').style.display = p.total ? '' : 'none'; if (p.total) d.q('#pg i').style.width = (100 * p.done / p.total) + '%'; });
  d.q('#go').onclick = async () => {
    const txt = d.q('#t').value.trim(); if (!txt) return;
    d.q('#go').disabled = true;
    try {
      const r = await invoke('import', txt);
      createPlaylist(r.name, r.tracks);
      toast(`Importada «${r.name}»: ${r.tracks.length} canciones${r.notFound ? ` (${r.notFound} sin encontrar)` : ''}`, 5000);
      if (r.note) toast(r.note, 5000);
      lib.tab = 'playlists'; off(); d.close(); go('library');
    } catch (e) { d.q('#st').textContent = '⚠ ' + String(e.message).replace(/^Error: /, ''); d.q('#go').disabled = false; }
  };
}
