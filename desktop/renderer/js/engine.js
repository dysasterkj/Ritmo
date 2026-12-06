// Motor de audio: dos platos (para el Mix DJ), ecualizador, graves, volumen extra y análisis para las ondas.
import { audioUrl, clamp, emit } from './util.js';
import { pref } from './store.js';

const BANDS = [60, 230, 910, 3600, 14000];
let ctx, bus, master, analyser, comp, loudG, bassF;
const eqF = [];
const decks = [];
export const E = { cur: 0, mixing: false, ready: false };
let fb;

export function deck(i = E.cur) { return decks[i]; }
export const other = () => decks[1 - E.cur];

function mkDeck() {
  const el = new Audio();
  el.crossOrigin = 'anonymous';
  el.preload = 'auto';
  const g = ctx.createGain();
  const src = ctx.createMediaElementSource(el);
  src.connect(g); g.connect(bus);
  const d = { el, g, id: null, ready: false };
  el.addEventListener('canplay', () => { d.ready = true; });
  el.addEventListener('timeupdate', () => { if (decks[E.cur] === d) emit('time', d.el.currentTime); });
  el.addEventListener('ended', () => { if (decks[E.cur] === d) emit('ended'); });
  el.addEventListener('play', () => { if (decks[E.cur] === d) emit('state'); });
  el.addEventListener('pause', () => { if (decks[E.cur] === d) emit('state'); });
  el.addEventListener('waiting', () => { if (decks[E.cur] === d) emit('state'); });
  el.addEventListener('playing', () => { if (decks[E.cur] === d) emit('state'); });
  el.addEventListener('error', () => { if (decks[E.cur] === d && d.id) emit('error', { id: d.id, deck: d }); });
  el.addEventListener('loadedmetadata', () => { if (decks[E.cur] === d) emit('meta'); });
  return d;
}

export function init() {
  if (E.ready) return;
  ctx = new (window.AudioContext || window.webkitAudioContext)({ latencyHint: 'playback' });
  bus = ctx.createGain();
  BANDS.forEach((f, i) => {
    const b = ctx.createBiquadFilter();
    b.type = i === 0 ? 'lowshelf' : i === BANDS.length - 1 ? 'highshelf' : 'peaking';
    b.frequency.value = f; b.Q.value = 1.0; b.gain.value = 0;
    eqF.push(b);
  });
  bassF = ctx.createBiquadFilter(); bassF.type = 'lowshelf'; bassF.frequency.value = 90; bassF.gain.value = 0;
  loudG = ctx.createGain();
  comp = ctx.createDynamicsCompressor();
  comp.threshold.value = -2; comp.knee.value = 0; comp.ratio.value = 20; comp.attack.value = 0.003; comp.release.value = 0.12;
  master = ctx.createGain();
  analyser = ctx.createAnalyser(); analyser.fftSize = 1024; analyser.smoothingTimeConstant = 0.6;
  let n = bus;
  for (const f of eqF) { n.connect(f); n = f; }
  n.connect(bassF); bassF.connect(loudG); loudG.connect(comp); comp.connect(master); master.connect(analyser); analyser.connect(ctx.destination);
  decks.push(mkDeck(), mkDeck());
  decks[1].g.gain.value = 0;
  setVolume(pref('vol', 80) / 100);
  applyFx();
  fb = new Uint8Array(analyser.frequencyBinCount);
  E.ready = true;
}
export const resume = () => { if (ctx && ctx.state !== 'running') ctx.resume(); };

/** Aplica ecualizador, graves y volumen extra según los ajustes (mismos valores que la app del teléfono). */
export function applyFx() {
  if (!E.ready) return;
  const on = pref('eq_on', 0) === 1;
  eqF.forEach((f, i) => { f.gain.value = on ? clamp(pref('eq_b' + i, 0) / 100, -15, 15) : 0; });
  bassF.gain.value = on ? clamp(pref('bass', 0) / 1000 * 14, 0, 14) : 0;
  loudG.gain.value = on ? Math.pow(10, clamp(pref('loud', 0), 0, 1500) / 100 / 20) : 1;
}
export function setVolume(v) { if (E.ready) master.gain.setTargetAtTime(clamp(v, 0, 1) ** 1.5, ctx.currentTime, 0.03); }
export function fadeMaster(to, sec) { if (!E.ready) return; master.gain.cancelScheduledValues(ctx.currentTime); master.gain.setValueAtTime(master.gain.value, ctx.currentTime); master.gain.linearRampToValueAtTime(to, ctx.currentTime + sec); }
export const restoreMaster = () => { if (E.ready) { master.gain.cancelScheduledValues(ctx.currentTime); setVolume(pref('vol', 80) / 100); } };

