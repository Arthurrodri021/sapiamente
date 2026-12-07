// Gera as animações Lottie das medalhas (conquistas) a partir de código.
//
//   node scripts/lottie/medals.mjs            → grava frontend/src/assets/lottie/medals/<code>.json
//   node scripts/lottie/medals.mjs --mobile=<pasta mobile/ do app Flutter>
//        → grava também em <mobile>/assets/lottie/medals/ e <mobile>/lib/widgets/medal_codes.dart
//
// Também (re)gera frontend/src/app/shared/components/medal-icon/medal-codes.ts.
//
// O nome do arquivo é o `code` da conquista (tabela achievements). Regras de desenho:
// - canvas 72×72, 60 fps; o frame 0 é a pose de REPOUSO completa (medalha bloqueada
//   congela nele, e o loop volta a ele);
// - formas chapadas e grossas — os ícones são exibidos a partir de ~18px;
// - nada depende de cor de fundo (funciona no tema claro e no escuro).
import { mkdirSync, writeFileSync, existsSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  C, hex, anim, pathData, smoothData, circleData, polyData, arcPoints, sh, morph,
  el, rc, star, fill, stroke, trim, g, composition,
} from './lib.mjs';

const LIME_LIGHT = '#E2FAA6';
const ORANGE = '#FF8A3D';

// ── Peças reutilizáveis ──────────────────────────────────────────────────────
/** Brilho de 4 pontas que pisca uma vez a partir de `start` (frames). */
function sparkle(L, nm, p, size, color, start, dur = 36) {
  const keys = [[0, [0, 0], 'hold']];
  if (start > 0) keys.push([start, [0, 0]]);
  keys.push([start + dur / 2, [100, 100], 'out'], [start + dur, [0, 0], 'hold'], [Math.max(start + dur + 1, 120), [0, 0]]);
  return L(nm, [g('s', [star([0, 0], 4, size, size * 0.32), fill(color)])], {
    p, s: anim(keys), r: anim([[0, 0, 'linear'], [120, 90]]),
  });
}

/** Keyframes amostrados de uma função periódica f(t), t em 0..op (loop sem emenda se f(0)=f(op)). */
function sampled(fn, step = 10, op = 120) {
  const keys = [];
  for (let t = 0; t <= op; t += step) keys.push([t, fn(t), 'linear']);
  return anim(keys);
}

/** Linha reta entre dois pontos (traço). */
const line = (a, b) => sh(polyData([a, b], false));

