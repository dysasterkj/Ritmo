// Utilidades compartidas
export const api = window.api;
export const invoke = (ch, ...a) => api.invoke(ch, ...a);
export const $ = (s, r = document) => r.querySelector(s);
export const $$ = (s, r = document) => [...r.querySelectorAll(s)];
export const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
export const fmt = (sec) => { sec = Math.max(0, Math.floor(sec || 0)); const m = Math.floor(sec / 60); const s = sec % 60; return m + ':' + String(s).padStart(2, '0'); };
export const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
export const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
export const debounce = (fn, ms) => { let t; return (...a) => { clearTimeout(t); t = setTimeout(() => fn(...a), ms); }; };
export const norm = (s) => String(s || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
export const shuffle = (a) => { const x = a.slice(); for (let i = x.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [x[i], x[j]] = [x[j], x[i]]; } return x; };
export const pick = (a) => a[Math.floor(Math.random() * a.length)];

export const ENV = { port: 0 };
export const thumb = (id) => `https://i.ytimg.com/vi/${id}/mqdefault.jpg`;
export const thumbHq = (id) => `https://i.ytimg.com/vi/${id}/hqdefault.jpg`;
export const proxied = (u) => `http://127.0.0.1:${ENV.port}/img?u=${encodeURIComponent(u)}`;
export const audioUrl = (id) => `http://127.0.0.1:${ENV.port}/a/${id}`;
export const videoUrl = (id, h) => `http://127.0.0.1:${ENV.port}/v/${id}/${h}`;

export function mainArtistOf(a) {
  let x = String(a || '').replace(/\s+and\s+\d+\s+more.*$/i, '');
  x = x.split(/\s*,\s*|\s+(?:feat\.?|ft\.?|featuring|con|with)\s+/i)[0];
  return x.trim() || String(a || '').trim();
}

export function toast(msg, ms = 3200) {
  const box = $('#toasts');
  const d = document.createElement('div');
  d.className = 'toast';
  d.textContent = msg;
  box.appendChild(d);
  setTimeout(() => { d.style.transition = 'opacity .3s'; d.style.opacity = '0'; setTimeout(() => d.remove(), 320); }, ms);
}

// Eventos simples
const L = {};
export const on = (ev, fn) => { (L[ev] ||= new Set()).add(fn); return () => L[ev].delete(fn); };
export const emit = (ev, d) => { (L[ev] || []).forEach((f) => { try { f(d); } catch (e) { console.error(ev, e); } }); };

export function h(html) { const t = document.createElement('template'); t.innerHTML = html.trim(); return t.content.firstElementChild; }

/** Color dominante de una carátula (para luces y fondo). */
const palCache = new Map();
export async function palette(id) {
  if (palCache.has(id)) return palCache.get(id);
  const res = ['#2EE6C5', '#8B7BFF', '#FF5FA2'];
  try {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    await new Promise((ok, no) => { img.onload = ok; img.onerror = no; img.src = proxied(thumb(id)); });
    const c = document.createElement('canvas'); c.width = c.height = 24;
    const x = c.getContext('2d', { willReadFrequently: true });
    x.drawImage(img, 0, 6, 320, 168, 0, 0, 24, 24);
    const d = x.getImageData(0, 0, 24, 24).data;
    const buckets = new Map();
    for (let i = 0; i < d.length; i += 4) {
      const r = d[i], g = d[i + 1], b = d[i + 2];
      const mx = Math.max(r, g, b), mn = Math.min(r, g, b);
      if (mx < 50 || mx - mn < 40) continue;
      const k = `${r >> 5},${g >> 5},${b >> 5}`;
      const e = buckets.get(k) || { n: 0, r: 0, g: 0, b: 0 };
      e.n++; e.r += r; e.g += g; e.b += b; buckets.set(k, e);
    }
    const top = [...buckets.values()].sort((a, b) => b.n - a.n).slice(0, 3).map((e) => `rgb(${Math.round(e.r / e.n)},${Math.round(e.g / e.n)},${Math.round(e.b / e.n)})`);
    top.forEach((c2, i) => { res[i] = c2; });
  } catch { /* se queda con los colores por defecto */ }
  palCache.set(id, res);
  return res;
}
