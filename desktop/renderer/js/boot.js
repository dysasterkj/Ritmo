import { $, invoke, ENV, on, toast } from './util.js';
import { S, loadAll, initDownloadEvents, pref } from './store.js';
import * as eng from './engine.js';
import * as P from './player.js';
import { go, artistDialog } from './views.js';
import { drawSide, drawBar } from './ui.js';
import { startFrames, applyAmbient } from './lights.js';
import { applyAccent } from './settings.js';
import { initWidgets } from './widgets.js';
import { openFull, closeFull, F } from './full.js';

async function boot() {
  const info = await invoke('info');
  ENV.port = info.port; S.engine = info;
  await loadAll();
  initDownloadEvents();
  applyAccent();
  eng.init();
  document.addEventListener('open-artist', (e) => artistDialog(e.detail));
  drawSide(); drawBar();
  startFrames(); applyAmbient();
  go('home');
  initWidgets();
  P.restoreSession();
  const small = () => document.body.classList.toggle('small', innerWidth < 1000);
  small(); addEventListener('resize', small);
  if (!info.hasFfmpeg) console.warn('ffmpeg no está instalado: MP3 y video con sonido pueden fallar');
  addEventListener('keydown', (e) => {
    const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(document.activeElement && document.activeElement.tagName);
    if (typing) return;
    if (e.code === 'Space') { e.preventDefault(); P.toggle(); }
    else if (e.ctrlKey && e.key === 'ArrowRight') P.next();
    else if (e.ctrlKey && e.key === 'ArrowLeft') P.prev();
    else if (e.key === 'ArrowRight') P.seek(eng.position() + 5);
    else if (e.key === 'ArrowLeft') P.seek(Math.max(0, eng.position() - 5));
    else if (e.key === 'ArrowUp' || e.key === 'ArrowDown') { const v = Math.min(100, Math.max(0, pref('vol', 80) + (e.key === 'ArrowUp' ? 5 : -5))); import('./store.js').then((m) => m.setPref('vol', v)); eng.setVolume(v / 100); const s = $('#bv'); if (s) s.value = v; }
    else if (e.key === '/' || (e.ctrlKey && e.key.toLowerCase() === 'k')) { e.preventDefault(); go('search'); }
  });
}
boot().catch((e) => { document.body.insertAdjacentHTML('beforeend', `<pre style="position:fixed;z-index:999;top:60px;left:20px;color:#f88;white-space:pre-wrap">Error al iniciar: ${String(e.stack || e)}</pre>`); });