// ── Medalhas ─────────────────────────────────────────────────────────────────
const MEDALS = {
  // 🏆 Completou um simulado ENEM — taça de bronze balançando
  enem_2023_bronze: () => composition('enem_2023_bronze', {}, (ctx, L) => [
    sparkle(L, 'brilho', [55, 14], 6, C.bronzeLight, 30),
    sparkle(L, 'brilho2', [16, 22], 4, C.bronzeLight, 70),
    L('taca', [
      g('estrela', [star([0, -14], 5, 7, 3.4), fill(C.cream)]),
      g('aro', [rc([0, -26], [36, 6], 3), fill(C.bronzeDeep)]),
      g('corpo', [sh(pathData([
        { v: [-15, -26], i: [0, 0], o: [0, 12] }, { v: [-6, 0], i: [-3, -8], o: [0, 0] },
        { v: [6, 0], i: [0, 0], o: [3, -8] }, { v: [15, -26], i: [0, 12], o: [0, 0] },
      ])), fill(C.bronze)]),
      g('reflexo', [sh(pathData([
        { v: [-10, -22], i: [0, 0], o: [0, 7] }, { v: [-5, -6], i: [-2, -5], o: [0, 0] }, [-7, -6], [-13, -22],
      ])), fill(C.bronzeLight, 70)]),
      g('haste', [rc([0, 4], [7, 9], 1.5), fill(C.bronze)]),
      g('pe', [rc([0, 10], [16, 4], 1.5), fill(C.bronzeDeep)]),
      g('base', [rc([0, 15], [28, 6], 2.5), fill(C.bronzeDeep)]),
      g('alca-esq', [el([-18, -17], [15, 18]), stroke(C.bronzeDeep, 4)]),
      g('alca-dir', [el([18, -17], [15, 18]), stroke(C.bronzeDeep, 4)]),
    ], { p: [36, 55], a: [0, 18], r: anim([[0, 0], [30, -6], [90, 6], [120, 0]]) }),
  ]),

  // 🥇 ENEM 80%+ — medalha de ouro em pêndulo com reflexo passando
  enem_2024_ouro: () => composition('enem_2024_ouro', {}, (ctx, L) => {
    const swing = anim([[0, 0], [30, 8], [90, -8], [120, 0]]);
    return [
      sparkle(L, 'brilho', [58, 40], 5, C.goldLight, 50),
      L('reflexo', [g('faixa', [rc([0, 0], [8, 50]), fill(C.white, 75)], {
        p: anim([[0, [-30, 8], 'hold'], [40, [-30, 8], 'inOut'], [72, [30, 8], 'hold'], [120, [30, 8]]]), r: 25,
      })], { p: [0, 0], parent: 'medalha', mask: circleData(0, 10, 17) }),
      L('medalha', [
        g('estrela', [star([0, 10], 5, 8, 3.6), fill(C.goldLight)]),
        g('aro-interno', [el([0, 10], [24, 24]), stroke(C.goldDeep, 2.5)]),
        g('disco', [el([0, 10], [34, 34]), fill(C.gold), stroke(C.goldDeep, 2)]),
        g('argola', [rc([0, -8], [10, 5], 2), fill(C.goldDeep)]),
        g('fita-dir', [sh(polyData([[2, -30], [12, -30], [4, -7], [-4, -7]])), fill(C.sky)]),
        g('fita-esq', [sh(polyData([[-12, -30], [-2, -30], [4, -7], [-4, -7]])), fill(C.coral)]),
      ], { p: [36, 12], a: [0, -24], r: swing }),
    ];
  }),

  // 🧙 Mestre Bhaskara — chapéu de mago com estrelas e faíscas mágicas
  mestre_bhaskara: () => composition('mestre_bhaskara', {}, (ctx, L) => {
    const cone = (tipX) => pathData([
      { v: [-17, 8], i: [8, 3], o: [3, -14] },
      { v: [tipX, -30], i: [-10, 8], o: [2, 7] },
      { v: [17, 8], i: [-2, -14], o: [-8, 3] },
    ]);
    return [
      sparkle(L, 'faisca1', [12, 14], 5, C.gold, 10),
      sparkle(L, 'faisca2', [60, 22], 6, C.violetLight, 45),
      sparkle(L, 'faisca3', [58, 52], 4, C.gold, 80),
      L('chapeu', [
        g('estrela1', [star([-4, -4], 5, 4.5, 2), fill(C.gold)]),
        g('estrela2', [star([6, -15], 5, 3, 1.4), fill(C.goldLight)]),
        g('lua', [el([7, 2], [5, 5]), fill(C.goldLight)]),
        g('faixa', [sh(pathData([
          { v: [-15, 2], i: [0, 0], o: [8, 2.5] }, { v: [15, 2], i: [-8, 2.5], o: [0, 0] },
          [16, 7], { v: [-16, 7], i: [0, 0], o: [0, 0] },
        ])), fill(C.gold)]),
        g('cone', [sh(morph([[0, cone(6)], [30, cone(10)], [90, cone(2)], [120, cone(6)]])), fill(C.violet)]),
        g('aba', [el([0, 10], [48, 11]), fill(C.violetDeep)]),
      ], { p: anim([[0, [36, 41]], [60, [36, 38]], [120, [36, 41]]]), r: anim([[0, 0], [30, -4], [90, 4], [120, 0]]) }),
    ];
  }),

  // 🏛️ Desafio História — templo clássico com luz varrendo as colunas
  desafio_historia: () => composition('desafio_historia', {}, (ctx, L) => {
    const cols = [-15, -5, 5, 15];
    const shine = cols.map((x, k) => g(`luz${k}`, [rc([x - 1, 1], [2, 19], 1), fill(C.white)], {
      o: anim([[0, 0, 'hold'], [20 + k * 10, 0, 'inOut'], [32 + k * 10, 90, 'inOut'], [46 + k * 10, 0, 'hold'], [120, 0]]),
    }));
    return [
      L('selo', [g('s', [star([0, 0], 5, 3.6, 1.6), fill(C.gold)], {
        s: anim([[0, [100, 100], 'hold'], [64, [100, 100], 'back'], [76, [150, 150], 'inOut'], [90, [100, 100], 'hold'], [120, [100, 100]]]),
      })], { p: [36, 19] }),
      L('templo', [
        ...shine,
        ...cols.map((x, k) => g(`coluna${k}`, [rc([x, 1], [6, 20], 1), fill(C.cream), stroke(C.tealDeep, 1.6)])),
        g('frontao', [sh(polyData([[-25, -11], [0, -25], [25, -11]])), fill(C.teal), stroke(C.tealDeep, 1.6)]),
        g('arquitrave', [rc([0, -11], [52, 5], 1.5), fill(C.tealDeep)]),
        g('degrau1', [rc([0, 13], [50, 4], 1), fill(C.teal)]),
        g('degrau2', [rc([0, 17.5], [58, 5], 1.5), fill(C.tealDeep)]),
      ], { p: [36, 38] }),
    ];
  }),

  // 🔢 Cálculo I — azulejo com a integral sendo redesenhada
  calculo_i: () => composition('calculo_i', {}, (ctx, L) => {
    const integral = smoothData([[11, -16], [7, -20], [3, -16], [1, -8], [-1, 8], [-3, 16], [-7, 20], [-11, 16]], false);
    return [
      sparkle(L, 'brilho', [56, 15], 5, C.lime, 95),
      L('integral', [g('i', [
        sh(integral), stroke(C.white, 5),
        trim(
          anim([[0, 0, 'hold'], [40, 0, 'in'], [58, 100, 'hold'], [59, 0, 'hold'], [120, 0]]),
          anim([[0, 100, 'hold'], [59, 0, 'out'], [95, 100, 'hold'], [120, 100]]),
        ),
      ])], { p: [33, 36] }),
      L('dx', [
        g('d', [el([0, 0], [5, 6]), stroke(C.lime, 2.4)], { p: [0, 0] }),
        g('d-haste', [line([2.5, -6], [2.5, 3]), stroke(C.lime, 2.4)]),
        g('x1', [line([6, -2.5], [11, 3]), stroke(C.lime, 2.4)]),
        g('x2', [line([11, -2.5], [6, 3]), stroke(C.lime, 2.4)]),
      ], { p: [40, 47] }),
      L('azulejo', [
        g('brilho', [rc([-8, -18], [26, 6], 3), fill(C.white, 22)]),
        g('base', [rc([0, 0], [52, 52], 12), fill(C.sky), stroke(C.skyDeep, 2.5)]),
      ], { s: anim([[0, [100, 100], 'hold'], [95, [100, 100], 'back'], [104, [106, 106], 'inOut'], [114, [100, 100], 'hold'], [120, [100, 100]]]) }),
    ];
  }),

  // 🔬 Biologia Celular — célula com membrana ondulando
  biologia_celular: () => composition('biologia_celular', {}, (ctx, L) => {
    const membrane = (phase) => smoothData(Array.from({ length: 12 }, (_, k) => {
      const a = (k / 12) * Math.PI * 2;
      const r = 25 + Math.sin(a * 3 + phase) * 1.8;
      return [Math.cos(a) * r, Math.sin(a) * r * 0.9];
    }));
    const drift = (dx, dy, off, [bx, by] = [0, 0]) =>
      anim([[0, [bx, by]], [30 + off, [bx + dx, by + dy]], [80 + off / 2, [bx - dx, by - dy * 0.5]], [120, [bx, by]]]);
    return [
      L('celula', [
        g('nucleolo', [el([5, -4], [5, 5]), fill(C.violetDeep)]),
        g('nucleo', [el([3, -2], [18, 17]), fill(C.violet), stroke(C.violetDeep, 1.6)], {
          p: [3, -2], a: [3, -2], s: anim([[0, [100, 100]], [60, [109, 109]], [120, [100, 100]]]),
        }),
        g('mitocondria', [el([0, 0], [11, 6]), fill(C.coral), stroke(C.coralDeep, 1.4)], { p: drift(1.5, 1, 0, [-12, 9]), r: -25 }),
        g('vacuolo', [el([13, 10], [7, 7]), fill(C.sky, 85)], { p: drift(-1, 1.5, 10) }),
        g('ponto1', [el([-12, -12], [4, 4]), fill(C.limeDeep)], { p: drift(1, -1, 20) }),
        g('ponto2', [el([-3, 15], [3.5, 3.5]), fill(C.limeDeep)], { p: drift(-1.5, 0.5, 5) }),
        g('ponto3', [el([16, -10], [3, 3]), fill(C.limeDeep)], { p: drift(0.5, 1, 15) }),
        g('membrana', [sh(morph([[0, membrane(0)], [40, membrane(2.1)], [80, membrane(4.2)], [120, membrane(6.283)]])),
          fill(LIME_LIGHT), stroke(C.limeDeep, 3)]),
      ], { p: [36, 36] }),
    ];
  }),

  // 📐 Geometria Espacial — cubo 3D girando (projeção calculada quadro a quadro)
  geometria_espacial: () => composition('geometria_espacial', {}, (ctx, L) => {
    const H = 13, tilt = (28 * Math.PI) / 180, steps = 20;
    const project = (x, y, z, th) => {
      const xr = x * Math.cos(th) + z * Math.sin(th);
      const zr = -x * Math.sin(th) + z * Math.cos(th);
      return [xr, -y * Math.cos(tilt) + zr * Math.sin(tilt)];
    };
    const corners = (y) => [[-H, y, H], [H, y, H], [H, y, -H], [-H, y, -H]];
    const frames = Array.from({ length: steps + 1 }, (_, k) => ({ t: (120 * k) / steps, th: ((30 + (90 * k) / steps) * Math.PI) / 180 }));
    const topKeys = frames.map(({ t, th }) => [t, polyData(corners(H).map(([x, y, z]) => project(x, y, z, th))), 'linear']);
    // face lateral k: entre os cantos k e k+1 do topo e da base
    const sideFace = (k) => {
      const top = corners(H), bot = corners(-H);
      const a = k, b = (k + 1) % 4;
      const path = frames.map(({ t, th }) => [t, polyData([top[a], top[b], bot[b], bot[a]].map(([x, y, z]) => project(x, y, z, th))), 'linear']);
      // normal da face k aponta para o ângulo  (k*90° + 90°) a partir de +z
      const normal = (th) => {
        const nx = [0, 1, 0, -1][k], nz = [1, 0, -1, 0][k];
        return { z: -nx * Math.sin(th) + nz * Math.cos(th), x: nx * Math.cos(th) + nz * Math.sin(th) };
      };
      const vis = frames.map(({ t, th }) => [t, normal(th).z > 0.001 ? 100 : 0, 'hold']);
      const shade = frames.map(({ t, th }) => {
        const lit = 0.5 + 0.5 * normal(th).x; // luz vindo da direita
        const c0 = hex(C.violetDeep), c1 = hex(C.violet);
        return [t, c0.map((v, idx) => (idx === 3 ? 1 : v + (c1[idx] - v) * lit)), 'linear'];
      });
      return g(`face${k}`, [
        sh(morph(path)), { ty: 'fl', c: anim(shade), o: anim(vis), r: 1 },
        { ...stroke(C.violetLight, 1.6), o: anim(vis) },
      ]);
    };
    return [
      sparkle(L, 'vertice', [52, 16], 5, C.lime, 20),
      sparkle(L, 'vertice2', [17, 54], 4, C.lime, 75),
      L('cubo', [
        g('topo', [sh(morph(topKeys)), fill(C.violetLight), stroke(C.white, 1.6)]),
        ...[0, 1, 2, 3].map(sideFace),
      ], { p: anim([[0, [36, 38]], [60, [36, 35]], [120, [36, 38]]]), s: [130, 130] }),
    ];
  }),

  // ⚛️ Física Quântica — átomo com elétrons percorrendo as órbitas
  fisica_quantica: () => composition('fisica_quantica', { op: 120 }, (ctx, L) => {
    const RX = 28, RY = 10;
    const orbitPath = (phase) => {
      const n = 16;
      return anim(Array.from({ length: n + 1 }, (_, k) => {
        const a = phase + (k / n) * Math.PI * 2;
        return [(120 * k) / n, [Math.cos(a) * RX, Math.sin(a) * RY], 'linear'];
      }));
    };
    const orbit = (rot, phase, color) => g(`orbita${rot}`, [
      g('eletron', [el([0, 0], [7, 7]), fill(color), stroke(C.white, 1.4)], { p: orbitPath(phase) }),
      el([0, 0], [RX * 2, RY * 2]), stroke(C.sky, 2.6),
    ], { r: rot });
    return [
      L('nucleo', [g('n', [
        el([-2, -2], [4, 4]), fill(C.coralLight),
        el([0, 0], [12, 12]), fill(C.coral),
      ], { s: anim([[0, [100, 100]], [60, [118, 118]], [120, [100, 100]]]) })]),
      L('atomo', [
        orbit(0, 0, C.lime), orbit(60, 2.1, C.gold), orbit(-60, 4.2, C.coral),
      ], { r: anim([[0, 0, 'linear'], [120, 30]]) }),
    ];
  }),

  // 📖 Literatura Brasileira — livro aberto (capa verde e amarela) virando a página
  literatura_brasileira: () => composition('literatura_brasileira', {}, (ctx, L) => {
    const page = (x, lift) => pathData([
      { v: [0, -12], i: [0, 0], o: [x * 0.4, -lift * 0.6] },
      { v: [x, -16 - lift], i: [-x * 0.25, 0], o: [0, 0] },
      { v: [x * (1 - lift / 40), 14 - lift * 0.4], i: [0, 0], o: [-x * 0.3, 0] },
      { v: [0, 18], i: [x * 0.4, 0], o: [0, 0] },
    ]);
    const lines = (side) => [-6, 0, 6].map((y, k) => g(`linha${side}${k}`, [
      line([side * 5, y - 1], [side * 21, y - 3]), stroke(C.grayLight, 2),
    ]));
    return [
      L('pagina', [g('p', [
        sh(morph([[0, page(26, 0), 'hold'], [30, page(26, 0), 'in'], [52, page(1, 12), 'out'], [74, page(-26, 0), 'hold'], [120, page(-26, 0)]])),
        fill(C.white), stroke(C.gray, 1.4),
      ], { o: anim([[0, 0, 'hold'], [30, 100, 'hold'], [75, 0, 'hold'], [120, 0]]) })], { p: [36, 37] }),
      L('livro', [
        g('marcador', [sh(polyData([[14, 15], [19, 15], [19, 26], [16.5, 23], [14, 26]])), fill(C.coral)]),
        ...lines(-1), ...lines(1),
        g('pag-esq', [sh(page(-26, 0)), fill(C.cream), stroke(C.gray, 1.4)]),
        g('pag-dir', [sh(page(26, 0)), fill(C.cream), stroke(C.gray, 1.4)]),
        g('lombada', [rc([0, 3], [3, 31], 1.5), fill(C.goldDeep)]),
        g('capa', [sh(pathData([
          { v: [0, -9], i: [0, 0], o: [12, -6] }, { v: [29, -12], i: [0, 0], o: [0, 0] }, [29, 18],
          { v: [0, 22], i: [12, 0], o: [-12, 0] }, [-29, 18], { v: [-29, -12], i: [0, 0], o: [12, -6] },
        ])), fill(C.limeDeep), stroke('#5E9A0E', 1.6)]),
      ], { p: anim([[0, [36, 37]], [60, [36, 35]], [120, [36, 37]]]) }),
    ];
  }),

  // 🌍 Geopolítica — globo com continentes girando (máscara circular)
  geopolitica: () => composition('geopolitica', {}, (ctx, L) => {
    const P = 54; // período horizontal do padrão de continentes
    const blobs = [
      [[-14, -14], [-4, -18], [4, -12], [2, -4], [-6, 0], [-4, 8], [-12, 10], [-18, 2], [-20, -8]],
      [[10, 0], [18, -4], [24, 2], [22, 12], [16, 18], [10, 12]],
      [[-6, 14], [2, 12], [6, 18], [0, 22], [-8, 21]],
    ];
    const land = (dx) => blobs.map((b, k) => g(`terra${dx}_${k}`, [sh(smoothData(b.map(([x, y]) => [x + dx, y]))), fill(C.lime), stroke(C.limeDeep, 1.4)]));
    return [
      L('brilho', [g('b', [el([-9, -11], [12, 7]), fill(C.white, 45)], { r: -30 })]),
      L('continentes', [g('mapa', [...land(-P), ...land(0), ...land(P)], {
        p: anim([[0, [0, 0], 'linear'], [120, [P, 0]]]),
      })], { mask: circleData(0, 0, 24) }),
      L('oceano', [
        g('atmosfera', [el([0, 0], [54, 54]), stroke(C.skyLight, 2.2)]),
        g('agua', [el([0, 0], [48, 48]), fill(C.sky), stroke(C.skyDeep, 2)]),
      ]),
    ];
  }),

  // 🎯 Precisão 95% — alvo; a flecha sai e volta a acertar o centro
  precisao_95: () => composition('precisao_95', {}, (ctx, L) => {
    const target = anim([[0, [100, 100], 'hold'], [82, [100, 100], 'out'], [86, [92, 92], 'back'], [96, [104, 104], 'inOut'], [104, [100, 100], 'hold'], [120, [100, 100]]]);
    return [
      L('flecha', [g('f', [
        g('pena1', [sh(polyData([[19, -19], [27, -24], [25, -15], [17, -17]])), fill(C.teal)]),
        g('pena2', [sh(polyData([[19, -19], [24, -27], [15, -25], [17, -17]])), fill(C.tealDeep)]),
        g('haste', [line([0, 0], [21, -21]), stroke(C.brown, 3.2)]),
        g('ponta', [sh(polyData([[-3, 3], [3, -1.5], [1.5, -3]])), fill(C.grayDeep)]),
      ], {
        p: anim([[0, [0, 0], 'hold'], [40, [0, 0], 'in'], [54, [22, -22], 'hold'], [70, [26, -26], 'in'], [82, [0, 0], 'hold'], [120, [0, 0]]]),
        o: anim([[0, 100, 'hold'], [44, 100, 'linear'], [54, 0, 'hold'], [70, 0, 'linear'], [74, 100, 'hold'], [120, 100]]),
        r: anim([[0, 0, 'hold'], [82, 0, 'out'], [88, 7, 'inOut'], [95, -5, 'inOut'], [102, 2, 'inOut'], [108, 0, 'hold'], [120, 0]]),
      })], { p: [37, 35] }),
      L('alvo', [g('a', [
        el([0, 0], [6, 6]), fill(C.coral),
        g('a2', [el([0, 0], [14, 14]), fill(C.white)]),
        g('a3', [el([0, 0], [26, 26]), fill(C.coral)]),
        g('a4', [el([0, 0], [38, 38]), fill(C.white)]),
        g('a5', [el([0, 0], [50, 50]), fill(C.coral), stroke(C.coralDeep, 2)]),
      ], { s: target })], { p: [34, 38] }),
    ];
  }),

  // ⚡ Velocista — raio com flash de energia
  velocidade: () => composition('velocidade', {}, (ctx, L) => {
    const bolt = polyData([[1, -30], [-14, 3], [-2, 3], [-8, 30], [15, -8], [3, -8], [11, -30]]);
    const pulse = anim([[0, [100, 100], 'hold'], [50, [100, 100], 'back'], [58, [114, 114], 'inOut'], [70, [100, 100], 'hold'], [120, [100, 100]]]);
    const spark = (nm, a, b, start) => g(nm, [line(a, b), stroke(C.gold, 2.6), trim(
      anim([[0, 0, 'hold'], [start + 6, 0, 'out'], [start + 16, 100, 'hold'], [120, 100]]),
      anim([[0, 0, 'hold'], [start, 0, 'out'], [start + 10, 100, 'hold'], [120, 100]]),
    )]);
    return [
      L('faiscas', [spark('f1', [16, -14], [27, -20], 52), spark('f2', [-17, 12], [-28, 17], 56), spark('f3', [18, 6], [29, 8], 60)]),
      L('raio', [g('r', [sh(bolt), fill(C.gold), stroke(C.goldDeep, 2, { join: 2 })], {
        s: pulse, p: anim([[0, [0, 0], 'hold'], [50, [0, 0], 'linear'], [53, [1.5, 0], 'linear'], [56, [-1.5, 0], 'linear'], [59, [1, 0], 'linear'], [62, [0, 0], 'hold'], [120, [0, 0]]]),
      })]),
      L('aura', [g('a', [sh(bolt), fill(C.goldLight)], {
        s: anim([[0, [100, 100], 'hold'], [50, [100, 100], 'out'], [70, [150, 150], 'hold'], [120, [150, 150]]]),
        o: anim([[0, 0, 'hold'], [50, 70, 'out'], [72, 0, 'hold'], [120, 0]]),
      })]),
    ];
  }),

  // 🌟 Streak 30 dias — estrela brilhante pulsando
  streak_30: () => composition('streak_30', {}, (ctx, L) => [
    sparkle(L, 's1', [12, 14], 5, C.gold, 0),
    sparkle(L, 's2', [60, 18], 4, C.goldLight, 30),
    sparkle(L, 's3', [60, 56], 5, C.gold, 60),
    sparkle(L, 's4', [12, 56], 4, C.goldLight, 90),
    L('estrela', [g('e', [
      g('reflexo', [star([-3, -3], 5, 9, 4.2), fill(C.goldLight)]),
      star([0, 0], 5, 24, 11), fill(C.gold), stroke(C.goldDeep, 2.2),
    ], {
      r: anim([[0, 0], [60, 10], [120, 0]]),
      s: anim([[0, [100, 100]], [60, [108, 108]], [120, [100, 100]]]),
    })], { p: [36, 37] }),
    L('onda', [g('a', [el([0, 0], [46, 46]), stroke(C.gold, 2.5)], {
      s: anim([[0, [80, 80], 'hold'], [40, [80, 80], 'out'], [90, [140, 140], 'hold'], [120, [140, 140]]]),
      o: anim([[0, 0, 'hold'], [40, 90, 'out'], [90, 0, 'hold'], [120, 0]]),
    })], { p: [36, 37] }),
  ]),

  // 💎 Diamante — gema facetada flutuando com reflexo
  diamante: () => composition('diamante', {}, (ctx, L) => {
    const A = [-16, -14], B = [-5.3, -14], Cc = [5.3, -14], D = [16, -14];
    const Lg = [-26, -4], M1 = [-13, -4], M2 = [0, -4], M3 = [13, -4], R = [26, -4], P = [0, 26];
    const facet = (nm, pts, color) => g(nm, [sh(polyData(pts)), fill(color), stroke(C.skyDeep, 1.3)]);
    const outline = polyData([A, D, R, P, Lg]);
    return [
      sparkle(L, 'brilho1', [56, 14], 6, C.white, 25),
      sparkle(L, 'brilho2', [14, 50], 4, C.skyLight, 70),
      L('reflexo', [g('faixa', [rc([0, 0], [7, 60]), fill(C.white, 70)], {
        p: anim([[0, [-34, 0], 'hold'], [55, [-34, 0], 'inOut'], [85, [34, 0], 'hold'], [120, [34, 0]]]), r: 30,
      })], { p: [0, 0], parent: 'gema', mask: outline }),
      L('gema', [
        facet('c1', [Lg, A, M1], C.sky), facet('c2', [A, B, M1], C.skyLight), facet('c3', [B, M2, M1], C.sky),
        facet('c4', [B, Cc, M2], C.white), facet('c5', [Cc, M3, M2], C.skyLight), facet('c6', [Cc, D, M3], C.sky),
        facet('c7', [D, R, M3], C.skyDeep),
        facet('p1', [Lg, M1, P], C.sky), facet('p2', [M1, M2, P], C.skyLight), facet('p3', [M2, M3, P], C.sky),
        facet('p4', [M3, R, P], C.skyDeep),
        g('contorno', [sh(outline), stroke(C.skyDeep, 2.2)]),
      ], { p: anim([[0, [36, 35]], [60, [36, 32]], [120, [36, 35]]]), s: anim([[0, [100, 100]], [60, [104, 104]], [120, [100, 100]]]) }),
    ];
  }),

  // 🚀 Decolagem — foguete com chama tremulando e linhas de velocidade
  decolagem: () => composition('decolagem', {}, (ctx, L) => {
    const flame = (len, wob) => pathData([
      { v: [-5, 14], i: [0, 0], o: [-2, 6] },
      { v: [wob, 14 + len], i: [-3, -2], o: [3, -2] },
      { v: [5, 14], i: [2, 6], o: [0, 0] },
    ]);
    const flick = (scale) => morph(Array.from({ length: 11 }, (_, k) => [k * 12, flame((k % 2 ? 15 : 10) * scale, k % 3 === 0 ? 0 : k % 3 === 1 ? 2 : -2)]));
    const speed = (x, delay) => g(`vel${x}`, [line([x, 18], [x, 30]), stroke(C.teal, 2.4)], {
      p: anim([[0, [0, -6], 'linear'], [delay, [0, -6], 'hold'], [delay + 1, [0, -6], 'linear'], [delay + 40, [0, 10], 'hold'], [120, [0, 10]]]),
      o: anim([[0, 0, 'hold'], [delay + 1, 90, 'linear'], [delay + 40, 0, 'hold'], [120, 0]]),
    });
    return [
      L('foguete', [
        g('janela', [el([0, -6], [9, 9]), fill(C.sky), stroke(C.skyDeep, 2)]),
        g('ponta', [sh(pathData([
          { v: [0, -26], i: [-4, 2], o: [4, 2] }, { v: [7.6, -16], i: [-1.5, -3], o: [0, 0] }, { v: [-7.6, -16], i: [0, 0], o: [1.5, -3] },
        ])), fill(C.coral)]),
        g('corpo', [sh(pathData([
          { v: [0, -26], i: [-6, 3], o: [6, 3] }, { v: [10, -6], i: [0, -9], o: [0, 6] },
          { v: [8, 12], i: [1, -5], o: [0, 0] }, { v: [-8, 12], i: [0, 0], o: [-1, -5] },
          { v: [-10, -6], i: [0, 6], o: [0, -9] },
        ])), fill(C.white), stroke(C.grayDeep, 1.8)]),
        g('aleta-esq', [sh(polyData([[-8.5, 1], [-17, 15], [-7.5, 12]])), fill(C.coral), stroke(C.coralDeep, 1.4)]),
        g('aleta-dir', [sh(polyData([[8.5, 1], [17, 15], [7.5, 12]])), fill(C.coral), stroke(C.coralDeep, 1.4)]),
        g('bocal', [rc([0, 13], [11, 4], 1.5), fill(C.grayDeep)]),
        g('chama-in', [sh(flick(0.6)), fill(C.goldLight)]),
        g('chama', [sh(flick(1)), fill(C.gold), stroke(ORANGE, 1.6)]),
        speed(-6, 0), speed(0, 40), speed(6, 80),
      ], {
        p: anim([[0, [36, 37]], [30, [37.5, 35.5]], [60, [36, 37]], [90, [37.5, 35.5]], [120, [36, 37]]]),
        r: 40, s: [92, 92],
      }),
    ];
  }),

  // 🎓 Aprovado — capelo jogado para o alto, borla balançando
  aprovado: () => composition('aprovado', {}, (ctx, L) => {
    const toss = {
      p: anim([[0, [36, 40], 'hold'], [16, [36, 40], 'out'], [38, [36, 30], 'in'], [58, [36, 40], 'hold'], [120, [36, 40]]]),
      r: anim([[0, 0, 'hold'], [16, 0, 'out'], [38, -10, 'in'], [58, 0, 'hold'], [120, 0]]),
      s: anim([[0, [100, 100], 'hold'], [58, [100, 100], 'out'], [62, [106, 94], 'inOut'], [70, [100, 100], 'hold'], [120, [100, 100]]]),
    };
    return [
      sparkle(L, 'brilho', [14, 18], 5, C.gold, 38),
      sparkle(L, 'brilho2', [60, 14], 4, C.gold, 44),
      L('capelo', [
        g('borla', [
          g('pingente', [rc([0, 17], [5, 9], 2), fill(C.gold), stroke(C.goldDeep, 1.2)]),
          g('cordao', [line([0, 0], [0, 13]), stroke(C.gold, 2)]),
        ], { p: [21, -4], a: [0, 0], r: anim([[0, 0], [28, 0, 'out'], [44, 18], [62, -16], [80, 10], [96, -5], [110, 0], [120, 0]]) }),
        g('botao', [el([0, -6], [5, 5]), fill(C.gold)]),
        g('fio', [line([0, -6], [21, -4]), stroke(C.gold, 2)]),
        g('tabuleiro', [sh(polyData([[-29, -6], [0, -18], [29, -6], [0, 6]])), fill(C.teal), stroke(C.tealDeep, 1.6)]),
        g('espessura', [sh(polyData([[-29, -6], [0, 6], [29, -6], [29, -3], [0, 9], [-29, -3]])), fill(C.tealDeep)]),
        g('copa', [sh(pathData([
          { v: [-15, 0], i: [0, 0], o: [0, 0] }, { v: [15, 0], i: [0, 0], o: [0, 7] },
          { v: [12, 14], i: [3, 0], o: [-6, 3] }, { v: [-12, 14], i: [6, 3], o: [-3, 0] }, { v: [-15, 0], i: [0, 7], o: [0, 0] },
        ])), fill(C.tealInk)]),
      ], toss),
    ];
  }),

  // 😅 Preciso de Ajuda — carinha sorrindo sem graça, gota de suor escorrendo
  preciso_de_ajuda: () => composition('preciso_de_ajuda', {}, (ctx, L) => {
    const eye = (x) => g(`olho${x}`, [sh(smoothData([[x - 5, -3], [x, -8], [x + 5, -3]], false)), stroke('#5A3A00', 3)]);
    return [
      L('gota', [g('g', [
        el([-1.2, 1], [2.4, 3.4]), fill(C.white, 80),
        sh(pathData([{ v: [0, -7], i: [0, 0], o: [2, 3] }, { v: [4, 2], i: [0, -2.5], o: [0, 2.5] }, { v: [0, 6], i: [2.2, 0], o: [-2.2, 0] }, { v: [-4, 2], i: [0, 2.5], o: [0, -2.5] }])),
        fill(C.sky), stroke(C.skyDeep, 1.4),
      ], {
        p: anim([[0, [0, 0]], [55, [1, 11], 'hold'], [56, [0, -2], 'out'], [80, [0, 0], 'hold'], [120, [0, 0]]]),
        o: anim([[0, 100, 'hold'], [42, 100, 'linear'], [55, 0, 'hold'], [64, 0, 'linear'], [76, 100, 'hold'], [120, 100]]),
        s: anim([[0, [100, 100], 'hold'], [56, [30, 30], 'back'], [80, [100, 100], 'hold'], [120, [100, 100]]]),
      })], { p: [56, 18] }),
      L('rosto', [
        eye(-9), eye(9),
        g('boca', [sh(pathData([
          { v: [-11, 6], i: [0, 0], o: [0, 0] }, { v: [11, 6], i: [0, 0], o: [0, 7] },
          { v: [0, 17], i: [6, 0], o: [-6, 0] }, { v: [-11, 6], i: [0, 7], o: [0, 0] },
        ])), fill('#7A3E12')]),
        g('lingua', [el([0, 13.5], [9, 4.5]), fill(C.coral)]),
        g('bochecha-e', [el([-16, 6], [7, 4]), fill(C.coral, 45)]),
        g('bochecha-d', [el([16, 6], [7, 4]), fill(C.coral, 45)]),
        g('cara', [el([0, 0], [52, 52]), fill(C.skin), stroke(C.skinDeep, 2)]),
      ], { r: anim([[0, 0], [30, -4], [60, 0], [90, 4], [120, 0]]) }),
    ];
  }),

  // 🧠 Gênio — cérebro pulsando com faíscas de ideia
  genio: () => composition('genio', {}, (ctx, L) => {
    const outline = smoothData(Array.from({ length: 22 }, (_, k) => {
      const a = (k / 22) * Math.PI * 2;
      const r = 1 + 0.07 * Math.cos(a * 7);
      return [Math.cos(a) * 25 * r, Math.sin(a) * 19 * r - 2];
    }));
    const fold = (nm, pts) => g(nm, [sh(smoothData(pts, false)), stroke(C.pinkDeep, 2.2)]);
    const zap = (nm, p, start) => g(nm, [sh(polyData([[0, -5], [-2.5, 0], [1.5, 0], [-1, 5]], false)), stroke(C.gold, 2.2, { join: 1 })], {
      p, o: anim([[0, 0, 'hold'], [start, 100, 'hold'], [start + 14, 0, 'hold'], [120, 0]]),
      s: anim([[0, [60, 60], 'hold'], [start, [60, 60], 'out'], [start + 10, [120, 120], 'hold'], [120, [120, 120]]]),
    });
    return [
      L('faiscas', [zap('z1', [-14, -30], 20), zap('z2', [4, -32], 50), zap('z3', [22, -26], 80)], { p: [36, 36] }),
      L('cerebro', [
        fold('d1', [[-18, -8], [-11, -12], [-5, -6]]),
        fold('d2', [[3, -14], [9, -9], [17, -12]]),
        fold('d3', [[-15, 7], [-8, 2], [-1, 8]]),
        fold('d4', [[6, 1], [12, 7], [19, 3]]),
        fold('d5', [[-3, -3], [1, 2], [-1, 9]]),
        g('tronco', [rc([10, 19], [6, 9], 3), fill(C.pinkDeep)]),
        g('silhueta', [sh(outline), fill(C.pink), stroke(C.pinkDeep, 2.2)]),
      ], { p: [36, 38], s: anim([[0, [100, 100]], [30, [106, 106]], [60, [100, 100]], [90, [106, 106]], [120, [100, 100]]]) }),
    ];
  }),

  // ☕ Descansar pra quê? — xícara de café com vapor subindo
  descansar_pra_que: () => composition('descansar_pra_que', {}, (ctx, L) => {
    const steam = (x, phase) => g(`vapor${x}`, [sh(smoothData([[x, -6], [x + 3, -12], [x - 1, -18], [x + 2, -24]], false)), stroke(C.gray, 2.6)], {
      p: sampled((t) => [Math.sin((t / 60) * Math.PI * 2 + phase) * 1.5, -2 - Math.sin((t / 60) * Math.PI * 2 + phase + 1) * 2.5]),
      o: sampled((t) => 50 + 35 * Math.sin((t / 60) * Math.PI * 2 + phase)),
    });
    return [
      L('vapor', [steam(-8, 0), steam(0, 2.1), steam(8, 4.2)], { p: [34, 36] }),
      L('xicara', [
        g('reflexo', [rc([-9, 6], [3, 12], 1.5), fill(C.white, 45)]),
        g('cafe', [el([0, -4], [30, 7]), fill(C.brown)]),
        g('borda', [el([0, -4], [32, 8]), fill(C.coralDeep)]),
        g('corpo', [sh(pathData([
          { v: [-16, -4], i: [0, 0], o: [0, 0] }, { v: [16, -4], i: [0, 0], o: [0, 12] },
          { v: [8, 15], i: [6, 0], o: [-5, 0] }, { v: [-8, 15], i: [5, 0], o: [-6, 0] }, { v: [-16, -4], i: [0, 12], o: [0, 0] },
        ])), fill(C.coral)]),
        g('alca', [el([17, 4], [12, 13]), stroke(C.coral, 4)]),
        g('pires', [el([0, 17], [46, 9]), fill(C.grayLight), stroke(C.gray, 1.6)]),
      ], { p: [34, 40] }),
    ];
  }),

  // 🌙 Rei da Madrugada — lua crescente com coroa, estrelas piscando
  rei_da_madrugada: () => composition('rei_da_madrugada', {}, (ctx, L) => {
    // contorno da crescente: arco externo (fora do círculo de corte) + arco interno
    const O = [0, 0], R = 23, Cn = [10, -7], r = 19;
    const d = Math.hypot(Cn[0] - O[0], Cn[1] - O[1]);
    const a = (R * R - r * r + d * d) / (2 * d), hgt = Math.sqrt(R * R - a * a);
    const base = Math.atan2(Cn[1], Cn[0]);
    const delta = Math.acos(a / R);
    const p1 = base + delta, p2 = base - delta; // ângulos dos pontos de interseção no círculo externo
    const toDeg = (x) => (x * 180) / Math.PI;
    const outer = arcPoints(O[0], O[1], R, toDeg(p1), toDeg(p2 + 2 * Math.PI), 26);
    const P1 = [Math.cos(p1) * R, Math.sin(p1) * R], P2 = [Math.cos(p2) * R, Math.sin(p2) * R];
    const q1 = Math.atan2(P1[1] - Cn[1], P1[0] - Cn[0]), q2 = Math.atan2(P2[1] - Cn[1], P2[0] - Cn[0]);
    // arco interno de P2 até P1 pelo lado voltado para o centro da lua (dentro do círculo externo)
    const inside = (pts) => { const m = pts[Math.floor(pts.length / 2)]; return Math.hypot(m[0], m[1]) < R; };
    let inner = arcPoints(Cn[0], Cn[1], r, toDeg(q2), toDeg(q2 > q1 ? q1 + 2 * Math.PI : q1), 18);
    if (!inside(inner)) inner = arcPoints(Cn[0], Cn[1], r, toDeg(q2), toDeg(q2 < q1 ? q1 - 2 * Math.PI : q1), 18);
    void hgt;
    const moon = polyData([...outer.slice(0, -1), ...inner.slice(0, -1)]);
    const tip = P2; // ponta de cima
    const twinkle = (nm, p, size, start) => L(nm, [g('s', [star([0, 0], 5, size, size * 0.45), fill(C.violetLight)])], {
      p, s: anim([[0, [100, 100]], [start, [40, 40]], [start + 30, [100, 100]], [120, [100, 100]]]),
      o: anim([[0, 100], [start, 30], [start + 30, 100], [120, 100]]),
    });
    return [
      twinkle('e1', [58, 22], 4.5, 10), twinkle('e2', [54, 46], 3.5, 50), twinkle('e3', [64, 34], 2.5, 80),
      L('lua', [
        g('coroa', [
          sh(polyData([[-6, 0], [-7, -8], [-3, -4], [0, -10], [3, -4], [7, -8], [6, 0]])), fill(C.gold), stroke(C.goldDeep, 1.3),
          g('gema', [el([0, -3.5], [2.6, 2.6]), fill(C.coral)]),
        ], { p: [tip[0] - 2, tip[1] - 1], r: -20 }),
        g('cratera1', [el([-12, 6], [5, 5]), fill(C.goldDeep, 45)]),
        g('cratera2', [el([-6, 15], [3.5, 3.5]), fill(C.goldDeep, 45)]),
        g('crescente', [sh(moon), fill(C.goldLight), stroke(C.goldDeep, 2, { join: 2 })]),
      ], { p: [33, 39], r: anim([[0, 0], [60, -7], [120, 0]]) }),
    ];
  }),

  // 🏃 Maratonista — tênis correndo com linhas de velocidade
  maratonista: () => composition('maratonista', {}, (ctx, L) => {
    const steps = 4, per = 120 / steps;
    const stepAnim = (a, b) => anim(Array.from({ length: steps * 2 + 1 }, (_, k) => [k * (per / 2), k % 2 ? b : a]));
    const speed = (y, len, off) => g(`vel${y}`, [line([0, y], [len, y]), stroke(C.teal, 2.6)], {
      p: anim([[0, [0, 0], 'linear'], [60, [-10, 0], 'hold'], [61, [6, 0], 'linear'], [120, [0, 0]]].map(([t, v, e]) => [t, v, e])),
      o: anim([[0, 90], [55, 0, 'hold'], [62, 0, 'linear'], [90, 90], [120, 90]]),
    });
    return [
      L('velocidade', [speed(-8, 9, 0), speed(0, 13, 0), speed(8, 8, 0)], { p: [9, 40] }),
      L('tenis', [
        g('cadarco1', [line([-4, -9], [1, -6]), stroke(C.white, 2)]),
        g('cadarco2', [line([-8, -10], [-3, -7]), stroke(C.white, 2)]),
        g('cadarco3', [line([0, -7.5], [5, -4]), stroke(C.white, 2)]),
        g('faixa', [sh(smoothData([[-18, 0], [-6, 2], [8, -2]], false)), stroke(C.white, 2.6)]),
        g('biqueira', [sh(pathData([{ v: [12, -1], i: [0, 0], o: [6, 0] }, { v: [24, 4], i: [0, -4], o: [0, 0] }, [24, 7], [12, 7]])), fill(C.coralDeep)]),
        g('cano', [sh(pathData([
          { v: [-22, 7], i: [0, 0], o: [0, 0] }, { v: [-21, -10], i: [0, 3], o: [0, -3] },
          { v: [-13, -14], i: [-4, 0], o: [3, 0] }, { v: [-6, -11], i: [-2, -2], o: [3, 4] },
          { v: [12, -2], i: [-6, -3], o: [6, 2] }, { v: [24, 4], i: [-3, -3], o: [0, 0] }, [24, 7],
        ])), fill(C.coral), stroke(C.coralDeep, 1.6)]),
        g('sola', [rc([1, 9.5], [50, 6], 3), fill(C.white), stroke(C.grayDeep, 1.6)]),
      ], { p: [40, 40], a: [0, 0], s: [108, 108], r: stepAnim(-6, 4) }),
    ];
  }),

  // 💯 Perfeccionista — "100" carimbado, com sublinhado redesenhado
  perfeccionista: () => composition('perfeccionista', {}, (ctx, L) => {
    const underline = (nm, a, b, start) => g(nm, [line(a, b), stroke(C.coral, 3.6), trim(0, anim([[0, 100, 'hold'], [start, 0, 'out'], [start + 14, 100, 'hold'], [120, 100]]))]);
    const stamp = anim([[0, [100, 100], 'hold'], [10, [100, 100], 'back'], [20, [116, 116], 'inOut'], [32, [100, 100], 'hold'], [120, [100, 100]]]);
    return [
      sparkle(L, 'brilho', [62, 16], 5, C.gold, 22),
      L('numero', [g('n', [
        g('um', [sh(polyData([[-26, -9], [-21, -13], [-21, 12]], false)), stroke(C.coral, 5, { join: 1 })]),
        g('zero1', [el([-6, -0.5], [13, 25]), stroke(C.coral, 5)]),
        g('zero2', [el([13, -0.5], [13, 25]), stroke(C.coral, 5)]),
        underline('sub1', [-27, 18], [24, 16], 50), underline('sub2', [-23, 23.5], [20, 21.5], 58),
      ], { sk: -12, sa: 0, s: stamp })], { p: [37, 34] }),
    ];
  }),

  // 🗺️ Explorador — mapa dobrado, rota tracejada andando até o pino
  explorador: () => composition('explorador', {}, (ctx, L) => {
    const pin = anim([[0, [0, 0]], [15, [0, -5], 'in'], [30, [0, 0], 'out'], [45, [0, -5], 'in'], [60, [0, 0], 'hold'], [120, [0, 0]]]);
    return [
      L('pino', [g('p', [
        el([0, -11], [5, 5]), fill(C.white),
        sh(pathData([{ v: [0, -19], i: [-4.5, 0], o: [4.5, 0] }, { v: [7.5, -11], i: [0, -4.5], o: [0, 4] }, { v: [0, 0], i: [3, -2], o: [0, 0] }, { v: [-7.5, -11], i: [0, 4], o: [0, -4.5] }])),
        fill(C.coral), stroke(C.coralDeep, 1.6),
      ], { p: pin }), g('sombra', [el([0, 1], [8, 3]), fill(C.brownDeep, 35)])], { p: [52, 30] }),
      L('rota', [g('r', [
        sh(smoothData([[-20, 13], [-10, 4], [-1, 11], [8, 2], [16, 1]], false)),
        stroke(C.coral, 2.4, { dash: [3, 3, anim([[0, 0, 'linear'], [120, -24]])] }),
      ])], { p: [36, 36] }),
      L('mapa', [
        g('terra1', [sh(smoothData([[-25, -12], [-15, -15], [-11, -6], [-17, 2], [-24, -2]])), fill(C.lime, 75)]),
        g('terra2', [sh(smoothData([[12, 6], [20, 4], [25, 12], [18, 17], [12, 14]])), fill(C.lime, 75)]),
        g('agua', [sh(smoothData([[-4, -15], [6, -13], [5, -5], [-3, -6]])), fill(C.sky, 60)]),
        g('painel1', [sh(polyData([[-27, -16], [-9, -20], [-9, 18], [-27, 22]])), fill('#FFF1C9'), stroke(C.goldDeep, 1.6)]),
        g('painel2', [sh(polyData([[-9, -20], [9, -16], [9, 22], [-9, 18]])), fill('#F2DCA0'), stroke(C.goldDeep, 1.6)]),
        g('painel3', [sh(polyData([[9, -16], [27, -20], [27, 18], [9, 22]])), fill('#FFF1C9'), stroke(C.goldDeep, 1.6)]),
      ], { p: [36, 38] }),
    ];
  }),

  // 🔥 Consistente — chama tremulando com brasas subindo
  consistente: () => composition('consistente', {}, (ctx, L) => {
    const flame = (sx, tipX, bulge) => smoothData([
      [tipX, -28], [8 * sx + bulge, -12], [17 * sx, 4], [14 * sx, 18], [0, 25], [-14 * sx, 18], [-17 * sx, 2], [-9 * sx - bulge, -10], [-4, -14],
    ]);
    const flick = (k) => morph([[0, flame(1, 0, 0)], [30, flame(0.95, 4, 2)], [60, flame(1.02, -3, -1)], [90, flame(0.97, 3, 1)], [120, flame(1, 0, 0)]].map(([t, d]) => [t, d]));
    const ember = (x, start) => g(`brasa${x}`, [el([x, 0], [3, 3]), fill(C.gold)], {
      p: anim([[0, [0, 0], 'hold'], [start, [0, 0], 'out'], [start + 40, [x > 0 ? 3 : -3, -18], 'hold'], [120, [0, -18]]]),
      o: anim([[0, 0, 'hold'], [start, 100, 'linear'], [start + 40, 0, 'hold'], [120, 0]]),
    });
    void flick;
    return [
      L('brasas', [ember(-10, 10), ember(9, 45), ember(2, 80)], { p: [36, 30] }),
      L('chama', [
        g('nucleo', [sh(morph([[0, flame(0.38, 0, 0)], [60, flame(0.36, 1, 0)], [120, flame(0.38, 0, 0)]])), fill(C.goldLight)], { p: [0, 9], s: [100, 55] }),
        g('meio', [sh(morph([[0, flame(0.68, 0, 0)], [40, flame(0.64, -2, 1)], [80, flame(0.7, 2, -1)], [120, flame(0.68, 0, 0)]])), fill(C.gold)], { p: [0, 5], s: [100, 78] }),
        g('fora', [sh(morph([[0, flame(1, 0, 0)], [30, flame(0.95, 4, 2)], [60, flame(1.02, -3, -1)], [90, flame(0.97, 3, 1)], [120, flame(1, 0, 0)]])),
          fill(ORANGE), stroke(C.coralDeep, 2)]),
      ], { p: [36, 63], a: [0, 25], s: anim([[0, [100, 100]], [30, [96, 105]], [60, [102, 97]], [90, [97, 104]], [120, [100, 100]]]) }),
    ];
  }),

  // 💪 Incansável — braço flexionando o bíceps
  incansavel: () => composition('incansavel', {}, (ctx, L) => {
    const arm = (bulge) => pathData([
      { v: [-27, 18], i: [0, 0], o: [12, 1] },                         // ombro (baixo)
      { v: [10, 17], i: [-10, 1], o: [7, 0] },                         // cotovelo (baixo)
      { v: [21, 8], i: [0, 6], o: [0, -6] },                           // cotovelo (fora)
      { v: [21, -11], i: [0, 6], o: [0, -3] },                         // antebraço (fora)
      { v: [25, -21], i: [-1, 4], o: [1, -6] },                        // punho fechado (fora)
      { v: [14, -31], i: [7, 0], o: [-6, 0] },                         // topo do punho
      { v: [5, -22], i: [0, -6], o: [0, 4] },                          // punho (dentro)
      { v: [7, -9], i: [-1, -4], o: [-1, 4] },                         // antebraço (dentro)
      { v: [-9, -5 - bulge], i: [9, -2 - bulge / 2], o: [-8, 0] },     // pico do bíceps
      { v: [-27, 1], i: [6, -5], o: [0, 0] },                          // ombro (cima)
    ]);
    const flex = morph([[0, arm(4)], [30, arm(9), 'back'], [55, arm(4)], [80, arm(9), 'back'], [105, arm(4)], [120, arm(4)]]);
    const ray = (nm, a, b, start) => g(nm, [line(a, b), stroke(C.gold, 2.6), trim(0, anim([[0, 0, 'hold'], [start, 0, 'out'], [start + 8, 100, 'linear'], [start + 22, 100, 'hold'], [start + 23, 0, 'hold'], [120, 0]]))]);
    return [
      L('energia', [ray('r1', [-12, -16], [-15, -23], 24), ray('r2', [-4, -18], [-3, -26], 26), ray('r3', [-19, -11], [-24, -16], 28),
        ray('r4', [-12, -16], [-15, -23], 74), ray('r5', [-4, -18], [-3, -26], 76), ray('r6', [-19, -11], [-24, -16], 78)], { p: [36, 36] }),
      L('braco', [
        g('dedo1', [sh(smoothData([[7, -24], [12, -23], [16, -25]], false)), stroke(C.skinDeep, 1.8)]),
        g('dedo2', [sh(smoothData([[7, -19], [12, -18], [17, -20]], false)), stroke(C.skinDeep, 1.8)]),
        g('dobra', [sh(smoothData([[4, -4], [6, 3], [10, 8]], false)), stroke(C.skinDeep, 1.8)]),
        g('silhueta', [sh(flex), fill(C.skin), stroke(C.skinDeep, 2.2)]),
      ], { p: [38, 38], r: anim([[0, 0], [30, -3], [55, 0], [80, -3], [105, 0], [120, 0]]) }),
    ];
  }),
};

