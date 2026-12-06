// Estado, biblioteca, gustos, ajustes y descargas
import { invoke, on, emit, norm, mainArtistOf, debounce, toast } from './util.js';

export const S = {
  prefs: {},
  lib: { liked: [], thumbs: [], downloads: [], recent: [], playlists: [] },
  taste: { ids: [], artists: [], words: '', meta: {} },
  moods: [],
  searchQueries: [],
  searchTracks: [],
  profiles: { list: [], current: 'p0' },
  offline: new Set(),
  videoOffline: new Set(),
  dl: new Map(), // clave -> %
  engine: { port: 0, version: '', hasFfmpeg: false },
};
export const DEFAULT_WORDS = 'niños, infantil, infantiles, kids, children, nursery, para bebés, canciones infantiles, cocomelon, baby shark';

const read = async (name, def) => { try { const t = await invoke('store:read', name); return t ? JSON.parse(t) : def; } catch { return def; } };
const saveNow = {
  library: () => invoke('store:write', 'library.json', JSON.stringify({ liked: S.lib.liked, thumbs: S.lib.thumbs, downloads: S.lib.downloads, recent: S.lib.recent, playlists: S.lib.playlists })),
  taste: () => invoke('store:write', 'taste.json', JSON.stringify({ ids: S.taste.ids, artists: S.taste.artists, words: S.taste.words, meta: S.taste.meta })),
  moods: () => invoke('store:write', 'moods.json', JSON.stringify(S.moods)),
  queries: () => invoke('store:write', 'search_queries.json', JSON.stringify(S.searchQueries)),
  tracks: () => invoke('store:write', 'search_tracks.json', JSON.stringify(S.searchTracks)),
};
const timers = {};
export function save(what) { clearTimeout(timers[what]); timers[what] = setTimeout(() => saveNow[what](), 250); }

export async function loadAll() {
  S.prefs = await invoke('prefs:read');
  S.profiles = await invoke('prof:state');
  const l = await read('library.json', {});
  S.lib = { liked: l.liked || [], thumbs: l.thumbs || [], downloads: l.downloads || [], recent: l.recent || [], playlists: l.playlists || [] };
  const t = await read('taste.json', {});
  S.taste = { ids: t.ids || [], artists: t.artists || [], words: typeof t.words === 'string' ? t.words : DEFAULT_WORDS, meta: t.meta || {} };
  S.moods = await read('moods.json', []);
  S.searchQueries = await read('search_queries.json', []);
  S.searchTracks = await read('search_tracks.json', []);
  S.offline = new Set(await invoke('offlineIds'));
  S.videoOffline = new Set(await invoke('offlineVideoIds'));
  // lo que ya no está en disco deja de contar como descargado
  S.lib.downloads = S.lib.downloads.filter((t) => S.offline.has(t.id));
}

// ---------------- Ajustes (compartidos por todos los perfiles)
export const pref = (k, d = 0) => (S.prefs[k] === undefined ? d : S.prefs[k]);
export function setPref(k, v) { S.prefs[k] = v; invoke('prefs:write', S.prefs); emit('pref', k); }

// ---------------- Biblioteca
const T = (t) => ({ id: t.id, title: t.title, artist: t.artist, dur: t.dur ?? t.durationSec ?? 0 });
export const slim = T;
export const isLiked = (id) => S.lib.liked.some((t) => t.id === id);
export const isThumb = (id) => S.lib.thumbs.some((t) => t.id === id);
export const isDisliked = (id) => S.taste.ids.includes(id);
export const isDownloaded = (id) => S.offline.has(id);

export function toggleLiked(t) {
  const on_ = isLiked(t.id);
  if (on_) S.lib.liked = S.lib.liked.filter((x) => x.id !== t.id);
  else {
    S.lib.liked.unshift(T(t));
    if (pref('auto_dl', 1) === 1 && !S.offline.has(t.id)) enqueueDownload([T(t)], { video: false, offline: true, local: false });
  }
  save('library'); emit('lib');
  return !on_;
}
export function toggleThumb(t) {
  if (isThumb(t.id)) S.lib.thumbs = S.lib.thumbs.filter((x) => x.id !== t.id);
  else {
    S.lib.thumbs.unshift(T(t));
    if (isDisliked(t.id)) undislike(t.id);
    if (pref('thumb_dl', 0) === 1 && !S.offline.has(t.id)) enqueueDownload([T(t)], { video: false, offline: true, local: false });
  }
  save('library'); emit('lib');
}
export function addRecent(t) {
  S.lib.recent = [T(t), ...S.lib.recent.filter((x) => x.id !== t.id)].slice(0, 150);
  save('library'); emit('lib');
}
export function addSearchTrack(t) {
  S.searchTracks = [T(t), ...S.searchTracks.filter((x) => x.id !== t.id)].slice(0, 10);
  save('tracks');
}
export function addQuery(q) {
  q = q.trim(); if (!q) return;
  S.searchQueries = [q, ...S.searchQueries.filter((x) => norm(x) !== norm(q))].slice(0, 10);
  save('queries');
}
export function removeQuery(q) { S.searchQueries = S.searchQueries.filter((x) => x !== q); save('queries'); }

