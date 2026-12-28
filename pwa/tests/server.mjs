// Servidor estático mínimo para desenvolvimento e testes.
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { extname, join, normalize } from 'node:path';
const root = new URL('../site/', import.meta.url).pathname;
const type = { '.html': 'text/html', '.js': 'text/javascript', '.png': 'image/png', '.webmanifest': 'application/manifest+json' };
createServer(async (q, r) => {
  const p = normalize(decodeURIComponent(new URL(q.url, 'http://x').pathname)).replace(/\/$/, '/index.html');
  try { const b = await readFile(join(root, p)); r.writeHead(200, { 'content-type': type[extname(p)] ?? 'text/plain' }).end(b); } catch { r.writeHead(404).end(); }
}).listen(4173, '127.0.0.1', () => console.log('http://127.0.0.1:4173'));