// ── Saída ────────────────────────────────────────────────────────────────────
const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, '..', '..');
const targets = [join(root, 'frontend', 'src', 'assets', 'lottie', 'medals')];
const mobile = process.argv.find((a) => a.startsWith('--mobile='))?.slice(9);
if (mobile) targets.push(join(resolve(mobile), 'assets', 'lottie', 'medals'));

const only = process.argv.find((a) => a.startsWith('--only='))?.slice(7).split(',');
let count = 0;
for (const [code, build] of Object.entries(MEDALS)) {
  if (only && !only.includes(code)) continue;
  const json = JSON.stringify(build());
  for (const dir of targets) {
    if (!existsSync(dir)) mkdirSync(dir, { recursive: true });
    writeFileSync(join(dir, `${code}.json`), json + '\n');
  }
  count++;
}
// Lista de códigos com animação, consumida pelo <app-medal-icon> (fallback: emoji).
if (!only) {
  const codes = Object.keys(MEDALS).sort();
  const ts = [
    '// GERADO por scripts/lottie/medals.mjs — não edite à mão.',
    '/** Conquistas com animação Lottie própria em assets/lottie/medals/<code>.json. */',
    'export const MEDAL_LOTTIE_CODES: ReadonlySet<string> = new Set([',
    ...codes.map((c) => `  '${c}',`),
    ']);',
    '',
  ].join('\n');
  writeFileSync(join(root, 'frontend', 'src', 'app', 'shared', 'components', 'medal-icon', 'medal-codes.ts'), ts);
  if (mobile) {
    const dart = [
      '// GERADO por scripts/lottie/medals.mjs (repo web) — não edite à mão.',
      '/// Conquistas com animação Lottie própria em assets/lottie/medals/<code>.json.',
      'const Set<String> kMedalLottieCodes = {',
      ...codes.map((c) => `  '${c}',`),
      '};',
      '',
    ].join('\n');
    writeFileSync(join(resolve(mobile), 'lib', 'widgets', 'medal_codes.dart'), dart);
  }
}
console.log(`${count} medalhas geradas em: ${targets.join(', ')}`);

export const MEDAL_CODES = Object.keys(MEDALS);
