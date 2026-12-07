// Gera assets/lottie/lock-open.json (cadeado ABERTO) derivado do lock.json (fechado), para os
// dois manterem o mesmo desenho: mesmo corpo, cores, traço e balanço do `pivo`; só a alça muda —
// erguida e girada para fora, apoiada na perna direita. Frame 0 = cadeado aberto (repouso).
//
//   node scripts/lottie/lock-open.mjs [--mobile=<pasta mobile/ do app Flutter>]
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, '..', '..');
const lottieDir = join(root, 'frontend', 'src', 'assets', 'lottie');
const lock = JSON.parse(readFileSync(join(lottieDir, 'lock.json'), 'utf8'));

const open = structuredClone(lock);
open.nm = 'cadeado-aberto';
const alca = open.layers.find((l) => l.nm === 'alca');
if (!alca) throw new Error('lock.json sem a camada "alca"');

// No lock.json a alça fica em p=[32,32] com âncora [0,0]; a perna direita termina em (9,4).
// Ancorar nesse ponto permite girar a alça em torno da perna direita.
const LIFT = 7;     // quanto a alça sobe para sair do corpo
const SWING = -28;  // giro (graus, anti-horário) que tira a perna esquerda para fora
const pivotX = 32 + 9, pivotY = 32 + 4 - LIFT;
const ease = { i: { x: [0.4, 0.4, 0.4], y: [1, 1, 1] }, o: { x: [0.6, 0.6, 0.6], y: [0, 0, 0] } };
const easeR = { i: { x: [0.4], y: [1] }, o: { x: [0.6], y: [0] } };

alca.ks.a = { a: 0, k: [9, 4, 0] };
// mesmo "pulinho" da alça do lock.json (frames 40–54), agora a partir da posição aberta
alca.ks.p = {
  a: 1,
  k: [
    { t: 0, s: [pivotX, pivotY, 0], ...ease },
    { t: 40, s: [pivotX, pivotY, 0], ...ease },
    { t: 46, s: [pivotX, pivotY - 3, 0], ...ease },
    { t: 54, s: [pivotX, pivotY, 0], ...ease },
    { t: lock.op, s: [pivotX, pivotY, 0] },
  ],
};
alca.ks.r = {
  a: 1,
  k: [
    { t: 0, s: [SWING], ...easeR },
    { t: 40, s: [SWING], ...easeR },
    { t: 46, s: [SWING - 8], ...easeR },
    { t: 56, s: [SWING], ...easeR },
    { t: lock.op, s: [SWING] },
  ],
};

const json = JSON.stringify(open) + '\n';
const targets = [lottieDir];
const mobile = process.argv.find((a) => a.startsWith('--mobile='))?.slice(9);
if (mobile) targets.push(join(resolve(mobile), 'assets', 'lottie'));
for (const dir of targets) writeFileSync(join(dir, 'lock-open.json'), json);
console.log(`lock-open.json gerado em: ${targets.join(', ')}`);
