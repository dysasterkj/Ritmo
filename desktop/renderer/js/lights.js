// Ciclo de dibujo central: niveles de audio, luces de ambiente (Neutro / Chimenea / Fiesta), onda de progreso y fiesta
import { $, on, clamp, pick, palette } from './util.js';
import * as eng from './engine.js';
import { pref, setPref, S } from './store.js';
import * as P from './player.js';

export const AMBIENT_NAMES = ['Neutro', 'Chimenea', 'Fiesta'];
export const LV = { b: 0, m: 0, h: 0 };
const subs = new Set();
export const onFrame = (fn) => { subs.add(fn); return () => subs.delete(fn); };
let pal = ['#2EE6C5', '#8B7BFF', '#FF5FA2'];
let last = performance.now();

on('now', async (t) => { if (t) pal = await palette(t.id); });
const sm = (a, b) => (b > a ? a + (b - a) * 0.55 : a + (b - a) * 0.15);

function frame(ts) {
  const dt = Math.min(0.1, (ts - last) / 1000); last = ts;
  const l = eng.levels();
  LV.b = sm(LV.b, l[0]); LV.m = sm(LV.m, l[1]); LV.h = sm(LV.h, l[2]);
  for (const f of subs) { try { f(dt, ts); } catch { /* sigue */ } }
  drawAmbient(ts);
  requestAnimationFrame(frame);
}

// ---------------- Luces de ambiente
const cv = () => $('#lights');
export function setAmbient(i) { setPref('ambient', i); applyAmbient(); }
export function applyAmbient() { const c = cv(); if (c) c.classList.toggle('on', pref('ambient', 0) > 0); }
export function cycleAmbient() { setAmbient((pref('ambient', 0) + 1) % 3); return AMBIENT_NAMES[pref('ambient', 0)]; }
function drawAmbient(ts) {
  const mode = pref('ambient', 0); const c = cv(); if (!c || mode === 0) return;
  const w = c.clientWidth, hgt = c.clientHeight; if (c.width !== w) c.width = w; if (c.height !== hgt) c.height = hgt;
  const g = c.getContext('2d'); g.clearRect(0, 0, w, hgt); g.globalCompositeOperation = 'lighter';
  const t = ts / 1000; const playing = eng.isPlaying(); const k = playing ? 1 : 0.35;
  if (mode === 1) {
    const flick = 0.75 + 0.25 * Math.sin(t * 7.3) * Math.sin(t * 3.1 + 1) + LV.b * 0.4;
    const r = Math.max(w, hgt) * (0.55 + 0.1 * flick);
    for (const [x, col, a] of [[0.12, '255,120,40', 0.5], [0.5, '255,170,60', 0.38], [0.88, '255,90,30', 0.5]]) {
      const gr = g.createRadialGradient(w * x, hgt * 1.02, 0, w * x, hgt * 1.02, r);
      gr.addColorStop(0, `rgba(${col},${a * flick * k})`); gr.addColorStop(1, `rgba(${col},0)`); g.fillStyle = gr; g.fillRect(0, 0, w, hgt);
    }
  } else {
    const cols = [pal[0], pal[1], pal[2], '#FFD600'];
    for (let i = 0; i < 4; i++) {
      const x = w * (0.5 + 0.45 * Math.sin(t * (0.5 + i * 0.23) + i * 1.9)); const y = hgt * (0.35 + 0.3 * Math.cos(t * (0.4 + i * 0.17) + i));
      const r = Math.max(w, hgt) * (0.28 + 0.2 * LV.b + 0.05 * i); const gr = g.createRadialGradient(x, y, 0, x, y, r);
      gr.addColorStop(0, hexA(cols[i], (0.34 + 0.4 * LV.b) * k)); gr.addColorStop(1, hexA(cols[i], 0)); g.fillStyle = gr; g.fillRect(0, 0, w, hgt);
    }
  }
}
function hexA(col, a) {
  if (col.startsWith('rgb')) return col.replace('rgb(', 'rgba(').replace(')', `,${a})`);
  const n = parseInt(col.slice(1), 16); return `rgba(${n >> 16},${(n >> 8) & 255},${n & 255},${a})`;
}

