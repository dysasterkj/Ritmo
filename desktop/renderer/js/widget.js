const api = window.api;
const size = new URLSearchParams(location.search).get('size') || 'm';
const w = document.getElementById('w');
w.className = size;
let st = { track: null, playing: false, pos: 0, dur: 0, liked: false, cover: '' };
const cmd = (c) => api.invoke('widget:cmd', c);
const btn = (id, t, c = '') => `<button id="${id}" class="${c}" title="${t}">`;
function html() {
  const t = st.track;
  const cd = `<div class="cd ${st.playing ? 'spin' : ''}" id="cd" style="width:${size === 's' ? 64 : size === 'm' ? 78 : 170}px;height:${size === 's' ? 64 : size === 'm' ? 78 : 170}px;background-image:url('${st.cover || ''}')"></div>`;
  const meta = `<div class="meta"><b>${esc(t ? t.title : 'Ritmo')}</b><span>${esc(t ? t.artist : 'Nada sonando')}</span></div>`;
  const ctl = `<div class="row">${btn('pv', 'Anterior')}⏮</button>${btn('pp', 'Reproducir / pausa', 'big')}${st.playing ? '⏸' : '▶'}</button>${btn('nx', 'Siguiente')}⏭</button>${size !== 's' ? btn('lk', 'Favorita', st.liked ? 'on' : '') + (st.liked ? '♥' : '♡') + '</button>' : ''}</div>`;
  const bar = `<div class="bar" id="bar"><i id="fill"></i></div>`;
  const x = `<button class="x" id="cl" title="Cerrar widget">✕</button>`;
  if (size === 's') return `${cd}${meta}${btn('pp', 'Reproducir / pausa', 'big')}${st.playing ? '⏸' : '▶'}</button>${btn('nx', 'Siguiente')}⏭</button>${x}`;
  if (size === 'm') return `<div class="top">${cd}${meta}</div>${bar}${ctl}${x}`;
  return `${cd}${meta}${bar}${ctl}<div class="nav"><button id="nf">♥ Favoritas</button><button id="nr">🕘 Recientes</button><button id="ns">🔍 Buscar</button></div>${x}`;
}
const esc = (s) => String(s || '').replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
let sig = '';
function draw() {
  const s = [st.track && st.track.id, st.playing, st.liked, st.cover].join('|');
  if (s !== sig) { sig = s; w.innerHTML = html(); wire(); }
  const f = document.getElementById('fill');
  if (f) f.style.width = (st.dur ? Math.min(100, st.pos / st.dur * 100) : 0) + '%';
}
function wire() {
  const g = (id) => document.getElementById(id);
  const on = (id, fn) => { const e = g(id); if (e) e.onclick = fn; };
  on('pp', () => cmd('toggle')); on('nx', () => cmd('next')); on('pv', () => cmd('prev')); on('lk', () => cmd('like'));
  on('cl', () => cmd('close:' + size)); on('nf', () => cmd('nav:library')); on('nr', () => cmd('nav:recent')); on('ns', () => cmd('nav:search'));
  const bar = g('bar'); if (bar) bar.onclick = (e) => { const r = bar.getBoundingClientRect(); cmd('seek:' + ((e.clientX - r.left) / r.width)); };
  const cd = g('cd'); if (cd) cd.ondblclick = () => cmd('show');
}
api.on('widget:state', (d) => { st = Object.assign(st, d); draw(); });
draw();
api.invoke('widget:ready');
