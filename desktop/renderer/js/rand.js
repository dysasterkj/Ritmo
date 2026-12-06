// Canciones para el botón de fiesta (logo): favoritas, descargas y recientes
import { S } from './store.js';
export const pool = () => { const seen = new Set(); return [...S.lib.liked, ...S.lib.downloads, ...S.lib.recent].filter((t) => !seen.has(t.id) && seen.add(t.id)).slice(0, 60); };
