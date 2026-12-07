// Folha de contato das medalhas: renderiza cada animação em alguns frames (lottie-web, SVG)
// e tira um screenshot com o navegador headless — para revisar o desenho sem subir o app.
//
//   node scripts/lottie/preview.mjs [saida.png] [--only=a,b] [--size=96] [--frames=0,30,60,90]
import { readdirSync, readFileSync, writeFileSync, existsSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { execFileSync } from 'node:child_process';
import { tmpdir } from 'node:os';

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, '..', '..');
const player = join(root, 'frontend', 'node_modules', 'lottie-web', 'build', 'player', 'lottie.min.js');

const arg = (name, def) => process.argv.find((a) => a.startsWith(`--${name}=`))?.split('=')[1] ?? def;
// --dir=<pasta> revisa outros Lotties (padrão: as medalhas)
const dir = resolve(arg('dir', join(root, 'frontend', 'src', 'assets', 'lottie', 'medals')));
const out = resolve(process.argv[2] && !process.argv[2].startsWith('--') ? process.argv[2] : join(tmpdir(), 'medals-preview.png'));
const only = arg('only', '')?.split(',').filter(Boolean);
const size = Number(arg('size', 96));
const frames = arg('frames', '0,30,60,90').split(',').map(Number);

const files = readdirSync(dir).filter((f) => f.endsWith('.json')).filter((f) => !only.length || only.includes(f.replace('.json', '')));
const data = Object.fromEntries(files.map((f) => [f.replace('.json', ''), JSON.parse(readFileSync(join(dir, f), 'utf8'))]));

const cols = frames.length * 2;
const html = `<!doctype html><meta charset="utf-8">
<style>
  body { margin: 0; font: 12px system-ui, sans-serif; background: #fff; }
  table { border-collapse: collapse; }
  td { padding: 4px; text-align: center; }
  td.name { text-align: left; font-weight: 700; width: 150px; padding-left: 10px; }
  td.dark { background: #0F1F1D; }
  .box { width: ${size}px; height: ${size}px; }
  th { font-weight: 600; color: #667; padding: 6px; }
</style>
<table><tr><th></th>${frames.map((f) => `<th>claro f${f}</th>`).join('')}${frames.map((f) => `<th class="d">escuro f${f}</th>`).join('')}</tr>
${Object.keys(data).map((code) => `<tr><td class="name">${code}</td>${frames.map((f) => `<td><div class="box" data-c="${code}" data-f="${f}"></div></td>`).join('')}${frames.map((f) => `<td class="dark"><div class="box" data-c="${code}" data-f="${f}"></div></td>`).join('')}</tr>`).join('\n')}
</table>
<script src="${pathToFileURL(player).href}"></script>
<script>
  const DATA = ${JSON.stringify(data)};
  document.querySelectorAll('.box').forEach((el) => {
    const a = lottie.loadAnimation({ container: el, renderer: 'svg', loop: false, autoplay: false,
      animationData: JSON.parse(JSON.stringify(DATA[el.dataset.c])) });
    a.goToAndStop(Number(el.dataset.f), true);
  });
</script>`;
const htmlPath = join(tmpdir(), 'medals-preview.html');
writeFileSync(htmlPath, html);

const edge = ['C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', 'C:/Program Files/Google/Chrome/Application/chrome.exe'].find(existsSync);
if (!edge) { console.log(`Sem navegador headless; abra ${htmlPath}`); process.exit(0); }
const width = 170 + cols * (size + 9);
const height = 40 + Object.keys(data).length * (size + 9);
execFileSync(edge, ['--headless', '--disable-gpu', '--hide-scrollbars', `--window-size=${width},${height}`,
  '--virtual-time-budget=4000', `--screenshot=${out}`, pathToFileURL(htmlPath).href], { stdio: 'ignore' });
console.log(out);
