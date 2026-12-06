// Estructura: barra lateral, reproductor inferior y cola
import { $, esc, h, on, thumb, thumbHq, fmt, invoke, toast, clamp, mainArtistOf } from './util.js';
import { S, pref, setPref, isLiked, toggleLiked, rememberMeta } from './store.js';
import * as P from './player.js';
import * as eng from './engine.js';
import { go, R, importDialog } from './views.js';
import { avatarHtml, avatarB64, menu, rowHtml, songMenu, ico } from './common.js';
import { openFull, F } from './full.js';
import { makeWave, party } from './lights.js';
import { eqDialog, sleepDialog } from './settings.js';
import { pool } from './rand.js';

// ---------------- Barra lateral
const NAV = [['home', '🏠', 'Inicio'], ['search', '🔍', 'Buscar'], ['library', '🎵', 'Biblioteca'], ['settings', '⚙', 'Ajustes']];
export async function drawSide() {
  const side = $('#side'); const cur = S.profiles.list.find((p) => p.id === S.profiles.current) || S.profiles.list[0];
  const b64 = cur && cur.spec === 'photo' ? await avatarB64(cur.id) : null;
  side.innerHTML = `<img class="logo" id="logo" src="../assets/ritmo_logo.gif" title="¡Toca para la fiesta!">
    ${NAV.map(([k, i, n]) => `<button class="nav ${R.page === k || (k === 'library' && R.page === 'playlist') ? 'on' : ''}" data-n="${k}"><span class="ico">${i}</span>${n}</button>`).join('')}
    <div class="lbl">Tus playlists</div>
    <div style="overflow-y:auto;flex:1;min-height:0">${S.lib.playlists.map((p) => `<button class="nav" data-pl="${p.id}"><span class="ico">≡</span><span style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(p.name)}</span></button>`).join('') || '<div class="sub" style="padding:6px 14px;font-size:12.5px">Aún no tienes playlists</div>'}</div>
    <button class="nav" id="imp"><span class="ico">⬇</span>Importar playlist</button>
    <button class="nav" id="prof">${avatarHtml(cur, 30, b64)}<span style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(cur ? cur.name : '')}</span></button>`;
  side.querySelectorAll('[data-n]').forEach((b) => { b.onclick = () => go(b.dataset.n); });
  side.querySelectorAll('[data-pl]').forEach((b) => { b.onclick = () => go('playlist', b.dataset.pl); });
  $('#imp').onclick = importDialog;
  $('#logo').onclick = async () => { party(); const pool_ = pool(); if (pool_.length) P.playQueue(pool_.sort(() => Math.random() - 0.5), 0); };
  $('#prof').onclick = (e) => { const r = e.currentTarget.getBoundingClientRect(); menu(r.left, r.top - 20 - S.profiles.list.length * 40, [...S.profiles.list.map((p) => ({ icon: p.id === S.profiles.current ? '✓' : '', label: p.name, fn: () => { if (p.id !== S.profiles.current) invoke('prof:switch', p.id); } })), '-', { icon: '⚙', label: 'Administrar perfiles', fn: () => go('settings') }]); };
}
on('route', drawSide); on('lib', () => drawSide()); on('profiles', drawSide);

