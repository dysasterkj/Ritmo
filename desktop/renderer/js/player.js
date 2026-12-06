// Controlador de reproducción: cola, radio automática, Mix DJ, temporizador, letras y sesión guardada.
import { invoke, emit, on, toast, norm, mainArtistOf, thumbHq, clamp, shuffle as shuf } from './util.js';
import * as eng from './engine.js';
import { S, pref, addRecent, clean, slim, save } from './store.js';

export const Q = { list: [], i: -1, radio: false, repeat: 0, shuffle: false, loading: false };
export const now = () => Q.list[Q.i] || null;
const retried = new Map();
let preloaded = null;
let mixInfo = { on: false, progress: 0, from: '', to: '' };
export const mixState = () => mixInfo;

const titleKey = (t) => norm(t.title.replace(/[(\[].*?[)\]]/g, ' ').replace(/official|video|lyrics?|letra|audio/gi, ' ')).replace(/\s+/g, ' ').trim();

// ---------------- Arranque de una canción
function begin(autoplay = true, startAt = 0) {
  const t = now(); if (!t) return;
  eng.init(); eng.resume();
  eng.loadCur(t.id, { autoplay, startAt });
  preloaded = null;
  if (autoplay) addRecent(t);
  afterChange();
}
function afterChange() {
  const t = now();
  emit('now', t); emit('queue'); emit('state');
  if (!t) return;
  document.title = `${t.title} · Ritmo`;
  invoke('window:title', `${t.title} — ${t.artist}`);
  setSession(t);
  const nx = Q.list[Q.i + 1];
  if (nx) invoke('prefetch', nx.id);
  extendRadio();
}
function setSession(t) {
  if (!('mediaSession' in navigator)) return;
  try {
    navigator.mediaSession.metadata = new MediaMetadata({ title: t.title, artist: t.artist, artwork: [{ src: thumbHq(t.id), sizes: '480x360', type: 'image/jpeg' }] });
  } catch { /* sin soporte */ }
}
if ('mediaSession' in navigator) {
  const set = (a, f) => { try { navigator.mediaSession.setActionHandler(a, f); } catch { /* sin soporte */ } };
  set('play', () => toggle(true)); set('pause', () => toggle(false));
  set('nexttrack', () => next()); set('previoustrack', () => prev());
  set('seekto', (d) => seek(d.seekTime));
}

// ---------------- API pública
export function playQueue(tracks, index = 0, { radio = false } = {}) {
  if (!tracks.length) return;
  Q.list = tracks.map(slim);
  Q.i = clamp(index, 0, Q.list.length - 1);
  Q.radio = radio;
  if (Q.shuffle && !radio) { const cur = Q.list[Q.i]; const rest = shuf(Q.list.filter((_, k) => k !== Q.i)); Q.list = [cur, ...rest]; Q.i = 0; }
  begin(true);
}
/** Una canción suelta: suena y la radio sigue con canciones parecidas. */
export function playSong(t) { playQueue([t], 0, { radio: true }); }
export function playShuffled(tracks) { const s = shuf(tracks); playQueue(s, 0); }
export function playNext(t) { if (Q.i < 0) return playSong(t); Q.list.splice(Q.i + 1, 0, slim(t)); emit('queue'); toast('Suena a continuación'); }
export function addToQueue(t) { if (Q.i < 0) return playSong(t); Q.list.push(slim(t)); emit('queue'); toast('Añadida a la cola'); }
export function jump(i) { if (i < 0 || i >= Q.list.length) return; Q.i = i; begin(true); }
export function removeAt(i) {
  if (i === Q.i) { if (Q.list.length === 1) { closePlayer(); return; } Q.list.splice(i, 1); if (Q.i >= Q.list.length) Q.i = Q.list.length - 1; begin(true); return; }
  Q.list.splice(i, 1); if (i < Q.i) Q.i--; emit('queue');
}
export function moveInQueue(from, to) {
  if (to < 0 || to >= Q.list.length || from === Q.i) return;
  const [t] = Q.list.splice(from, 1); Q.list.splice(to, 0, t);
  if (from < Q.i && to >= Q.i) Q.i--; else if (from > Q.i && to <= Q.i) Q.i++;
  emit('queue');
}
export function closePlayer() { eng.stopAll(); Q.list = []; Q.i = -1; Q.radio = false; invoke('store:write', 'last_session.json', ''); document.title = 'Ritmo'; invoke('window:title', 'Ritmo'); emit('now', null); emit('queue'); emit('state'); }
export function toggle(force) {
  if (!now()) return;
  eng.init(); eng.resume();
  const playing = eng.isPlaying();
  const want = force === undefined ? !playing : force;
  if (want && !playing) {
    const d = eng.deck();
    if (!d.id) { begin(true, resumeAt); resumeAt = 0; return; }
    eng.play();
    if (!Q.list[Q.i]._counted) { addRecent(now()); }
  } else if (!want && playing) eng.pause();
  emit('state');
}
let resumeAt = 0;
export function next(auto = false) {
  if (!Q.list.length) return;
  if (Sleep.mode === 'song' && auto) { Sleep.done(); return; }
  eng.cancelMix();
  if (Q.i + 1 < Q.list.length) { Q.i++; begin(true); }
  else if (Q.repeat === 1) { Q.i = 0; begin(true); }
  else if (Q.radio) {
    extendRadio(true).then(() => { if (Q.i + 1 < Q.list.length) { Q.i++; begin(true); } else { eng.pause(); emit('state'); } });
  } else if (auto) { eng.pause(); eng.seek(0); emit('state'); }
}
export function prev() {
  if (!Q.list.length) return;
  if (eng.position() > 3 || Q.i === 0) { eng.seek(0); return; }
  eng.cancelMix(); Q.i--; begin(true);
}
export const seek = (t) => { if (eng.E.mixing) eng.cancelMix(); eng.seek(t); emit('time', t); };
export function cycleRepeat() { Q.repeat = (Q.repeat + 1) % 3; emit('state'); }
export function toggleShuffle() {
  Q.shuffle = !Q.shuffle;
  if (Q.shuffle && Q.list.length > Q.i + 2) { const head = Q.list.slice(0, Q.i + 1); Q.list = [...head, ...shuf(Q.list.slice(Q.i + 1))]; emit('queue'); }
  emit('state');
}

