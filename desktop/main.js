'use strict';
// Ritmo para PC — proceso principal: yt-dlp, servidor local de audio, archivos, letras, descargas, importar, actualizar.
const { app, BrowserWindow, ipcMain, dialog, shell, Menu, Tray, nativeImage, screen } = require('electron');
const path = require('path');
const fs = require('fs');
const http = require('http');
const { spawn } = require('child_process');
const { Readable } = require('stream');

app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');
if (!app.requestSingleInstanceLock()) { app.quit(); process.exit(0); }

const REPO = 'dysasterkj/Ritmo';
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36';
const WATCH = 'https://www.youtube.com/watch?v=';
const ud = () => app.getPath('userData');
const mk = (d) => { fs.mkdirSync(d, { recursive: true }); return d; };
const rd = (f, def = null) => { try { return fs.readFileSync(f, 'utf8'); } catch { return def; } };

let win = null;
let port = 0;
const send = (ch, data) => { try { if (win && !win.isDestroyed()) win.webContents.send(ch, data); } catch { /* cerrada */ } };

// ------------------------------------------------------------------ Perfiles y archivos

const profFile = () => path.join(ud(), 'profiles.json');
function loadProfiles() {
  try { const d = JSON.parse(rd(profFile())); if (d && d.list && d.list.length) return d; } catch { /* nuevo */ }
  return { list: [{ id: 'p0', name: 'Principal', spec: 'letter' }], current: 'p0' };
}
let profiles = loadProfiles();
const saveProfiles = () => fs.writeFileSync(profFile(), JSON.stringify(profiles));
const profDir = (id = profiles.current) => mk(path.join(ud(), 'profiles', id));
const avatarFile = (id) => path.join(mk(path.join(ud(), 'avatars')), id + '.jpg');
const musicDir = () => mk(path.join(ud(), 'music'));
const videoDir = () => mk(path.join(ud(), 'videos'));
const prefsFile = () => path.join(ud(), 'prefs.json');
const BACKUP_FILES = ['library.json', 'taste.json', 'search_tracks.json', 'search_queries.json', 'moods.json'];

function findOffline(id) {
  try {
    const f = fs.readdirSync(musicDir()).find((n) => n.startsWith(id + '.') && !n.endsWith('.part') && !n.endsWith('.ytdl'));
    return f ? path.join(musicDir(), f) : null;
  } catch { return null; }
}
function findOfflineVideo(id) {
  try {
    const f = fs.readdirSync(videoDir()).find((n) => n.startsWith(id + '.') && !n.endsWith('.part') && !n.endsWith('.ytdl'));
    return f ? path.join(videoDir(), f) : null;
  } catch { return null; }
}

// ------------------------------------------------------------------ yt-dlp

const binDir = () => mk(path.join(ud(), 'bin'));
const exe = process.platform === 'win32' ? '.exe' : '';
const ytdlpPath = () => path.join(binDir(), 'yt-dlp' + exe);
const ffmpegPath = () => path.join(binDir(), 'ffmpeg' + exe);

function prepareBinaries() {
  const srcDirs = [path.join(process.resourcesPath || '', 'bin'), path.join(__dirname, 'bin')];
  for (const name of ['yt-dlp' + exe, 'ffmpeg' + exe]) {
    const dst = path.join(binDir(), name);
    if (fs.existsSync(dst)) {
      // Si el instalador trae un yt-dlp más nuevo que el copiado, se reemplaza
      const src = srcDirs.map((d) => path.join(d, name)).find((p) => fs.existsSync(p));
      if (src && name.startsWith('yt-dlp') && fs.statSync(src).mtimeMs > fs.statSync(dst).mtimeMs + 1000) {
        try { fs.copyFileSync(src, dst); } catch { /* en uso */ }
      }
      continue;
    }
    const src = srcDirs.map((d) => path.join(d, name)).find((p) => fs.existsSync(p));
    if (src) { try { fs.copyFileSync(src, dst); } catch { /* sin permiso */ } }
  }
}

function ytdlpCmd() {
  if (fs.existsSync(ytdlpPath())) return ytdlpPath();
  return 'yt-dlp'; // en desarrollo: el del sistema
}

let running = 0;
const waiters = [];
const MAX_PROCS = 5;
async function slot() {
  if (running < MAX_PROCS) { running++; return; }
  await new Promise((r) => waiters.push(r));
  running++;
}
function release() { running--; const n = waiters.shift(); if (n) n(); }

/** Ejecuta yt-dlp y devuelve su salida. onLine recibe cada línea (para el progreso). */
async function ytdlp(args, { onLine, timeoutMs = 90000, noSlot = false } = {}) {
  if (!noSlot) await slot();
  try {
    return await new Promise((resolve, reject) => {
      const full = ['--no-warnings', '--no-cache-dir', ...args];
      if (fs.existsSync(ffmpegPath())) full.push('--ffmpeg-location', ffmpegPath());
      const p = spawn(ytdlpCmd(), full, { windowsHide: true, env: { ...process.env, PYTHONIOENCODING: 'utf-8' } });
      let out = '';
      let err = '';
      let buf = '';
      const timer = timeoutMs ? setTimeout(() => { try { p.kill(); } catch { /* ya salió */ } reject(new Error('Tiempo agotado')); }, timeoutMs) : null;
      p.stdout.on('data', (d) => {
        const s = d.toString('utf8');
        out += s;
        if (onLine) { buf += s; let i; while ((i = buf.indexOf('\n')) >= 0) { onLine(buf.slice(0, i).trim()); buf = buf.slice(i + 1); } }
      });
      p.stderr.on('data', (d) => { err += d.toString('utf8'); });
      p.on('error', (e) => { if (timer) clearTimeout(timer); reject(new Error('No se pudo iniciar yt-dlp: ' + e.message)); });
      p.on('close', (code) => {
        if (timer) clearTimeout(timer);
        if (code === 0 || out.trim()) resolve({ out, err });
        else reject(new Error(err.split('\n').filter((l) => l.trim()).slice(-2).join(' ') || 'yt-dlp falló'));
      });
      activeProcs.add(p);
      p.on('close', () => activeProcs.delete(p));
    });
  } finally { if (!noSlot) release(); }
}
const activeProcs = new Set();

function jsonOf(out) {
  const i = out.indexOf('{');
  if (i < 0) return null;
  try { return JSON.parse(out.slice(i)); } catch { return null; }
}

const str = (v) => (typeof v === 'string' && v.trim() && v !== 'null' ? v.trim() : null);