// ---------------- Reproductor inferior
export function drawBar() {
  const bar = $('#bar'); bar.className = 'gbar';
  bar.innerHTML = `<div class="now" id="bn"></div>
    <div class="mid"><div class="ctl"><button class="ib" id="bs" title="Aleatorio">${ico('shuffle')}</button><button class="ib" id="bp" title="Anterior">${ico('prev')}</button><button class="ib big" id="bpp" title="Reproducir / pausa (espacio)">${ico('play',26)}</button><button class="ib" id="bnx" title="Siguiente">${ico('next')}</button><button class="ib" id="br" title="Repetir">${ico('repeat')}</button></div>
      <div class="wavewrap"><span id="bt">0:00</span><canvas class="wave" id="bw"></canvas><span id="be">0:00</span></div></div>
    <div class="right"><span class="mixbadge hidden" id="bmx">MIX</span><button class="ib" id="bly" title="Letra">${ico('mic',20)}</button><button class="ib" id="bmix" title="Mix DJ">${ico('mix',20)}</button><button class="ib" id="beq" title="Ecualizador">${ico('eq',20)}</button><button class="ib" id="bsl" title="Temporizador">${ico('timer',20)}</button><button class="ib" id="bq" title="Cola">${ico('queue',20)}</button>
      <span style="opacity:.7;display:inline-grid">${ico('vol',18)}</span><input type="range" class="vol" id="bv" min="0" max="100" value="${pref('vol', 80)}"><button class="ib" id="bx" title="Abrir reproductor">${ico('up',24)}</button></div>`;
  $('#bpp').onclick = () => P.toggle(); $('#bnx').onclick = () => P.next(); $('#bp').onclick = () => P.prev();
  $('#bs').onclick = P.toggleShuffle; $('#br').onclick = P.cycleRepeat;
  $('#bly').onclick = () => openFull(1); $('#bx').onclick = () => openFull(); $('#bq').onclick = toggleQueue; $('#beq').onclick = eqDialog; $('#bsl').onclick = sleepDialog;
  $('#bmix').onclick = () => { setPref('mix_on', pref('mix_on', 0) === 1 ? 0 : 1); toast(pref('mix_on', 0) === 1 ? 'Mix DJ activado' : 'Mix DJ apagado'); syncBar(); };
  $('#bv').oninput = (e) => { setPref('vol', +e.target.value); eng.setVolume(+e.target.value / 100); };
  $('#bn').onclick = () => { if (P.now()) openFull(); };
  makeWave($('#bw'), { frac: () => (eng.duration() ? eng.position() / eng.duration() : 0), playing: () => eng.isPlaying(), onChange: (x) => { $('#bt').textContent = fmt(x * eng.duration()); }, onDone: (x) => { if (eng.duration()) P.seek(x * eng.duration()); } , amp: 0.8});
  syncBar(); drawNow();
  setInterval(() => { const t = $('#bt'); if (!t || !P.now()) return; t.textContent = fmt(eng.position()); $('#be').textContent = fmt(eng.duration() || (P.now() ? P.now().dur : 0)); }, 250);
}
function drawNow() {
  const t = P.now(); const el = $('#bn'); if (!el) return;
  if (!t) { el.innerHTML = '<div class="disc" style="display:grid;place-items:center;font-size:26px">🎵</div><div class="meta"><b>Ritmo</b><span>Busca algo y dale play</span></div>'; return; }
  el.innerHTML = `<div class="disc spin ${eng.isPlaying() ? '' : 'paused'}" id="bd"><img src="${thumbHq(t.id)}"></div><div class="meta"><b>${esc(t.title)}</b><span>${esc(t.artist)}</span></div><button class="ib" id="bl" title="Favorita">${ico(isLiked(t.id) ? 'heart' : 'heart0', 20)}</button>`;
  $('#bl').onclick = (e) => { e.stopPropagation(); toggleLiked(t); };
  $('#bl').classList.toggle('on', isLiked(t.id));
}
function syncBar() {
  const q = (s) => $(s); const pl = eng.isPlaying();
  if (q('#bpp')) q('#bpp').innerHTML = ico(pl ? 'pause' : 'play', 26);
  const d = $('#bd'); if (d) d.classList.toggle('paused', !pl);
  q('#bs')?.classList.toggle('on', P.Q.shuffle); const r = q('#br'); if (r) { r.innerHTML = ico(P.Q.repeat === 2 ? 'repeat1' : 'repeat'); r.classList.toggle('on', P.Q.repeat > 0); }
  q('#bmix')?.classList.toggle('on', pref('mix_on', 0) === 1);
  q('#bsl')?.classList.toggle('on', !!P.Sleep.mode);
  q('#bmx')?.classList.toggle('hidden', !eng.E.mixing);
}
on('now', () => { drawNow(); syncBar(); renderQueue(); }); on('state', syncBar); on('sleep', syncBar); on('mixstart', syncBar); on('mixend', syncBar);
on('lib', () => { const t = P.now(); const b = $('#bl'); if (t && b) { b.innerHTML = ico(isLiked(t.id) ? 'heart' : 'heart0', 20); b.classList.toggle('on', isLiked(t.id)); } });

// ---------------- Cola ("A continuación")
function toggleQueue() { const q = $('#queue'); q.classList.toggle('hidden'); if (!q.classList.contains('hidden')) renderQueue(); }
document.addEventListener('toggle-queue', toggleQueue);
export function renderQueue() {
  const q = $('#queue'); if (q.classList.contains('hidden')) return;
  const L = P.Q.list; const i = P.Q.i;
  q.className = 'glass'; q.id = 'queue';
  q.innerHTML = `<div class="qh"><h3>A continuación</h3>${P.Q.loading ? '<span class="spinner" style="margin-right:8px"></span>' : ''}<button class="ib sm" id="qc" title="Cerrar">✕</button></div>
    <div class="ql" id="ql">${L.length ? L.map((t, k) => `<div class="tr ${k === i ? 'on' : ''}" data-i="${k}" data-id="${t.id}" ${k < i ? 'style="opacity:.5"' : ''}>
      <div class="th"><img src="${thumb(t.id)}" style="width:100%;height:100%;object-fit:cover;transform:scale(1.34)"></div>
      <div class="tx"><div class="tt">${esc(t.title)}</div><div class="ta">${esc(t.artist)}</div></div>
      <button class="ib sm" data-up="${k}" title="Subir">↑</button><button class="ib sm" data-dn="${k}" title="Bajar">↓</button><button class="ib sm" data-rm="${k}" title="Quitar">✕</button></div>`).join('') : '<p class="sub" style="padding:14px">La cola está vacía.</p>'}</div>`;
  $('#qc').onclick = () => $('#queue').classList.add('hidden');
  const ql = $('#ql'); const cur = ql.querySelector('.on'); if (cur) ql.scrollTop = cur.offsetTop - 80;
  ql.querySelectorAll('.tr').forEach((r) => { r.onclick = (e) => { if (e.target.closest('button')) return; P.jump(+r.dataset.i); }; r.oncontextmenu = (e) => { e.preventDefault(); songMenu(L[+r.dataset.i], e.clientX, e.clientY); }; });
  ql.querySelectorAll('[data-up]').forEach((b) => { b.onclick = () => P.moveInQueue(+b.dataset.up, +b.dataset.up - 1); });
  ql.querySelectorAll('[data-dn]').forEach((b) => { b.onclick = () => P.moveInQueue(+b.dataset.dn, +b.dataset.dn + 1); });
  ql.querySelectorAll('[data-rm]').forEach((b) => { b.onclick = () => P.removeAt(+b.dataset.rm); });
}
on('queue', renderQueue);