// ---------------- Radio: mantiene ≥15 canciones por delante, máx. 2 por artista, sin títulos repetidos
export async function extendRadio(force = false) {
  if (!Q.radio || Q.loading || !Q.list.length) return;
  if (!force && Q.list.length - 1 - Q.i >= 15) return;
  Q.loading = true; emit('queue');
  try {
    const seed = Q.list[Q.list.length - 1];
    let res = [];
    try { res = await invoke('radio', seed.id, 30); } catch { /* sigue con la búsqueda */ }
    if (res.length < 5) { try { res = res.concat(await invoke('search', mainArtistOf(seed.artist), 25, 720)); } catch { /* sin red */ } }
    const have = new Set(Q.list.map((t) => t.id));
    const titles = new Set(Q.list.map(titleKey));
    const perArtist = new Map();
    Q.list.slice(Math.max(0, Q.i - 6)).forEach((t) => { const a = norm(mainArtistOf(t.artist)); perArtist.set(a, (perArtist.get(a) || 0) + 1); });
    const out = [];
    for (const t of clean(res)) {
      const a = norm(mainArtistOf(t.artist)); const k = titleKey(t);
      if (have.has(t.id) || titles.has(k) || (perArtist.get(a) || 0) >= 2) continue;
      have.add(t.id); titles.add(k); perArtist.set(a, (perArtist.get(a) || 0) + 1); out.push(slim(t));
      if (out.length >= 20) break;
    }
    if (out.length) { Q.list.push(...out); }
  } finally { Q.loading = false; emit('queue'); }
}

// ---------------- Eventos del motor
on('ended', () => {
  if (Q.repeat === 2) { eng.seek(0); eng.play(); return; }
  next(true);
});
const failures = new Map();
on('error', async ({ id }) => {
  if (!now() || now().id !== id) return;
  const n = retried.get(id) || 0;
  if (n < 2) {
    retried.set(id, n + 1);
    const pos = eng.position();
    await invoke('invalidate', id);
    eng.load(eng.deck(), id, { startAt: pos, autoplay: true });
    return;
  }
  toast('No se pudo reproducir «' + now().title + '». Paso a la siguiente…', 4000);
  failures.set(id, true);
  next();
});
on('time', (pos) => {
  const t = now(); if (!t) return;
  persist();
  if ('mediaSession' in navigator && eng.duration() > 0) { try { navigator.mediaSession.setPositionState({ duration: eng.duration(), position: Math.min(pos, eng.duration()), playbackRate: 1 }); } catch { /* sin soporte */ } }
  mixWatch(pos);
});