function entryToTrack(e, maxSec = 1500) {
  if (!e || typeof e.id !== 'string' || e.id.length !== 11) return null;
  const dur = Math.round(e.duration || 0);
  if (e.live_status === 'is_live' || e.live_status === 'is_upcoming') return null;
  if (dur > maxSec) return null;
  const artist = (str(e.channel) || str(e.uploader) || 'YouTube').replace(/ - Topic$/, '');
  return { id: e.id, title: e.title || 'Sin título', artist, dur };
}
function parseTracks(out, maxSec) {
  const root = jsonOf(out);
  const seen = new Set();
  const res = [];
  for (const e of (root && root.entries) || []) {
    const t = entryToTrack(e, maxSec);
    if (t && !seen.has(t.id)) { seen.add(t.id); res.push(t); }
  }
  return res;
}
const FLAT = ['--flat-playlist', '-J', '--ignore-errors', '--socket-timeout', '20'];

async function search(q, n = 25, maxSec = 1500) {
  const { out } = await ytdlp([`ytsearch${n}:${q}`, ...FLAT]);
  return parseTracks(out, maxSec);
}
async function radio(id, n = 25) {
  const { out } = await ytdlp([`${WATCH}${id}&list=RD${id}`, ...FLAT, '--playlist-end', String(n)]);
  return parseTracks(out, 1500).filter((t) => t.id !== id);
}
async function flatList(url, max = 300) {
  const { out } = await ytdlp([url, ...FLAT, '--playlist-end', String(max)], { timeoutMs: 120000 });
  const root = jsonOf(out);
  if (!root) return { title: '', entries: [] };
  const entries = Array.isArray(root.entries) ? root.entries.filter(Boolean) : root.id ? [root] : [];
  return { title: str(root.title) || '', entries };
}
async function playlistTracks(listId, max = 100) {
  const { entries } = await flatList('https://www.youtube.com/playlist?list=' + listId, max);
  const seen = new Set();
  return entries.map((e) => entryToTrack(e)).filter((t) => t && !seen.has(t.id) && seen.add(t.id));
}
async function artistAlbums(name, max = 12) {
  const q = encodeURIComponent(name + ' álbum');
  const { entries } = await flatList(`https://www.youtube.com/results?search_query=${q}&sp=EgIQAw%253D%253D`, max);
  const out = [];
  const seen = new Set();
  for (const e of entries) {
    const m = /list=([A-Za-z0-9_-]+)/.exec(e.url || '');
    const id = (m && m[1]) || (typeof e.id === 'string' && e.id.length > 12 && /^(PL|OLAK|RD)/.test(e.id) ? e.id : null);
    if (!id || seen.has(id)) continue;
    seen.add(id);
    const th = Array.isArray(e.thumbnails) && e.thumbnails.length ? e.thumbnails[e.thumbnails.length - 1].url : null;
    out.push({ id, title: e.title || 'Playlist', thumb: th && th.startsWith('http') ? th : null });
  }
  return out;
}
async function songInfo(id) {
  const { out } = await ytdlp([WATCH + id, '-J', '--skip-download', '--no-playlist', '--socket-timeout', '20']);
  const o = jsonOf(out);
  if (!o) return null;
  const credits = [];
  let label = null; let copy = null; let released = null;
  for (const raw of String(o.description || '').split('\n')) {
    const l = raw.trim();
    if (l.startsWith('Provided to YouTube by')) label = l.replace('Provided to YouTube by', '').trim();
    else if (l.startsWith('℗')) copy = l;
    else if (l.startsWith('Released on:')) released = l.replace('Released on:', '').trim();
    else if (/^[\p{L} ,&/-]{3,40}: .+/u.test(l)) credits.push([l.split(': ')[0].trim(), l.slice(l.indexOf(': ') + 2).trim()]);
  }
  const ud8 = str(o.upload_date);
  return {
    title: str(o.track) || o.title, artists: Array.isArray(o.artists) ? o.artists.join(', ') : str(o.artist), album: str(o.album),
    year: str(String(o.release_year || '')) || (released ? released.slice(0, 4) : null), genre: str(o.genre),
    channel: str(o.channel) || str(o.uploader), uploadDate: ud8 && ud8.length === 8 ? `${ud8.slice(6)}/${ud8.slice(4, 6)}/${ud8.slice(0, 4)}` : ud8,
    views: o.view_count || 0, label, copyright: copy, released, credits,
  };
}

// --- Direcciones de reproducción (se guardan 3 h)
const urlCache = new Map(); // key -> {url, headers, size, exp}
const inflight = new Map();
async function resolveMedia(key, args) {
  const c = urlCache.get(key);
  if (c && c.exp > Date.now()) return c;
  if (inflight.has(key)) return inflight.get(key);
  const p = (async () => {
    const { out } = await ytdlp([...args, '-j', '--no-playlist', '--socket-timeout', '15']);
    const o = jsonOf(out);
    if (!o || !o.url) throw new Error('No se encontró el audio');
    const h = { ...(o.http_headers || {}) };
    delete h.Accept; delete h['Accept-Encoding'];
    const v = { url: o.url, headers: h, size: o.filesize || o.filesize_approx || 0, ext: o.ext, exp: Date.now() + 3 * 3600 * 1000 };
    urlCache.set(key, v);
    return v;
  })();
  inflight.set(key, p);
  try { return await p; } finally { inflight.delete(key); }
}
const audioInfo = (id) => resolveMedia('a:' + id, [WATCH + id, '-f', 'bestaudio/best', '--extractor-args', 'youtube:skip=dash,hls,translated_subs']);
const videoInfo = (id, h) => resolveMedia(`v:${id}:${h}`, [WATCH + id, '-f', `bv*[height<=${h}][vcodec^=avc1]/bv*[height<=${h}]/bv*`]);

// ------------------------------------------------------------------ Servidor local (audio, video, imágenes)

