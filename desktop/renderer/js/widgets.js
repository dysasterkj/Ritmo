// Envía el estado del reproductor a los widgets y ejecuta sus órdenes.
import { on, invoke, thumbHq, proxied } from './util.js';
import * as P from './player.js';
import * as eng from './engine.js';
import { isLiked, toggleLiked } from './store.js';
import { go } from './views.js';

let last = 0, lastKey = '';
function push(force) {
  const n = performance.now();
  if (!force && n - last < 400) return;
  last = n;
  const t = P.now();
  const d = { track: t ? { id: t.id, title: t.title, artist: t.artist } : null, playing: !!t && eng.isPlaying(), pos: t ? eng.position() : 0, dur: t ? (eng.duration() || t.dur || 0) : 0, liked: t ? isLiked(t.id) : false, cover: t ? proxied(thumbHq(t.id)) : '' };
  const key = JSON.stringify([d.track, d.playing, d.liked]);
  if (!force && key === lastKey && n - last < 400) return;
  lastKey = key;
  invoke('widget:push', d).catch(() => {});
}
export function initWidgets() {
  on('now', () => push(true)); on('state', () => push(true)); on('time', () => push(false)); on('liked', () => push(true));
  setInterval(() => push(true), 1000);
  window.api.on('widget:do', (c) => {
    const t = P.now();
    if (c === 'toggle') P.toggle();
    else if (c === 'next') P.next();
    else if (c === 'prev') P.prev();
    else if (c === 'like') { if (t) { toggleLiked(t); push(true); } }
    else if (c.startsWith('seek:')) { const f = parseFloat(c.slice(5)); const d = eng.duration(); if (t && d) P.seek(f * d); }
    else if (c === 'nav:search') go('search');
    else if (c === 'nav:library' || c === 'nav:recent') go('library');
  });
}