// ---------------- Mix DJ
const bpmOf = new Map();
async function ensureBpm(t) { if (bpmOf.has(t.id)) return; bpmOf.set(t.id, -1); try { bpmOf.set(t.id, await invoke('bpm', t)); } catch { bpmOf.set(t.id, 0); } }
export const mixEnabled = () => pref('mix_on', 0) === 1;
function mixWatch(pos) {
  if (!mixEnabled() || eng.E.mixing || Sleep.mode === 'song' || Q.repeat === 2) return;
  const dur = eng.duration(); if (dur < 30 || !eng.isPlaying()) return;
  const nx = Q.list[Q.i + 1] || (Q.repeat === 1 ? Q.list[0] : null); if (!nx) return;
  const fade = clamp(pref('mix_sec', 8), 3, 20);
  const remaining = dur - pos;
  if (remaining > fade + 14) { return; }
  if (preloaded !== nx.id) { preloaded = nx.id; eng.preload(nx.id); ensureBpm(now()); ensureBpm(nx); }
  if (remaining <= fade + 0.4 && remaining > 1.2) {
    let rate = 1;
    if (pref('mix_beat', 1) === 1) {
      const bo = bpmOf.get(now().id) || 0; const bi = bpmOf.get(nx.id) || 0;
      if (bo > 0 && bi > 0) { let r = bo / bi; while (r > 1.4) r /= 2; while (r < 0.7) r *= 2; if (r >= 0.9 && r <= 1.1) rate = r; }
    }
    const from = now(); const sec = Math.min(fade, remaining - 0.8);
    if (eng.startMix(nx.id, sec, pref('mix_curve', 3), rate)) {
      mixInfo = { on: true, progress: 0, from: from.title, to: nx.title };
      if (Q.i + 1 < Q.list.length) Q.i++; else Q.i = 0;
      preloaded = null;
      addRecent(now());
      afterChange();
    }
  }
}
on('mixprogress', (x) => { mixInfo.progress = x; });
on('mixend', () => { mixInfo = { on: false, progress: 0, from: '', to: '' }; emit('state'); });

// ---------------- Temporizador de apagado
export const Sleep = {
  mode: null, endAt: 0, timer: null,
  set(mode, minutes = 0) {
    this.cancel(); this.mode = mode;
    if (mode === 'min') { this.endAt = Date.now() + minutes * 60000; this.timer = setInterval(() => { if (Date.now() >= this.endAt) this.fire(); emit('sleep'); }, 1000); toast(`Se apagará en ${minutes} min`); }
    else if (mode === 'song') toast('Se detendrá al terminar esta canción');
    emit('sleep');
  },
  left() { return this.mode === 'min' ? Math.max(0, Math.round((this.endAt - Date.now()) / 1000)) : 0; },
  cancel() { clearInterval(this.timer); this.mode = null; this.endAt = 0; eng.restoreMaster(); emit('sleep'); },
  fire() { clearInterval(this.timer); this.mode = null; this.endAt = 0; eng.fadeMaster(0, 5); setTimeout(() => { eng.pause(); eng.restoreMaster(); emit('state'); emit('sleep'); }, 5200); },
  done() { this.mode = null; emit('sleep'); eng.pause(); emit('state'); toast('Temporizador: música detenida'); },
};

// ---------------- Sesión guardada (como YouTube Music: al abrir queda en la última canción, en pausa)
let lastSave = 0;
function persist() {
  const n = Date.now(); if (n - lastSave < 5000) return; lastSave = n;
  invoke('store:write', 'last_session.json', JSON.stringify({ list: Q.list.slice(0, 200), i: Q.i, pos: eng.position(), radio: Q.radio }));
}
export async function restoreSession() {
  try {
    const t = await invoke('store:read', 'last_session.json');
    if (!t) return;
    const o = JSON.parse(t);
    if (!o.list || !o.list.length) return;
    Q.list = o.list; Q.i = clamp(o.i, 0, o.list.length - 1); Q.radio = !!o.radio;
    resumeAt = o.pos || 0;
    const tr = now();
    eng.init();
    eng.deck().id = null;
    emit('now', tr); emit('queue'); emit('state'); setSession(tr);
    document.title = `${tr.title} · Ritmo`;
  } catch { /* sin sesión */ }
}
export const getResumeAt = () => resumeAt;

// ---------------- Letras
const lyrCache = new Map();
export function estimate(plain, durMs) {
  if (durMs < 20000) return [];
  const raw = plain.split('\n').map((s) => s.trim());
  const w = raw.map((s, i) => (!s ? 0 : Math.max(s.length, 10) + (raw[i + 1] === '' ? 14 : 0)));
  const total = w.reduce((a, b) => a + b, 0);
  if (total <= 0) return [];
  let acc = 0;
  return raw.map((s, i) => { const t = Math.floor(durMs * 0.07 + durMs * 0.86 * acc / total); acc += w[i]; return { t, s }; });
}
export async function getLyrics(t) {
  if (lyrCache.has(t.id)) return lyrCache.get(t.id);
  const p = invoke('lyrics', t).then((d) => d || null).catch(() => null);
  lyrCache.set(t.id, p);
  const d = await p;
  if (!d) lyrCache.delete(t.id);
  return d;
}
const trCache = new Map();
export async function translate(t, lines) {
  if (trCache.has(t.id)) return trCache.get(t.id);
  const r = await invoke('translate', lines.map((l) => l.s));
  trCache.set(t.id, r);
  return r;
}