// ---------------- Onda de progreso (igual que en el teléfono)
export function makeWave(canvas, { frac, playing, onChange, onDone, amp = 1, stroke = 3, interactive = true }) {
  let ph = 0; let drag = null; const st = [0, 0, 0];
  const draw = (dt) => {
    const dpr = devicePixelRatio || 1; const w = canvas.clientWidth, hgt = canvas.clientHeight;
    if (!w) return;
    if (canvas.width !== Math.round(w * dpr)) { canvas.width = Math.round(w * dpr); canvas.height = Math.round(hgt * dpr); }
    const g = canvas.getContext('2d'); g.setTransform(dpr, 0, 0, dpr, 0, 0); g.clearRect(0, 0, w, hgt);
    st[0] = sm(st[0], LV.b); st[1] = sm(st[1], LV.m); st[2] = sm(st[2], LV.h);
    if (playing()) ph += dt;
    const f = clamp(drag ?? frac(), 0, 1); const x0 = 8, x1 = w - 8; const px = x0 + (x1 - x0) * f; const cy = hgt / 2;
    const a1 = (1.2 + 6 * st[0]) * amp, a2 = (0.4 + 3.5 * st[1]) * amp, a3 = (0.2 + 2.2 * st[2]) * amp;
    g.lineCap = 'round'; g.lineWidth = stroke;
    g.strokeStyle = 'rgba(255,255,255,.28)'; g.beginPath(); g.moveTo(px, cy); g.lineTo(x1, cy); g.stroke();
    g.strokeStyle = '#fff'; g.beginPath();
    const k1 = 2 * Math.PI / 58, k2 = 2 * Math.PI / 27, k3 = 2 * Math.PI / 12; let first = true;
    for (let x = x0; x <= px; x += 2) { const tp = Math.min(1, (x - x0) / 16); const y = cy + tp * (a1 * Math.sin(k1 * x - ph * 4.5) + a2 * Math.sin(k2 * x + ph * 7) + a3 * Math.sin(k3 * x - ph * 11)); if (first) { g.moveTo(x, y); first = false; } else g.lineTo(x, y); }
    if (first) g.moveTo(x0, cy); g.stroke();
    if (interactive) { const hh = Math.min(10, hgt / 2 - 1); g.fillStyle = '#fff'; g.beginPath(); g.roundRect(px - 1.5, cy - hh, 3, hh * 2, 2); g.fill(); }
  };
  const off = onFrame(draw);
  if (interactive) {
    const at = (e) => clamp((e.clientX - canvas.getBoundingClientRect().left - 8) / (canvas.clientWidth - 16), 0, 1);
    canvas.onpointerdown = (e) => { canvas.setPointerCapture(e.pointerId); drag = at(e); onChange(drag); };
    canvas.onpointermove = (e) => { if (drag !== null) { drag = at(e); onChange(drag); } };
    canvas.onpointerup = () => { if (drag !== null) { const f = drag; drag = null; onDone(f); } };
    canvas.onpointercancel = canvas.onpointerup;
  }
  return off;
}

// ---------------- Fiesta (tocar el logo)
const SLOGANS = ['¡A mover el esqueleto! 💃', '¡Que no pare la fiesta! 🎉', '¡Sube el volumen! 🔊', '¡Hoy se baila! 🕺', '¡Ritmo, ritmo, ritmo! 🥁', '¡Vamos con todo! 🔥', '¡Fiesta en casa! 🪩'];
export function party() {
  const old = $('#party'); if (old) old.remove();
  const box = document.createElement('div'); box.id = 'party'; box.innerHTML = `<canvas></canvas><div class="slogan">${pick(SLOGANS)}</div>`; document.body.appendChild(box);
  const c = box.querySelector('canvas'); c.width = innerWidth; c.height = innerHeight; const g = c.getContext('2d');
  const cols = ['#1DB954', '#2EE6C5', '#8B7BFF', '#FF5FA2', '#FF8A3D', '#FFD600', '#3B82F6'];
  const conf = Array.from({ length: 140 }, () => ({ x: Math.random() * c.width, y: -Math.random() * c.height, vx: (Math.random() - .5) * 2, vy: 2 + Math.random() * 4, r: 4 + Math.random() * 6, c: pick(cols), rot: Math.random() * 6 }));
  const t0 = performance.now();
  const loop = (ts) => {
    const t = (ts - t0) / 1000; if (t > 5.2) { box.remove(); return; }
    g.clearRect(0, 0, c.width, c.height); g.globalCompositeOperation = 'lighter';
    for (let i = 0; i < 7; i++) { const a = t * (0.8 + i * 0.12) + i; const x = c.width * (0.1 + 0.8 * i / 6); const gr = g.createLinearGradient(x, 0, x + Math.sin(a) * c.width * 0.4, c.height); gr.addColorStop(0, hexA(cols[i % 7], 0.5)); gr.addColorStop(1, hexA(cols[i % 7], 0)); g.fillStyle = gr; g.beginPath(); g.moveTo(x - 14, 0); g.lineTo(x + 14, 0); g.lineTo(x + Math.sin(a) * c.width * 0.4 + 90, c.height); g.lineTo(x + Math.sin(a) * c.width * 0.4 - 90, c.height); g.fill(); }
    g.globalCompositeOperation = 'source-over';
    for (const p of conf) { p.x += p.vx; p.y += p.vy; p.rot += 0.1; if (p.y > c.height) p.y = -10; g.save(); g.translate(p.x, p.y); g.rotate(p.rot); g.fillStyle = p.c; g.fillRect(-p.r / 2, -p.r / 4, p.r, p.r / 2); g.restore(); }
    box.style.opacity = t > 4.4 ? String(1 - (t - 4.4) / 0.8) : '1';
    requestAnimationFrame(loop);
  };
  requestAnimationFrame(loop);
}

export function startFrames() { requestAnimationFrame(frame); applyAmbient(); }
