#!/usr/bin/env node
/**
 * Converte capas SVG do blog em PNG 1600×900 (formato aceito pelo upload de capa do admin:
 * JPEG, PNG ou WebP, máx. 5 MB). Renderiza cada SVG no Microsoft Edge headless.
 *
 * Uso:
 *   node .claude/skills/blog-materia/svg-para-png.mjs <slug> [<slug> ...]
 *   node .claude/skills/blog-materia/svg-para-png.mjs --todas      (todas as .svg da pasta)
 *   --pasta <dir>   pasta das capas (padrão: frontend/src/assets/blog)
 *   --manter-svg    não apaga o .svg depois de gerar o .png
 */
import { execFileSync } from 'node:child_process';
import { existsSync, readdirSync, readFileSync, statSync, unlinkSync, writeFileSync, mkdtempSync, rmSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { tmpdir } from 'node:os';
import { pathToFileURL } from 'node:url';

const args = process.argv.slice(2);
const flag = n => args.includes(`--${n}`);
const opt = (n, d) => { const i = args.indexOf(`--${n}`); return i >= 0 ? args[i + 1] : d; };
const dir = resolve(opt('pasta', 'frontend/src/assets/blog'));
const slugs = flag('todas')
  ? readdirSync(dir).filter(f => f.endsWith('.svg')).map(f => f.slice(0, -4))
  : args.filter((a, i) => !a.startsWith('--') && args[i - 1] !== '--pasta');
if (!slugs.length) { console.error('Informe os slugs ou --todas.'); process.exit(1); }

const edge = [
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files/Microsoft/Edge/Application/msedge.exe',
].find(existsSync);
if (!edge) { console.error('Microsoft Edge não encontrado.'); process.exit(1); }

const tmp = mkdtempSync(join(tmpdir(), 'capa-'));
try {
  for (const slug of slugs) {
    const svg = join(dir, `${slug}.svg`);
    if (!existsSync(svg)) { console.error(`✗ ${slug}: SVG não encontrado`); continue; }
    const html = join(tmp, `${slug}.html`);
    writeFileSync(html, `<!doctype html><html><body style="margin:0;overflow:hidden">${readFileSync(svg, 'utf8')}</body></html>`);
    const png = join(dir, `${slug}.png`);
    execFileSync(edge, ['--headless=new', '--disable-gpu', '--hide-scrollbars', '--force-device-scale-factor=1',
      '--window-size=1600,900', `--screenshot=${png}`, pathToFileURL(html).href], { stdio: 'ignore' });
    const kb = Math.round(statSync(png).size / 1024);
    if (!flag('manter-svg')) unlinkSync(svg);
    console.log(`✓ ${slug}.png (${kb} KB)`);
  }
} finally {
  rmSync(tmp, { recursive: true, force: true });
}
