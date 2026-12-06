// Reproductor grande: carátula (disco que gira) / letra karaoke / video
import { $, esc, h, on, thumbHq, fmt, toast, invoke, videoUrl, mainArtistOf, clamp } from './util.js';
import { S, pref, setPref, isLiked, isThumb, isDisliked, toggleLiked, toggleThumb, dislike, undoDislike, isDownloaded } from './store.js';
import * as P from './player.js';
import * as eng from './engine.js';
import { onFrame, makeWave, cycleAmbient, AMBIENT_NAMES } from './lights.js';
import { songMenu, playlistPicker, downloadDialog, ico } from './common.js';
import { eqDialog, sleepDialog, LYR, applyAccent } from './settings.js';

const root = () => $('#full');
export const F = { open: false, mode: 0 };
let offs = [];
let lyr = { id: null, lines: null, plain: null, synced: false, est: false, tr: null, showTr: false, idx: -1 };
let angle = 0; let spinV = 0;
let video = null;

export function openFull(mode = null) {
  if (!P.now()) return;
  if (mode !== null) F.mode = mode;
  F.open = true; root().classList.remove('hidden'); build();
}
export function closeFull() { F.open = false; root().classList.add('hidden'); cleanup(); root().innerHTML = ''; }
function cleanup() { offs.forEach((f) => f()); offs = []; killVideo(); }

on('now', () => { if (F.open) { if (!P.now()) closeFull(); else build(); } });
on('state', () => { if (F.open) syncButtons(); });
on('lib', () => { if (F.open) syncButtons(); });
on('mixstart', () => { if (F.open) syncButtons(); });

function build() {
  cleanup();
  const t = P.now(); if (!t) return;
  const r = root();
  r.innerHTML = `<div class="bgimg" style="background-image:url('${thumbHq(t.id)}')"></div>
    <div class="head"><button class="ib" id="fc" title="Minimizar (Esc)">${ico('down',28)}</button>
      <div class="modetog">${['Carátula', 'Letra', 'Video'].map((n, i) => `<button data-m="${i}" class="${F.mode === i ? 'on' : ''}">${n}</button>`).join('')}</div>
      <div class="row"><button class="ib" id="fq" title="Cola">${ico('queue')}</button><button class="ib" id="fm" title="Más opciones">⋯</button></div></div>
    <div class="stage" id="stage"></div>
    <div class="info"><h2>${esc(t.title)}</h2><div class="artist" id="fa">${esc(t.artist)}</div>
      <div class="row" style="justify-content:center;margin-top:4px"><button class="ib" id="fl" title="Favorita"></button><button class="ib" id="ft" title="Me gusta">👍</button><button class="ib" id="fd" title="No recomendar">👎</button></div></div>
    <div class="pl"><div class="wavewrap"><span id="fp">0:00</span><canvas class="wave" id="fw" style="height:34px"></canvas><span id="fe">0:00</span></div>
      <div class="ctl" style="justify-content:center"><button class="ib" id="fs" title="Aleatorio">${ico('shuffle')}</button><button class="ib" id="fpv" title="Anterior">${ico('prev',26)}</button><button class="ib big" id="fpp" style="width:56px;height:56px;background:#fff;color:#07090C;font-size:22px">${ico('play',30)}</button><button class="ib" id="fn" title="Siguiente">${ico('next',26)}</button><button class="ib" id="fr" title="Repetir">${ico('repeat')}</button></div>
      <div class="pills"><button class="pill" id="pmix">${ico('mix',16)} Mix DJ</button><button class="pill" id="peq">${ico('eq',16)} Ecualizador</button><button class="pill" id="pdl">⬇ Descargar</button><button class="pill" id="ppl">＋ Playlist</button><button class="pill" id="psl">${ico('timer',16)} Temporizador</button><button class="pill" id="plt">🪩 Luces</button></div></div>`;
  r.querySelector('#fc').onclick = closeFull;
  r.querySelectorAll('[data-m]').forEach((b) => { b.onclick = () => { F.mode = +b.dataset.m; build(); }; });
  $('#fq').onclick = () => document.dispatchEvent(new CustomEvent('toggle-queue'));
  $('#fm').onclick = (e) => { const b = e.currentTarget.getBoundingClientRect(); songMenu(t, b.left - 220, b.bottom); };
  $('#fa').onclick = () => { closeFull(); document.dispatchEvent(new CustomEvent('open-artist', { detail: mainArtistOf(t.artist) })); };
  $('#fl').onclick = () => { toggleLiked(t); };
  $('#ft').onclick = () => toggleThumb(t);
  $('#fd').onclick = () => { const u = dislike(t); toast('No se recomendará más'); P.next(); void u; };
  $('#fs').onclick = P.toggleShuffle; $('#fr').onclick = P.cycleRepeat; $('#fpv').onclick = () => P.prev(); $('#fn').onclick = () => P.next(); $('#fpp').onclick = () => P.toggle();
  $('#pmix').onclick = () => { setPref('mix_on', pref('mix_on', 0) === 1 ? 0 : 1); toast(pref('mix_on', 0) === 1 ? 'Mix DJ activado' : 'Mix DJ apagado'); syncButtons(); };
  $('#peq').onclick = eqDialog; $('#pdl').onclick = () => downloadDialog([t]); $('#ppl').onclick = () => playlistPicker([t]); $('#psl').onclick = sleepDialog;
  $('#plt').onclick = () => { toast('Luces: ' + AMBIENT_NAMES[(pref('ambient', 0) + 1) % 3]); cycleAmbient(); syncButtons(); };

  offs.push(makeWave($('#fw'), { frac: () => (eng.duration() ? eng.position() / eng.duration() : 0), playing: () => eng.isPlaying(), onChange: (x) => { $('#fp').textContent = fmt(x * eng.duration()); }, onDone: (x) => { if (eng.duration()) P.seek(x * eng.duration()); } }));
  offs.push(onFrame(() => { const p = $('#fp'); if (!p) return; p.textContent = fmt(eng.position()); $('#fe').textContent = fmt(eng.duration() || t.dur); }));
  syncButtons();
  drawStage();
}