const imgCache = new Map();
async function pipeRemote(info, req, res) {
  const CH = 3 * 1024 * 1024;
  const range = /bytes=(\d+)-(\d*)/.exec(req.headers.range || '');
  const start = range ? parseInt(range[1], 10) : 0;
  let end = range && range[2] ? parseInt(range[2], 10) : undefined;
  const ctl = new AbortController();
  res.on('close', () => ctl.abort());
  const get = async (a, b) => fetch(info.url, { headers: { ...info.headers, Range: `bytes=${a}-${b}` }, signal: ctl.signal });
  let r = await get(start, start + CH - 1);
  if (r.status === 403 || r.status === 410) { urlCache.clear(); res.writeHead(502); res.end(); return; }
  const cr = /\/(\d+)$/.exec(r.headers.get('content-range') || '');
  const total = cr ? parseInt(cr[1], 10) : parseInt(r.headers.get('content-length') || '0', 10);
  if (end === undefined || end >= total) end = total - 1;
  const type = r.headers.get('content-type') || 'application/octet-stream';
  const heads = { 'Content-Type': type, 'Accept-Ranges': 'bytes', 'Access-Control-Allow-Origin': '*', 'Cache-Control': 'no-store' };
  if (range) {
    res.writeHead(206, { ...heads, 'Content-Range': `bytes ${start}-${end}/${total}`, 'Content-Length': String(end - start + 1) });
  } else res.writeHead(200, { ...heads, 'Content-Length': String(total) });
  let pos = start;
  while (pos <= end) {
    const want = Math.min(end, pos + CH - 1);
    if (!r) r = await get(pos, want);
    if (!(r.status === 206 || r.status === 200)) break;
    const reader = Readable.fromWeb(r.body);
    let got = 0;
    for await (const chunk of reader) {
      if (res.destroyed) return;
      const need = want - pos + 1 - got;
      const piece = chunk.length > need ? chunk.subarray(0, need) : chunk;
      got += piece.length;
      if (!res.write(piece)) await new Promise((ok) => res.once('drain', ok));
      if (got >= want - pos + 1) break;
    }
    pos += got;
    r = null;
    if (got === 0) break;
  }
  res.end();
}

function serveFile(file, req, res) {
  const st = fs.statSync(file);
  const ext = path.extname(file).slice(1).toLowerCase();
  const types = { webm: 'audio/webm', m4a: 'audio/mp4', mp4: 'video/mp4', opus: 'audio/ogg', mp3: 'audio/mpeg', ogg: 'audio/ogg', mkv: 'video/x-matroska' };
  const heads = { 'Content-Type': types[ext] || 'application/octet-stream', 'Accept-Ranges': 'bytes', 'Access-Control-Allow-Origin': '*' };
  const m = /bytes=(\d+)-(\d*)/.exec(req.headers.range || '');
  if (m) {
    const s = parseInt(m[1], 10); const e = m[2] ? Math.min(parseInt(m[2], 10), st.size - 1) : st.size - 1;
    res.writeHead(206, { ...heads, 'Content-Range': `bytes ${s}-${e}/${st.size}`, 'Content-Length': String(e - s + 1) });
    fs.createReadStream(file, { start: s, end: e }).pipe(res);
  } else {
    res.writeHead(200, { ...heads, 'Content-Length': String(st.size) });
    fs.createReadStream(file).pipe(res);
  }
}