// ---------------- Reproducción
export function load(d, id, { startAt = 0, autoplay = true } = {}) {
  d.id = id; d.ready = false;
  d.el.src = audioUrl(id);
  d.el.playbackRate = 1;
  if (startAt > 0) { const f = () => { try { d.el.currentTime = startAt; } catch { /* aún no */ } d.el.removeEventListener('loadedmetadata', f); }; d.el.addEventListener('loadedmetadata', f); }
  d.el.load();
  if (autoplay) d.el.play().catch(() => {});
}
export function loadCur(id, o) { cancelMix(); decks[1 - E.cur].el.pause(); setGain(decks[E.cur], 1); setGain(decks[1 - E.cur], 0); load(decks[E.cur], id, o); }
function setGain(d, v) { d.g.gain.cancelScheduledValues(ctx.currentTime); d.g.gain.setValueAtTime(v, ctx.currentTime); }
export const play = () => { resume(); return decks[E.cur].el.play().catch(() => {}); };
export const pause = () => { decks[E.cur].el.pause(); if (E.mixing) other().el.pause(); };
export const isPlaying = () => { const e = decks[E.cur].el; return !e.paused && !e.ended; };
export const isBuffering = () => { const e = decks[E.cur].el; return !e.paused && e.readyState < 3; };
export const position = () => decks[E.cur].el.currentTime || 0;
export const duration = () => { const d = decks[E.cur].el.duration; return Number.isFinite(d) ? d : 0; };
export function seek(t) { decks[E.cur].el.currentTime = Math.max(0, t); }
export function stopAll() { cancelMix(); for (const d of decks) { d.el.pause(); d.el.removeAttribute('src'); d.el.load(); d.id = null; } }

/** Prepara el otro plato con la siguiente canción (en silencio) para que la mezcla empiece sin cortes. */
export function preload(id) {
  const o = other();
  if (E.mixing || o.id === id) return;
  setGain(o, 0);
  load(o, id, { autoplay: false });
}

// ---------------- Mix DJ
function curve(kind, n = 160) {
  const vin = new Float32Array(n); const vout = new Float32Array(n);
  for (let i = 0; i < n; i++) {
    const x = i / (n - 1);
    let gi; let go;
    if (kind === 1) { const t = clamp((x - 0.35) / 0.30, 0, 1); gi = Math.sin(t * Math.PI / 2); go = Math.cos(t * Math.PI / 2); }
    else if (kind === 2) { gi = x; go = 1 - x; }
    else if (kind === 3) { go = Math.pow(1 - x, 1.5); const t = clamp((x - 0.15) / 0.85, 0, 1); const s = Math.sin(t * Math.PI / 2); gi = s * s; }
    else { gi = Math.sin(x * Math.PI / 2); go = Math.cos(x * Math.PI / 2); }
    vin[i] = gi; vout[i] = go;
  }
  return { vin, vout };
}
let mixTimer = null;
/** Empieza la mezcla: el plato libre (ya con la siguiente canción) sube y el actual baja. Devuelve false si no estaba listo. */
export function startMix(id, sec, kind, rate = 1) {
  const o = other(); const c = decks[E.cur];
  if (E.mixing || o.id !== id || !o.ready) return false;
  const { vin, vout } = curve(kind);
  const t0 = ctx.currentTime + 0.02;
  o.g.gain.cancelScheduledValues(ctx.currentTime); c.g.gain.cancelScheduledValues(ctx.currentTime);
  o.g.gain.setValueAtTime(0, t0); c.g.gain.setValueAtTime(1, t0);
  o.g.gain.setValueCurveAtTime(vin, t0, sec); c.g.gain.setValueCurveAtTime(vout, t0, sec);
  o.el.currentTime = 0;
  o.el.playbackRate = rate;
  o.el.play().catch(() => {});
  E.mixing = true;
  const old = c;
  E.cur = 1 - E.cur;
  const startedAt = performance.now();
  clearInterval(mixTimer);
  mixTimer = setInterval(() => {
    const x = clamp((performance.now() - startedAt) / (sec * 1000), 0, 1);
    emit('mixprogress', x);
    if (rate !== 1) o.el.playbackRate = rate + (1 - rate) * x;
    if (x >= 1) { endMix(old); }
  }, 100);
  emit('mixstart');
  return true;
}
function endMix(old) {
  clearInterval(mixTimer);
  E.mixing = false;
  if (old) { old.g.gain.cancelScheduledValues(ctx.currentTime); old.g.gain.setValueAtTime(0, ctx.currentTime); old.el.pause(); old.id = null; old.ready = false; }
  const c = decks[E.cur]; c.g.gain.cancelScheduledValues(ctx.currentTime); c.g.gain.setValueAtTime(1, ctx.currentTime); c.el.playbackRate = 1;
  emit('mixend');
}
/** Cancela una mezcla en curso (por ejemplo, si el usuario salta de canción). */
export function cancelMix() {
  if (!E.mixing) return;
  const old = decks[1 - E.cur];
  endMix(old);
}

// ---------------- Niveles para las ondas (graves, medios, agudos)
const pk = [0.2, 0.2, 0.2];
export function levels() {
  if (!E.ready || !isPlaying()) return [0, 0, 0];
  analyser.getByteFrequencyData(fb);
  const hz = ctx.sampleRate / analyser.fftSize;
  const avg = (a, b) => { let s = 0; let n = 0; for (let i = Math.max(1, Math.floor(a / hz)); i <= Math.min(fb.length - 1, Math.floor(b / hz)); i++) { s += fb[i]; n++; } return n ? s / n / 255 : 0; };
  const raw = [avg(30, 200), avg(200, 2000), avg(2000, 8000)];
  return raw.map((v, i) => { pk[i] = Math.max(v, pk[i] * 0.995, 0.05); return clamp(v / pk[i], 0, 1) ** 1.4; });
}