function syncButtons() {
  const t = P.now(); if (!t || !F.open) return;
  const set = (id, fn) => { const e = $(id); if (e) fn(e); };
  set('#fl', (e) => { e.innerHTML = ico(isLiked(t.id) ? 'heart' : 'heart0', 24); e.classList.toggle('on', isLiked(t.id)); });
  set('#ft', (e) => e.classList.toggle('on', isThumb(t.id)));
  set('#fpp', (e) => { e.innerHTML = ico(eng.isPlaying() ? 'pause' : 'play', 30); });
  set('#fs', (e) => e.classList.toggle('on', P.Q.shuffle));
  set('#fr', (e) => { e.innerHTML = ico(P.Q.repeat === 2 ? 'repeat1' : 'repeat'); e.classList.toggle('on', P.Q.repeat > 0); });
  set('#pmix', (e) => e.classList.toggle('on', pref('mix_on', 0) === 1));
  set('#plt', (e) => e.classList.toggle('on', pref('ambient', 0) > 0));
  set('#psl', (e) => e.classList.toggle('on', !!P.Sleep.mode));
}

// ---------------- Escenario según el modo
function drawStage() {
  const st = $('#stage'); const t = P.now();
  if (F.mode === 0) {
    st.innerHTML = `<div class="discbig" id="disc"><div class="rot" id="rot"><img src="${thumbHq(t.id)}"></div></div>`;
    discDrag();
    offs.push(onFrame((dt) => {
      const target = eng.isPlaying() ? 40 : 0; spinV += (target - spinV) * Math.min(1, dt * 3); angle = (angle + spinV * dt) % 360;
      const r = $('#rot'); if (r) r.style.transform = `rotate(${angle}deg)`;
    }));
  } else if (F.mode === 1) lyricsStage(st, t);
  else videoStage(st, t);
}
function discDrag() {
  const d = $('#disc'); let last = null; let c;
  const ang = (e) => { const r = d.getBoundingClientRect(); return Math.atan2(e.clientY - (r.top + r.height / 2), e.clientX - (r.left + r.width / 2)) * 180 / Math.PI; };
  d.onpointerdown = (e) => { d.setPointerCapture(e.pointerId); last = ang(e); d.classList.add('drag'); c = eng.position(); };
  d.onpointermove = (e) => { if (last === null) return; const a = ang(e); let dl = a - last; if (dl > 180) dl -= 360; if (dl < -180) dl += 360; last = a; angle += dl; c += dl / 360 * 12; $('#rot').style.transform = `rotate(${angle}deg)`; };
  d.onpointerup = () => { if (last === null) return; last = null; d.classList.remove('drag'); if (eng.duration()) P.seek(clamp(c, 0, eng.duration() - 0.5)); };
}

