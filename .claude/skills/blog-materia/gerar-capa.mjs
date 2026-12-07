#!/usr/bin/env node
/**
 * Gera a capa SVG (1600×900) de uma matéria do blog, no mesmo padrão visual das capas em
 * frontend/src/assets/blog/. Sem dependências.
 *
 * Uso:
 *   node .claude/skills/blog-materia/gerar-capa.mjs --slug guia-unicamp-2027 \
 *     --categoria vestibulares --sobretitulo "GUIA COMPLETO" \
 *     --titulo "Unicamp 2027" --subtitulo "Calendário · Provas · Obras"
 *
 *   --titulo aceita até 2 linhas separadas por "|" (ex.: "Vestibulinho|Etec 2027").
 *   --cor força a paleta: lime | teal | gold | coral | ink | violet (padrão: pela categoria).
 *   --saida muda a pasta (padrão: frontend/src/assets/blog).
 *
 * Mantém o texto na faixa central (y 180–720): o artigo recorta a capa em 21:9 e o card em 16:9.
 */
import { mkdirSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

function arg(name, fallback = '') {
  const i = process.argv.indexOf(`--${name}`);
  return i >= 0 && process.argv[i + 1] !== undefined ? process.argv[i + 1] : fallback;
}

const INK = '#062421';
// fundo, cor do título, cor do texto de apoio, cor das decorações
const PALETTES = {
  lime:  { bg: '#B7F23D', title: INK, text: INK, deco: INK },
  teal:  { bg: '#0FB7A6', title: INK, text: INK, deco: INK },
  gold:  { bg: '#FFC53D', title: INK, text: INK, deco: INK },
  coral: { bg: '#FF6B5E', title: INK, text: INK, deco: INK },
  ink:   { bg: INK, title: '#B7F23D', text: '#E8F2F0', deco: '#B7F23D' },
  violet: { bg: '#8B7CF6', title: INK, text: INK, deco: INK },
};
// Mesmas cores de capa por categoria usadas no card do blog (BLOG_CATEGORIES).
const BY_CATEGORY = { enem: 'lime', vestibulares: 'gold', concursos: 'coral', dicas: 'ink', novidades: 'teal', plataforma: 'violet' };

const slug = arg('slug');
const titulo = arg('titulo');
if (!slug || !titulo) {
  console.error('Informe pelo menos --slug e --titulo. Veja o cabeçalho do arquivo para as opções.');
  process.exit(1);
}
const palette = PALETTES[arg('cor') || BY_CATEGORY[arg('categoria')] || 'teal'];
if (!palette) {
  console.error('--cor inválida. Use lime, teal, gold, coral, ink ou violet.');
  process.exit(1);
}

const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const lines = titulo.split('|').map(l => l.trim()).filter(Boolean).slice(0, 2);
const sobretitulo = arg('sobretitulo', 'BLOG DA SAPIAMENTE').toUpperCase();
const subtitulo = arg('subtitulo');
const font = "'Space Grotesk','Segoe UI',Arial,sans-serif";

const size = lines.length === 1 ? 150 : 128;
const start = 470 - (lines.length - 1) * size * 0.55;
const lastLine = start + (lines.length - 1) * size * 1.05;
const dots = [];
for (let r = 0; r < 4; r++) for (let c = 0; c < 4; c++) dots.push(`<circle cx="${1040 + c * 46}" cy="${250 + r * 46}" r="6"/>`);

const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1600 900" width="1600" height="900" font-family="${font}">
  <rect width="1600" height="900" fill="${palette.bg}"/>
  <circle cx="1390" cy="170" r="330" fill="${palette.deco}" opacity="0.08"/>
  <circle cx="1480" cy="760" r="210" fill="${palette.deco}" opacity="0.10"/>
  <circle cx="1180" cy="520" r="90" fill="none" stroke="${palette.deco}" stroke-width="10" opacity="0.18"/>
  <g fill="${palette.deco}" opacity="0.22">${dots.join('')}</g>
  <text x="124" y="${Math.round(start - size * 0.95)}" font-size="34" font-weight="700" letter-spacing="8" fill="${palette.text}" opacity="0.75">${esc(sobretitulo)}</text>
  ${lines.map((l, i) => `<text x="120" y="${Math.round(start + i * size * 1.05)}" font-size="${size}" font-weight="700" fill="${palette.title}" letter-spacing="-4">${esc(l)}</text>`).join('')}
  <rect x="124" y="${Math.round(lastLine + 56)}" width="120" height="10" rx="5" fill="${palette.title}"/>
  ${subtitulo ? `<text x="124" y="${Math.round(lastLine + 128)}" font-size="38" font-weight="600" fill="${palette.text}" opacity="0.85">${esc(subtitulo)}</text>` : ''}
  <text x="124" y="820" font-size="30" font-weight="700" letter-spacing="2" fill="${palette.text}" opacity="0.6">sapiamente.com/blog</text>
</svg>
`;

const dir = resolve(arg('saida', 'frontend/src/assets/blog'));
mkdirSync(dir, { recursive: true });
const out = join(dir, `${slug}.svg`);
writeFileSync(out, svg, 'utf8');
console.log(`Capa gerada: ${out}`);
console.log(`No front matter use: cover: /assets/blog/${slug}.svg`);