function startServer() {
  return new Promise((resolve) => {
    const srv = http.createServer(async (req, res) => {
      try {
        const u = new URL(req.url, 'http://127.0.0.1');
        const p = u.pathname.split('/').filter(Boolean);
        if (req.method === 'OPTIONS') { res.writeHead(204, { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Headers': '*' }); return res.end(); }
        if (p[0] === 'a' && p[1]) {
          const off = findOffline(p[1]);
          if (off) return serveFile(off, req, res);
          return await pipeRemote(await audioInfo(p[1]), req, res);
        }
        if (p[0] === 'v' && p[1]) {
          const off = findOfflineVideo(p[1]);
          if (off) return serveFile(off, req, res);
          return await pipeRemote(await videoInfo(p[1], parseInt(p[2] || '720', 10)), req, res);
        }
        if (p[0] === 'img') {
          const target = u.searchParams.get('u') || '';
          if (!/^https:\/\/([\w-]+\.)?(ytimg\.com|ggpht\.com|googleusercontent\.com|dzcdn\.net|scdn\.co)\//.test(target)) { res.writeHead(400); return res.end(); }
          let hit = imgCache.get(target);
          if (!hit) {
            const r = await fetch(target, { headers: { 'User-Agent': UA } });
            if (!r.ok) { res.writeHead(404); return res.end(); }
            hit = { type: r.headers.get('content-type') || 'image/jpeg', buf: Buffer.from(await r.arrayBuffer()) };
            if (imgCache.size > 300) imgCache.delete(imgCache.keys().next().value);
            imgCache.set(target, hit);
          }
          res.writeHead(200, { 'Content-Type': hit.type, 'Access-Control-Allow-Origin': '*', 'Cache-Control': 'max-age=86400' });
          return res.end(hit.buf);
        }
        res.writeHead(404); res.end();
      } catch (e) {
        try { if (!res.headersSent) res.writeHead(502); res.end(); } catch { /* cerrado */ }
      }
    });
    srv.listen(0, '127.0.0.1', () => { port = srv.address().port; resolve(); });
  });
}

// ------------------------------------------------------------------ Red (letras, traducción, BPM, importar)

async function httpGet(url, { json = false, ua = UA, timeout = 15000 } = {}) {
  const ctl = new AbortController();
  const t = setTimeout(() => ctl.abort(), timeout);
  try {
    const r = await fetch(url, { headers: { 'User-Agent': ua, 'Accept-Language': 'es,en;q=0.8' }, signal: ctl.signal, redirect: 'follow' });
    if (!r.ok) return null;
    return json ? await r.json() : await r.text();
  } catch { return null; } finally { clearTimeout(t); }
}

const noise = /\s*[(\[][^)\]]*(official|video|audio|lyric|letra|visuali[sz]er|oficial|hd|4k|remaster|clip|live|en vivo)[^)\]]*[)\]]/gi;
const featuring = /\s*[(\[]?\s*(ft\.?|feat\.?|featuring)\s.*$/i;
const mainArtistOf = (a) => {
  let x = String(a || '').replace(/\s+and\s+\d+\s+more.*$/i, '');
  x = x.split(/\s*,\s*|\s+(?:feat\.?|ft\.?|featuring|con|with)\s+/i)[0];
  return x.trim() || String(a || '').trim();
};
function guessArtistTitle(t) {
  let title = t.title.replace(noise, '').replace(/\s*\|.*$/, '').trim();
  let artist = mainArtistOf(t.artist).replace(/\s*-\s*Topic$/i, '').trim();
  const d = title.indexOf(' - ');
  if (d > 0) { artist = title.slice(0, d).trim(); title = title.slice(d + 3).trim(); }
  title = title.replace(featuring, '').trim().replace(/^["“”]+|["“”]+$/g, '');
  return [artist, title];
}
const enc = encodeURIComponent;

function parseLrc(text) {
  const out = [];
  for (const raw of text.split('\n')) {
    const m = /^((?:\[\d+:\d+(?:[.:]\d+)?\])+)(.*)$/.exec(raw.trim());
    if (!m) continue;
    const words = m[2].trim();
    for (const t of m[1].matchAll(/\[(\d+):(\d+)(?:[.:](\d+))?\]/g)) {
      const f = t[3] || '';
      const ms = f.length === 0 ? 0 : f.length === 1 ? +f * 100 : f.length === 2 ? +f * 10 : +f.slice(0, 3);
      out.push({ t: +t[1] * 60000 + +t[2] * 1000 + ms, s: words });
    }
  }
  return out.sort((a, b) => a.t - b.t);
}
function pickLyric(arr, durSec) {
  let best = null; let bestScore = 1e9;
  for (const o of arr || []) {
    const hs = !!str(o.syncedLyrics); const hp = !!str(o.plainLyrics);
    if (!hs && !hp) continue;
    let diff = 0;
    if (durSec > 0 && o.duration > 0) { diff = Math.abs(o.duration - durSec); if (diff > 12) continue; }
    const score = diff * 2 + (hs ? 0 : 8);
    if (score < bestScore) { bestScore = score; best = o; }
  }
  return best;
}
async function lookupLyrics(t) {
  const [artist, title] = guessArtistTitle(t);
  let plain = null;
  const consider = (o) => { if (!o) return false; if (str(o.syncedLyrics)) return true; if (!plain && str(o.plainLyrics)) plain = o; return false; };
  const dur = t.dur > 0 ? `&duration=${t.dur}` : '';
  let o = await httpGet(`https://lrclib.net/api/get?track_name=${enc(title)}&artist_name=${enc(artist)}${dur}`, { json: true, ua: 'Ritmo/1.0 (app personal)' });
  if (consider(o)) return o;
  for (const q of [`track_name=${enc(title)}&artist_name=${enc(artist)}`, `q=${enc(artist + ' ' + title)}`, `q=${enc(title)}`]) {
    const arr = await httpGet('https://lrclib.net/api/search?' + q, { json: true, ua: 'Ritmo/1.0 (app personal)' });
    o = pickLyric(arr, t.dur);
    if (consider(o)) return o;
  }
  if (plain) return plain;
  const ovh = await httpGet(`https://api.lyrics.ovh/v1/${enc(artist)}/${enc(title)}`, { json: true });
  if (ovh && str(ovh.lyrics)) return { plainLyrics: ovh.lyrics.trim() };
  return null;
}
async function getLyrics(t) {
  const dir = mk(path.join(ud(), 'lyrics'));
  const cf = path.join(dir, t.id + '.json');
  const c = rd(cf);
  if (c) { try { return JSON.parse(c); } catch { /* se vuelve a buscar */ } }
  const f = await lookupLyrics(t);
  if (!f) return null;
  const d = { synced: str(f.syncedLyrics) ? parseLrc(f.syncedLyrics) : [], plain: str(f.plainLyrics) };
  if (!d.synced.length && !d.plain) return null;
  try { fs.writeFileSync(cf, JSON.stringify(d)); } catch { /* sin disco */ }
  return d;
}
async function translateLines(lines, to = 'es') {
  const out = new Array(lines.length).fill('');
  let i = 0;
  const worker = async () => {
    while (i < lines.length) {
      const k = i++;
      const s = lines[k];
      if (!s || !s.trim()) continue;
      const r = await httpGet(`https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=${to}&dt=t&q=${enc(s)}`, { json: true, timeout: 10000 });
      try { out[k] = r[0].map((x) => x[0]).join(''); } catch { out[k] = ''; }
    }
  };
  await Promise.all([worker(), worker(), worker(), worker(), worker()]);
  return out;
}

const bpmCache = new Map();
async function getBpm(t) {
  if (bpmCache.has(t.id)) return bpmCache.get(t.id);
  let v = 0;
  try {
    const a = mainArtistOf(t.artist);
    let name = t.title.replace(/[(\[].*?[)\]]/g, ' ').replace(/official|video|lyrics?|letra|audio|hd|4k|remix|mix|ft\.?.*|feat\.?.*/gi, ' ').replace(/\s+/g, ' ').trim();
    if (name.includes(' - ')) name = name.split(' - ').slice(1).join(' - ').trim();
    const s = await httpGet(`https://api.deezer.com/search?q=${enc(a + ' ' + name)}&limit=1`, { json: true, timeout: 6000 });
    const id = s && s.data && s.data[0] && s.data[0].id;
    if (id) { const d = await httpGet('https://api.deezer.com/track/' + id, { json: true, timeout: 6000 }); v = Math.max(0, Math.round((d && d.bpm) || 0)); }
  } catch { v = 0; }
  bpmCache.set(t.id, v);
  return v;
}

// ------------------------------------------------------------------ Importar listas

const hostOf = (u) => { try { return new URL(u).hostname.toLowerCase(); } catch { return ''; } };
function findKey(node, key) {
  if (node && typeof node === 'object') {
    if (!Array.isArray(node) && key in node) return node[key];
    for (const k of Object.keys(node)) { const r = findKey(node[k], key); if (r != null) return r; }
  }
  return null;
}
async function matchAll(name, queries, note, progress) {
  const total = queries.length; let done = 0; let idx = 0;
  const found = new Array(total).fill(null);
  progress(0, total, 'Buscando canciones en YouTube…');
  const worker = async () => {
    while (idx < total) {
      const k = idx++; const q = queries[k];
      try {
        const res = await search(q.text, 4);
        if (res.length) {
          if (q.dur > 0) {
            const close = res.filter((t) => t.dur > 0 && Math.abs(t.dur - q.dur) <= 15).sort((a, b) => Math.abs(a.dur - q.dur) - Math.abs(b.dur - q.dur));
            found[k] = close[0] || res[0];
          } else found[k] = res[0];
        }
      } catch { /* sin resultado */ }
      progress(++done, total, 'Buscando canciones en YouTube…');
    }
  };
  await Promise.all([worker(), worker(), worker()]);
  const seen = new Set();
  const tracks = found.filter((t) => t && !seen.has(t.id) && seen.add(t.id));
  if (!tracks.length) throw new Error('No pude encontrar esas canciones en YouTube (revisa tu conexión)');
  return { name, tracks, notFound: found.filter((t) => !t).length, note };
}
async function importAny(input, progress) {
  const text = String(input || '').trim();
  const um = /https?:\/\/\S+/.exec(text);
  if (!um) {
    const qs = text.split('\n').map((l) => l.trim().replace(/^\d+\s*[.)\-:]\s*/, '').trim()).filter((l) => l.length > 1).map((t) => ({ text: t, dur: 0 }));
    if (!qs.length) throw new Error('No encontré ningún enlace ni canciones en el texto');
    return matchAll('Lista importada', qs, null, progress);
  }
  let url = um[0].replace(/[)\].,"]+$/, '');
  progress(0, 0, 'Leyendo la lista…');
  let host = hostOf(url);
  if (/(spotify\.link|page\.link|app\.link)$/.test(host)) {
    try { const r = await fetch(url, { redirect: 'follow', headers: { 'User-Agent': UA } }); url = r.url; host = hostOf(url); } catch { /* sigue */ }
  }
  if (host.endsWith('spotify.com')) {
    const m = /\/(playlist|album|track)\/([A-Za-z0-9]+)/.exec(url);
    if (!m) throw new Error('Ese enlace de Spotify no es de una playlist, álbum o canción');
    const html = await httpGet(`https://open.spotify.com/embed/${m[1]}/${m[2]}`);
    if (!html) throw new Error('No pude abrir la lista de Spotify. ¿Es pública y tienes internet?');
    const jm = /<script id="__NEXT_DATA__"[^>]*>(.*?)<\/script>/s.exec(html);
    if (!jm) throw new Error('Spotify cambió su página y no pude leer la lista. Pega las canciones como texto.');
    const root = JSON.parse(jm[1]);
    const entity = findKey(root, 'entity');
    const name = (entity && (str(entity.name) || str(entity.title))) || 'Playlist de Spotify';
    const list = (entity && entity.trackList) || findKey(root, 'trackList');
    const qs = [];
    if (Array.isArray(list)) {
      for (const t of list) { const title = str(t.title); if (!title) continue; const a = str(t.subtitle); qs.push({ text: a ? `${a} - ${title}` : title, dur: Math.round((t.duration || 0) / 1000) }); }
    } else if (entity) {
      const title = str(entity.title) || str(entity.name);
      if (title) { const a = Array.isArray(entity.artists) ? entity.artists.map((x) => x.name).join(', ') : str(entity.subtitle); qs.push({ text: a ? `${a} - ${title}` : title, dur: Math.round((entity.duration || 0) / 1000) }); }
    }
    if (!qs.length) throw new Error('No encontré canciones en esa lista de Spotify (¿es privada?)');
    return matchAll(name, qs, qs.length >= 100 && m[1] !== 'track' ? 'Spotify entrega máximo 100 canciones por enlace.' : null, progress);
  }
  if (host.endsWith('deezer.com') || host.endsWith('deezer.page.link')) {
    if (host.endsWith('page.link')) { try { const r = await fetch(url, { redirect: 'follow' }); url = r.url; } catch { /* sigue */ } }
    const m = /\/(playlist|album)\/(\d+)/.exec(url);
    if (!m) throw new Error('Ese enlace de Deezer no es de una playlist o álbum');
    const info = await httpGet(`https://api.deezer.com/${m[1]}/${m[2]}`, { json: true });
    const body = await httpGet(`https://api.deezer.com/${m[1]}/${m[2]}/tracks?limit=300`, { json: true });
    const qs = ((body && body.data) || []).map((t) => ({ text: t.artist && t.artist.name ? `${t.artist.name} - ${t.title}` : t.title, dur: t.duration || 0 })).filter((q) => q.text);
    if (!qs.length) throw new Error('La lista de Deezer está vacía o es privada');
    return matchAll((info && str(info.title)) || 'Playlist de Deezer', qs, null, progress);
  }
  if (host.endsWith('youtube.com') || host === 'youtu.be') {
    const lm = /[?&]list=([\w-]+)/.exec(url);
    const target = !lm ? url : lm[1].startsWith('RD') ? url : 'https://www.youtube.com/playlist?list=' + lm[1];
    const { title, entries } = await flatList(target);
    const seen = new Set();
    const tracks = entries.map((e) => entryToTrack(e)).filter((t) => t && !seen.has(t.id) && seen.add(t.id));
    if (!tracks.length) throw new Error('No encontré canciones en ese enlace de YouTube');
    progress(tracks.length, tracks.length, 'Listo');
    return { name: title || 'Playlist de YouTube', tracks, notFound: 0, note: null };
  }
  const { title, entries } = await flatList(url);
  if (!entries.length) throw new Error('No pude leer ese enlace. Prueba pegando la lista de canciones como texto.');
  const direct = []; const qs = [];
  for (const e of entries) {
    const yt = /youtube/i.test(e.ie_key || '') || /youtube/i.test(e.extractor_key || '');
    const t = yt ? entryToTrack(e) : null;
    if (t) { direct.push(t); continue; }
    const ti = str(e.title); if (!ti) continue;
    const who = str(e.artist) || str(e.uploader) || str(e.channel);
    qs.push({ text: who && !ti.includes(' - ') ? `${who} - ${ti}` : ti, dur: Math.round(e.duration || 0) });
  }
  const name = title || 'Playlist importada';
  if (!qs.length) return { name, tracks: direct, notFound: 0, note: null };
  const r = await matchAll(name, qs, null, progress);
  const seen = new Set();
  return { ...r, tracks: [...direct, ...r.tracks].filter((t) => !seen.has(t.id) && seen.add(t.id)) };
}

// ------------------------------------------------------------------ Descargas

const dlJobs = new Map();
const safeName = (s) => String(s).replace(/[\\/:*?"<>|]+/g, ' ').replace(/\s+/g, ' ').trim().slice(0, 120);
function publicDir(kind) {
  return mk(path.join(app.getPath(kind === 'video' ? 'videos' : 'music'), 'Ritmo'));
}
/** job: {key, id, title, artist, video, offline, local, format, quality, height} */
async function runDownload(job) {
  const progress = (pct) => send('dl:progress', { key: job.key, id: job.id, pct });
  const onLine = (l) => { const m = /^(\d+(?:\.\d+)?)%/.exec(l); if (m) progress(Math.min(99, parseFloat(m[1]))); };
  const tmpl = ['--newline', '--progress-template', '%(progress._percent_str)s', '--no-playlist'];
  const url = WATCH + job.id;
  const label = safeName(job.artist ? `${job.artist} - ${job.title}` : job.title);
  try {
    if (!job.video) {
      if (job.offline && !findOffline(job.id)) {
        await ytdlp([url, '-f', 'bestaudio/best', '-o', path.join(musicDir(), job.id + '.%(ext)s'), ...tmpl], { onLine, timeoutMs: 0 });
      }
      if (job.local) {
        const fmt = job.format || 'mp3';
        const args = [url, '-x', '--audio-format', fmt, '--audio-quality', job.quality === 'best' ? '0' : job.quality === 'low' ? '7' : '3',
          '--embed-metadata', '-o', path.join(publicDir('audio'), label + '.%(ext)s'), ...tmpl];
        await ytdlp(args, { onLine, timeoutMs: 0 });
      }
    } else {
      const h = job.height || 720;
      const fmtSel = `bv*[height<=${h}][vcodec^=avc1]+ba[acodec^=mp4a]/bv*[height<=${h}]+ba/b[height<=${h}]/b`;
      if (job.offline && !findOfflineVideo(job.id)) {
        await ytdlp([url, '-f', fmtSel, '--merge-output-format', 'mp4', '-o', path.join(videoDir(), job.id + '.%(ext)s'), ...tmpl], { onLine, timeoutMs: 0 });
      }
      if (job.local) {
        await ytdlp([url, '-f', fmtSel, '--merge-output-format', 'mp4', '--embed-metadata', '-o', path.join(publicDir('video'), label + '.%(ext)s'), ...tmpl], { onLine, timeoutMs: 0 });
      }
    }
    send('dl:done', { key: job.key, id: job.id, video: !!job.video, ok: true, offline: !!job.offline });
  } catch (e) {
    send('dl:done', { key: job.key, id: job.id, video: !!job.video, ok: false, error: String(e.message || e) });
  }
}
let dlRunning = false;
const dlQueue = [];
async function pumpDownloads() {
  if (dlRunning) return;
  dlRunning = true;
  while (dlQueue.length) { const j = dlQueue.shift(); dlJobs.delete(j.key); await runDownload(j); }
  dlRunning = false;
}

// ------------------------------------------------------------------ Actualizaciones

const cmpVer = (a, b) => { const x = a.split('.').map(Number); const y = b.split('.').map(Number); for (let i = 0; i < 3; i++) { if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) - (y[i] || 0); } return 0; };
async function checkUpdate() {
  const list = await httpGet(`https://api.github.com/repos/${REPO}/releases?per_page=30`, { json: true, ua: 'Ritmo-Desktop' });
  if (!Array.isArray(list)) return { error: 'Sin conexión' };
  let best = null;
  for (const r of list) {
    const m = /^desktop-v(\d+\.\d+\.\d+)$/.exec(r.tag_name || '');
    if (!m) continue;
    if (!best || cmpVer(m[1], best.version) > 0) best = { version: m[1], notes: r.body || '', asset: (r.assets || []).find((a) => /Setup\.exe$/i.test(a.name)) };
  }
  if (!best || !best.asset) return { current: app.getVersion(), latest: app.getVersion(), available: false };
  return { current: app.getVersion(), latest: best.version, available: cmpVer(best.version, app.getVersion()) > 0, notes: best.notes, url: best.asset.browser_download_url };
}
async function installUpdate(url) {
  const dest = path.join(app.getPath('temp'), 'Ritmo-Setup.exe');
  const r = await fetch(url, { headers: { 'User-Agent': 'Ritmo-Desktop' }, redirect: 'follow' });
  if (!r.ok) throw new Error('No se pudo descargar');
  const total = parseInt(r.headers.get('content-length') || '0', 10);
  let got = 0;
  const ws = fs.createWriteStream(dest);
  for await (const chunk of Readable.fromWeb(r.body)) { ws.write(chunk); got += chunk.length; if (total) send('update:progress', got / total); }
  await new Promise((ok) => ws.end(ok));
  spawn(dest, [], { detached: true, stdio: 'ignore' }).unref();
  app.quit();
}
let lastEngineUpdate = 0;
async function updateEngine(force) {
  const f = path.join(ud(), 'engine_update.txt');
  const last = parseInt(rd(f, '0'), 10) || 0;
  if (!force && Date.now() - last < 24 * 3600 * 1000) return { skipped: true };
  if (!fs.existsSync(ytdlpPath())) return { error: 'No hay yt-dlp instalado' };
  const { out } = await ytdlp(['-U'], { timeoutMs: 120000, noSlot: true });
  fs.writeFileSync(f, String(Date.now()));
  lastEngineUpdate = Date.now();
  return { message: out.trim().split('\n').slice(-1)[0] };
}

// ------------------------------------------------------------------ IPC

const H = {
  info: () => ({ port, version: app.getVersion(), platform: process.platform, hasFfmpeg: fs.existsSync(ffmpegPath()), ytdlp: ytdlpCmd() }),
  'prof:state': () => ({ ...profiles }),
  'prof:set': (_, d) => { profiles = d; saveProfiles(); return true; },
  'prof:switch': (_, id) => { profiles.current = id; saveProfiles(); win && win.webContents.reload(); return true; },
  'prof:avatar:get': (_, id) => { try { return fs.readFileSync(avatarFile(id)).toString('base64'); } catch { return null; } },
  'prof:avatar:set': (_, id, b64) => { if (b64) fs.writeFileSync(avatarFile(id), Buffer.from(b64, 'base64')); else try { fs.unlinkSync(avatarFile(id)); } catch { /* no había */ } return true; },
  'prof:delete': (_, id) => {
    profiles.list = profiles.list.filter((p) => p.id !== id);
    if (profiles.current === id) profiles.current = profiles.list[0].id;
    saveProfiles();
    try { fs.rmSync(path.join(ud(), 'profiles', id), { recursive: true, force: true }); } catch { /* en uso */ }
    try { fs.unlinkSync(avatarFile(id)); } catch { /* no había */ }
    return true;
  },
  'store:read': (_, name) => rd(path.join(profDir(), name)),
  'store:write': (_, name, text) => { fs.writeFileSync(path.join(profDir(), name), text); return true; },
  'prefs:read': () => { try { return JSON.parse(rd(prefsFile(), '{}')); } catch { return {}; } },
  'prefs:write': (_, o) => { fs.writeFileSync(prefsFile(), JSON.stringify(o)); return true; },

  search: (_, q, n, maxSec) => search(q, n, maxSec),
  radio: (_, id, n) => radio(id, n),
  songInfo: (_, id) => songInfo(id),
  artistAlbums: (_, name) => artistAlbums(name),
  playlistTracks: (_, id) => playlistTracks(id),
  prefetch: (_, id) => { audioInfo(id).catch(() => {}); return true; },
  invalidate: (_, id) => { urlCache.delete('a:' + id); return true; },
  prefetchVideo: (_, id, h) => { videoInfo(id, h).catch(() => {}); return true; },
  lyrics: (_, t) => getLyrics(t),
  translate: (_, lines) => translateLines(lines),
  bpm: (_, t) => getBpm(t),
  isOffline: (_, id) => !!findOffline(id),
  offlineIds: () => { try { return fs.readdirSync(musicDir()).filter((n) => !n.endsWith('.part') && !n.endsWith('.ytdl')).map((n) => n.replace(/\.[^.]+$/, '')); } catch { return []; } },
  offlineVideoIds: () => { try { return fs.readdirSync(videoDir()).filter((n) => !n.endsWith('.part') && !n.endsWith('.ytdl')).map((n) => n.replace(/\.[^.]+$/, '')); } catch { return []; } },
  import: (_, text) => importAny(text, (done, total, message) => send('import:progress', { done, total, message })),

  'dl:enqueue': (_, jobs) => { for (const j of jobs) { if (!dlJobs.has(j.key)) { dlJobs.set(j.key, j); dlQueue.push(j); } } pumpDownloads(); return true; },
  'dl:cancel': (_, key) => { const i = dlQueue.findIndex((j) => j.key === key); if (i >= 0) dlQueue.splice(i, 1); dlJobs.delete(key); return true; },
  'dl:delete': (_, id) => { for (const f of [findOffline(id), findOfflineVideo(id)]) { if (f) try { fs.unlinkSync(f); } catch { /* en uso */ } } return true; },
  storage: () => {
    const size = (d) => { let n = 0; try { for (const f of fs.readdirSync(d)) { try { n += fs.statSync(path.join(d, f)).size; } catch { /* salta */ } } } catch { /* vacío */ } return n; };
    const files = [];
    try { for (const f of fs.readdirSync(musicDir())) { const s = fs.statSync(path.join(musicDir(), f)); files.push({ id: f.replace(/\.[^.]+$/, ''), name: f, size: s.size }); } } catch { /* vacío */ }
    return { music: size(musicDir()), videos: size(videoDir()), lyrics: size(path.join(ud(), 'lyrics')), files, musicDir: musicDir(), videoDir: videoDir(), publicMusic: publicDir('audio'), publicVideo: publicDir('video') };
  },
  openFolder: (_, which) => {
    const d = which === 'music' ? musicDir() : which === 'video' ? videoDir() : which === 'pubmusic' ? publicDir('audio') : which === 'pubvideo' ? publicDir('video') : ud();
    return shell.openPath(d);
  },
  openExternal: (_, url) => { if (/^https?:\/\//.test(url)) shell.openExternal(url); return true; },
  'cache:clear': () => { try { fs.rmSync(path.join(ud(), 'lyrics'), { recursive: true, force: true }); } catch { /* nada */ } return true; },

  'backup:build': () => {
    const root = { app: 'ritmo', version: 2, created: Date.now(), profiles: [], current: profiles.current };
    for (const p of profiles.list) {
      const o = { id: p.id, name: p.name, spec: p.spec || 'letter', files: {} };
      for (const n of BACKUP_FILES) { const t = rd(path.join(profDir(p.id), n)); if (t != null) o.files[n] = t; }
      try { o.avatar = fs.readFileSync(avatarFile(p.id)).toString('base64'); } catch { /* sin foto */ }
      root.profiles.push(o);
    }
    try { root.prefs = JSON.parse(rd(prefsFile(), '{}')); } catch { root.prefs = {}; }
    return JSON.stringify(root);
  },
  'backup:save': async (_, text, name) => {
    const r = await dialog.showSaveDialog(win, { defaultPath: path.join(app.getPath('documents'), name), filters: [{ name: 'Respaldo de Ritmo', extensions: ['json'] }] });
    if (r.canceled || !r.filePath) return null;
    fs.writeFileSync(r.filePath, text);
    return r.filePath;
  },
  'backup:open': async () => {
    const r = await dialog.showOpenDialog(win, { properties: ['openFile'], filters: [{ name: 'Respaldo de Ritmo', extensions: ['json'] }] });
    if (r.canceled || !r.filePaths[0]) return null;
    return fs.readFileSync(r.filePaths[0], 'utf8');
  },
  'backup:restore': (_, text) => {
    const root = JSON.parse(text);
    if (root.app !== 'ritmo') return false;
    if (Array.isArray(root.profiles) && root.profiles.length) {
      for (const o of root.profiles) {
        const d = profDir(o.id);
        for (const n of BACKUP_FILES) if (o.files && typeof o.files[n] === 'string') fs.writeFileSync(path.join(d, n), o.files[n]);
        try { fs.unlinkSync(path.join(d, 'home_cache.json')); } catch { /* no había */ }
        if (o.avatar) fs.writeFileSync(avatarFile(o.id), Buffer.from(o.avatar, 'base64'));
        const have = profiles.list.find((p) => p.id === o.id);
        if (have) { have.name = o.name || have.name; have.spec = o.spec || have.spec; } else profiles.list.push({ id: o.id, name: o.name || o.id, spec: o.spec || 'letter' });
      }
      profiles.list.sort((a, b) => (a.id === 'p0' ? -1 : b.id === 'p0' ? 1 : 0));
      if (root.current && profiles.list.some((p) => p.id === root.current)) profiles.current = root.current;
    } else if (root.files) {
      const d = profDir();
      for (const n of BACKUP_FILES) if (typeof root.files[n] === 'string') fs.writeFileSync(path.join(d, n), root.files[n]);
    }
    saveProfiles();
    if (root.prefs) { const cur = (() => { try { return JSON.parse(rd(prefsFile(), '{}')); } catch { return {}; } })(); fs.writeFileSync(prefsFile(), JSON.stringify({ ...cur, ...root.prefs })); }
    win && win.webContents.reload();
    return true;
  },
  'engine:update': (_, force) => updateEngine(force),
  'update:check': () => checkUpdate(),
  'update:install': (_, url) => installUpdate(url),
  'window:fullscreen': (_, on) => { if (win) win.setFullScreen(!!on); return true; },
  'window:title': (_, t) => { if (win) win.setTitle(t || 'Ritmo'); return true; },
};
for (const [ch, fn] of Object.entries(H)) ipcMain.handle(ch, async (e, ...a) => { try { return await fn(e, ...a); } catch (err) { throw new Error(String(err && err.message ? err.message : err)); } });


// ------------------------------------------------------------------ Widgets (mini reproductores)

const WSIZES = { s: [340, 92], m: [340, 190], l: [340, 400] };
const widgets = {};
let wState = null, tray = null;
const wFile = () => path.join(app.getPath('userData'), 'widgets.json');
function wLoad() { try { return JSON.parse(fs.readFileSync(wFile(), 'utf8')); } catch { return {}; } }
function wSave(patch) { const d = Object.assign(wLoad(), patch); try { fs.writeFileSync(wFile(), JSON.stringify(d)); } catch { /* sin permiso */ } }
function openWidget(k) {
  if (widgets[k]) { widgets[k].show(); return; }
  const saved = (wLoad().pos || {})[k];
  const [w, h] = WSIZES[k];
  const wa = screen.getPrimaryDisplay().workArea;
  const x = saved ? saved.x : wa.x + wa.width - w - 20, y = saved ? saved.y : wa.y + 20;
  const bw = new BrowserWindow({
    width: w, height: h, x, y, frame: false, transparent: true, resizable: false, skipTaskbar: true, alwaysOnTop: true,
    hasShadow: false, show: false, title: 'Ritmo widget',
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, backgroundThrottling: false },
  });
  bw.setAlwaysOnTop(true, 'floating');
  bw.loadFile(path.join(__dirname, 'renderer', 'widget.html'), { query: { size: k } });
  bw.once('ready-to-show', () => bw.show());
  bw.on('moved', () => { const [px, py] = bw.getPosition(); const pos = wLoad().pos || {}; pos[k] = { x: px, y: py }; wSave({ pos }); });
  bw.on('closed', () => { delete widgets[k]; });
  widgets[k] = bw;
  const o = new Set(wLoad().open || []); o.add(k); wSave({ open: [...o] });
}
function closeWidget(k, remember = true) {
  if (widgets[k]) { const b = widgets[k]; delete widgets[k]; b.destroy(); }
  if (remember) { const o = new Set(wLoad().open || []); o.delete(k); wSave({ open: [...o] }); }
}
function toggleWidget(k) { if (widgets[k]) closeWidget(k); else openWidget(k); }
function sendMain(c) { if (win && !win.isDestroyed()) win.webContents.send('widget:do', c); }
function showMain() { if (win) { if (win.isMinimized()) win.restore(); win.show(); win.focus(); } }
function buildTray() {
  try {
    tray = new Tray(nativeImage.createFromPath(path.join(__dirname, 'assets', 'icon.png')).resize({ width: 16, height: 16 }));
    tray.setToolTip('Ritmo');
    const menu = () => Menu.buildFromTemplate([
      { label: 'Abrir Ritmo', click: showMain },
      { type: 'separator' },
      { label: 'Reproducir / pausa', click: () => sendMain('toggle') },
      { label: 'Siguiente', click: () => sendMain('next') },
      { label: 'Anterior', click: () => sendMain('prev') },
      { type: 'separator' },
      { label: 'Widget pequeño', type: 'checkbox', checked: !!widgets.s, click: () => toggleWidget('s') },
      { label: 'Widget mediano', type: 'checkbox', checked: !!widgets.m, click: () => toggleWidget('m') },
      { label: 'Widget grande', type: 'checkbox', checked: !!widgets.l, click: () => toggleWidget('l') },
      { type: 'separator' },
      { label: 'Salir', click: () => app.quit() },
    ]);
    tray.on('click', showMain);
    tray.on('right-click', () => tray.popUpContextMenu(menu()));
  } catch { /* sin bandeja */ }
}
H['widget:push'] = (_, d) => { wState = d; for (const b of Object.values(widgets)) if (!b.isDestroyed()) b.webContents.send('widget:state', d); return true; };
H['widget:ready'] = (e) => { if (wState) e.sender.send('widget:state', wState); return true; };
H['widget:toggle'] = (_, k) => { if (WSIZES[k]) toggleWidget(k); return !!widgets[k]; };
H['widget:list'] = () => Object.keys(widgets);
H['widget:cmd'] = (_, c) => {
  if (c.startsWith('close:')) closeWidget(c.slice(6));
  else if (c === 'show') showMain();
  else { if (c.startsWith('nav:')) showMain(); sendMain(c); }
  return true;
};

for (const ch of ['widget:push','widget:ready','widget:toggle','widget:list','widget:cmd']) { const fn = H[ch]; ipcMain.handle(ch, async (e, ...a) => fn(e, ...a)); }

// ------------------------------------------------------------------ Ventana

async function createWindow() {
  win = new BrowserWindow({
    width: 1320, height: 860, minWidth: 900, minHeight: 600,
    backgroundColor: '#07090C', title: 'Ritmo', autoHideMenuBar: true,
    icon: path.join(__dirname, 'assets', 'icon.png'),
    titleBarStyle: 'hidden',
    titleBarOverlay: { color: '#07090C', symbolColor: '#ffffff', height: 40 },
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, backgroundThrottling: false, sandbox: false },
  });
  Menu.setApplicationMenu(null);
  win.webContents.setWindowOpenHandler(({ url }) => { if (/^https?:\/\//.test(url)) shell.openExternal(url); return { action: 'deny' }; });
  win.webContents.on('will-navigate', (e, url) => { if (!url.startsWith('file:')) { e.preventDefault(); if (/^https?:\/\//.test(url)) shell.openExternal(url); } });
  await win.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  win.on('closed', () => { win = null; app.quit(); });
}

app.on('second-instance', () => { if (win) { if (win.isMinimized()) win.restore(); win.focus(); } });
app.whenReady().then(async () => {
  prepareBinaries();
  await startServer();
  await createWindow();
  buildTray();
  for (const k of (wLoad().open || [])) if (WSIZES[k]) openWidget(k);
  setTimeout(() => { updateEngine(false).catch(() => {}); }, 15000);
});
app.on('before-quit', () => { for (const k of Object.keys(widgets)) closeWidget(k, false); });
app.on('window-all-closed', () => { for (const p of activeProcs) { try { p.kill(); } catch { /* ya salió */ } } app.quit(); });