// ---------------- Letra
async function lyricsStage(st, t) {
  st.innerHTML = `<div class="lyrtools"><button class="ib" id="ltr" title="Traducir al español">🌐</button><button class="ib" id="lcp" title="Copiar letra">⧉</button><button class="ib" id="lcl" title="Color de la letra"><span class="dotc" style="background:var(--accent)"></span></button></div><div class="lyr" id="lyr"><p class="notice"><span class="spinner"></span> Buscando la letra…</p></div>`;
  $('#lcl').onclick = () => { setPref('lyric_color', (pref('lyric_color', 0) + 1) % LYR.length); applyAccent(); toast('Color: ' + LYR[pref('lyric_color', 0)][0]); };
  $('#ltr').onclick = async () => { lyr.showTr = !lyr.showTr; $('#ltr').classList.toggle('on', lyr.showTr); if (lyr.showTr && !lyr.tr && lyr.lines) { toast('Traduciendo…'); lyr.tr = await P.translate(t, lyr.lines); } paintLyrics(); };
  $('#lcp').onclick = () => { const txt = lyr.lines ? lyr.lines.map((l) => l.s).join('\n') : ''; if (txt) { navigator.clipboard.writeText(txt); toast('Letra copiada'); } };
  const d = await P.getLyrics(t);
  if (!P.now() || P.now().id !== t.id || !$('#lyr')) return;
  lyr = { id: t.id, lines: null, plain: null, synced: false, est: false, tr: null, showTr: false, idx: -1 };
  if (!d) { $('#lyr').innerHTML = '<p class="notice">No encontré la letra de esta canción 😕</p>'; return; }
  if (d.synced && d.synced.length) { lyr.lines = d.synced; lyr.synced = true; }
  else if (d.plain) { const dur = (eng.duration() || t.dur || 0) * 1000; const e = P.estimate(d.plain, dur); if (e.length) { lyr.lines = e; lyr.est = true; } else lyr.plain = d.plain; }
  paintLyrics();
  if (!lyr.lines) return;
  offs.push(onFrame(() => karaoke()));
}
function paintLyrics() {
  const box = $('#lyr'); if (!box) return;
  if (!lyr.lines) { box.innerHTML = lyr.plain ? `<div class="plain">${esc(lyr.plain)}</div>` : ''; return; }
  box.innerHTML = lyr.lines.map((l, i) => l.s ? `<div class="ll" data-i="${i}"><span class="k">${esc(l.s)}</span>${lyr.showTr && lyr.tr && lyr.tr[i] ? `<span class="tr2">${esc(lyr.tr[i])}</span>` : ''}</div>` : '<div class="ll blank"></div>').join('') + (lyr.est ? '<p class="notice" style="margin-top:30px">Esta letra no trae tiempos: los resaltados son aproximados.</p>' : '');
  box.querySelectorAll('.ll[data-i]').forEach((el) => { el.onclick = () => P.seek(lyr.lines[+el.dataset.i].t / 1000); });
  lyr.idx = -1; lyr.els = [...box.querySelectorAll('.ll')];
}
function karaoke() {
  if (!lyr.lines || !lyr.els || !$('#lyr')) return;
  const pos = eng.position() * 1000 + 600; const L = lyr.lines;
  let i = -1; for (let k = 0; k < L.length; k++) { if (L[k].t <= pos) i = k; else break; }
  while (i > 0 && !L[i].s) i--;
  if (i !== lyr.idx) {
    lyr.els.forEach((el, k) => { el.classList.toggle('past', k < i && !!L[k].s); el.classList.toggle('cur', k === i); const kk = el.querySelector('.k'); if (kk && k !== i) kk.style.setProperty('--p', k < i ? '100%' : '0%'); });
    lyr.idx = i;
    const el = lyr.els[i]; const box = $('#lyr'); if (el && box) box.scrollTo({ top: el.offsetTop - box.clientHeight / 2 + el.clientHeight / 2, behavior: 'smooth' });
  }
  if (i >= 0) {
    let nx = i + 1; while (nx < L.length && !L[nx].s) nx++;
    const end = nx < L.length ? L[nx].t : L[i].t + 4000; const p = clamp((pos - L[i].t) / Math.max(400, Math.min(end - L[i].t, 7000)), 0, 1);
    const kk = lyr.els[i].querySelector('.k'); if (kk) kk.style.setProperty('--p', (p * 100) + '%');
  }
}

// ---------------- Video (imagen silenciosa sincronizada con el audio)
function killVideo() { if (video) { try { video.pause(); video.removeAttribute('src'); video.load(); } catch { /* ya no está */ } video = null; } }
function videoStage(st, t) {
  const hgt = pref('video_h', 720);
  st.innerHTML = `<div class="vidwrap" id="vw"><video id="vid" muted playsinline></video><div class="vmsg" id="vm"><span class="spinner"></span></div></div>
    <div style="position:absolute;right:0;top:0;display:flex;gap:6px"><button class="ib" id="vfs" title="Pantalla completa">⛶</button><button class="ib" id="vdl" title="Descargar video">⬇</button></div>`;
  video = $('#vid'); video.src = videoUrl(t.id, hgt); video.load();
  video.addEventListener('canplay', () => { const m = $('#vm'); if (m) m.style.display = 'none'; });
  video.addEventListener('error', () => { const m = $('#vm'); if (m) m.innerHTML = '<span>No pude cargar el video de esta canción</span>'; });
  video.addEventListener('loadedmetadata', () => { video.currentTime = eng.position(); if (eng.isPlaying()) video.play().catch(() => {}); });
  offs.push(onFrame(() => {
    if (!video || video.readyState < 2) return;
    const a = eng.position(); const dr = video.currentTime - a;
    if (Math.abs(dr) > 0.35) video.currentTime = a;
    else if (Math.abs(dr) > 0.08) video.playbackRate = dr > 0 ? 0.97 : 1.03; else video.playbackRate = 1;
    if (eng.isPlaying() && video.paused) video.play().catch(() => {}); else if (!eng.isPlaying() && !video.paused) video.pause();
  }));
  $('#vfs').onclick = () => { const w = $('#vw'); if (document.fullscreenElement) document.exitFullscreen(); else w.requestFullscreen(); };
  $('#vdl').onclick = () => downloadDialog([t], true);
}
document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && F.open && !document.querySelector('.scrim') && !document.fullscreenElement) closeFull(); });