export function createPlaylist(name, tracks = []) {
  const p = { id: 'pl' + Date.now().toString(36) + Math.floor(Math.random() * 1000), name: name.trim() || 'Mi playlist', tracks: tracks.map(T) };
  S.lib.playlists.push(p); save('library'); emit('lib');
  return p;
}
export function addToPlaylist(pid, tracks) {
  const p = S.lib.playlists.find((x) => x.id === pid); if (!p) return 0;
  let n = 0;
  for (const t of tracks) if (!p.tracks.some((x) => x.id === t.id)) { p.tracks.push(T(t)); n++; }
  save('library'); emit('lib'); return n;
}
export function removeFromPlaylist(pid, id) { const p = S.lib.playlists.find((x) => x.id === pid); if (p) { p.tracks = p.tracks.filter((t) => t.id !== id); save('library'); emit('lib'); } }
export function movePlaylistTrack(pid, from, to) { const p = S.lib.playlists.find((x) => x.id === pid); if (!p || to < 0 || to >= p.tracks.length) return; const [t] = p.tracks.splice(from, 1); p.tracks.splice(to, 0, t); save('library'); emit('lib'); }
export function renamePlaylist(pid, name) { const p = S.lib.playlists.find((x) => x.id === pid); if (p && name.trim()) { p.name = name.trim(); save('library'); emit('lib'); } }
export function deletePlaylist(pid) { S.lib.playlists = S.lib.playlists.filter((x) => x.id !== pid); save('library'); emit('lib'); }

// ---------------- Gustos
export function dislike(t) {
  const undo = { id: t.id, addedId: !S.taste.ids.includes(t.id), artist: null };
  if (undo.addedId) S.taste.ids.push(t.id);
  S.taste.meta[t.id] = [t.title, t.artist];
  const a = norm(mainArtistOf(t.artist));
  if (a.length >= 3 && !S.taste.artists.includes(a)) { S.taste.artists.push(a); undo.artist = a; }
  S.lib.liked = S.lib.liked.filter((x) => x.id !== t.id);
  S.lib.thumbs = S.lib.thumbs.filter((x) => x.id !== t.id);
  save('taste'); save('library'); emit('lib'); emit('taste');
  return undo;
}
export function undoDislike(u) {
  if (u.addedId) { S.taste.ids = S.taste.ids.filter((x) => x !== u.id); delete S.taste.meta[u.id]; }
  if (u.artist) S.taste.artists = S.taste.artists.filter((x) => x !== u.artist);
  save('taste'); emit('taste');
}
export function undislike(id) {
  S.taste.ids = S.taste.ids.filter((x) => x !== id);
  const a = S.taste.meta[id] && norm(mainArtistOf(S.taste.meta[id][1]));
  delete S.taste.meta[id];
  if (a && !Object.values(S.taste.meta).some((m) => norm(mainArtistOf(m[1])) === a)) S.taste.artists = S.taste.artists.filter((x) => x !== a);
  save('taste'); emit('taste');
}
export function setWords(w) { S.taste.words = w; save('taste'); emit('taste'); }
export const blockedWords = () => S.taste.words.split(',').map((w) => norm(w)).filter((w) => w.length >= 2);
export function isBlocked(t) {
  if (S.taste.ids.includes(t.id)) return true;
  if (S.taste.artists.includes(norm(mainArtistOf(t.artist)))) return true;
  const txt = norm(t.title + ' ' + t.artist);
  return blockedWords().some((w) => txt.includes(w));
}
export const clean = (list) => list.filter((t) => !isBlocked(t));

// ---------------- Estados de ánimo propios
export function addMood(name, query) { S.moods.push({ name: name.trim(), query: (query || name).trim() }); save('moods'); emit('moods'); }
export function removeMood(i) { S.moods.splice(i, 1); save('moods'); emit('moods'); }

// ---------------- Descargas
export const dlKey = (id, video, kind) => `${video ? 'v' : 'a'}:${kind}:${id}`;
export function enqueueDownload(tracks, o) {
  rememberMeta(tracks);
  const jobs = [];
  for (const t of tracks) {
    if (!o.video && o.offline && !o.local && S.offline.has(t.id)) continue;
    const key = dlKey(t.id, o.video, (o.offline ? 'o' : '') + (o.local ? 'l' : ''));
    if (S.dl.has(key)) continue;
    S.dl.set(key, 0);
    jobs.push({ key, id: t.id, title: t.title, artist: t.artist, video: !!o.video, offline: !!o.offline, local: !!o.local, format: o.format, quality: o.quality, height: o.height });
  }
  if (!jobs.length) { toast('Ya estaba descargada'); return; }
  invoke('dl:enqueue', jobs);
  toast(jobs.length === 1 ? 'Descargando…' : `Descargando ${jobs.length} canciones…`);
  emit('dl');
}
export function initDownloadEvents() {
  window.api.on('dl:progress', (d) => { S.dl.set(d.key, d.pct); emit('dl'); });
  window.api.on('dl:done', async (d) => {
    S.dl.delete(d.key);
    if (d.ok) {
      if (d.offline) {
        if (d.video) S.videoOffline.add(d.id);
        else {
          S.offline.add(d.id);
          const t = [...S.lib.liked, ...S.lib.thumbs, ...S.lib.recent, ...S.lib.playlists.flatMap((p) => p.tracks)].find((x) => x.id === d.id) || pendingMeta.get(d.id);
          if (t && !S.lib.downloads.some((x) => x.id === d.id)) { S.lib.downloads.unshift(slim(t)); save('library'); }
        }
      }
      toast(d.video ? 'Video descargado ✓' : 'Descarga lista ✓');
    } else toast('No se pudo descargar: ' + (d.error || '').slice(0, 120), 5000);
    emit('dl'); emit('lib');
  });
}
const pendingMeta = new Map();
export const rememberMeta = (tracks) => tracks.forEach((t) => pendingMeta.set(t.id, t));
export function removeDownload(id) {
  invoke('dl:delete', id);
  S.offline.delete(id); S.videoOffline.delete(id);
  S.lib.downloads = S.lib.downloads.filter((t) => t.id !== id);
  save('library'); emit('lib');
}
