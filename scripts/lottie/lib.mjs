// Mini-DSL para escrever animações Lottie (bodymovin 5.7) à mão, em código.
//
// As animações da plataforma são autorais (sem libs/licenças de terceiros). Em vez de
// editar JSON cru, cada ícone é descrito com estas primitivas e gerado por
// `node scripts/lottie/medals.mjs`. Para ajustar uma medalha, edite a definição e
// rode o gerador de novo — o JSON em assets/ é artefato derivado.

// ── Cores ────────────────────────────────────────────────────────────────────
/** '#RRGGBB' → [r, g, b, 1] (0–1), formato de cor do Lottie. */
export function hex(h, a = 1) {
  const n = parseInt(h.replace('#', ''), 16);
  return [((n >> 16) & 255) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255, a].map(round);
}

export const C = {
  white: '#FFFFFF', cream: '#FFF6E0', ink: '#062421',
  gold: '#FFC53D', goldDeep: '#E0A013', goldLight: '#FFE08A',
  bronze: '#D98A4A', bronzeDeep: '#A65A26', bronzeLight: '#F2B27A',
  teal: '#0FB7A6', tealDeep: '#0A8C7E', tealInk: '#063A35', tealLight: '#7FE3D7',
  lime: '#B7F23D', limeDeep: '#8AD019',
  coral: '#FF6B5E', coralDeep: '#E24B3E', coralLight: '#FFA79F',
  violet: '#8B7CF6', violetDeep: '#6A5AE0', violetLight: '#C9C0FF',
  sky: '#4FB3F6', skyDeep: '#2A86D8', skyLight: '#BDE5FF',
  pink: '#FF9EC0', pinkDeep: '#E2689A', pinkLight: '#FFD3E3',
  brown: '#8B5A3C', brownDeep: '#5E3A24', brownLight: '#C99572',
  gray: '#9AA3A8', grayDeep: '#6B757B', grayLight: '#DCE2E5',
  skin: '#FFC93C', skinDeep: '#E8A317',
};

// ── Números ──────────────────────────────────────────────────────────────────
export const round = (v) => Math.round(v * 1000) / 1000;
const r3 = (v) => (Array.isArray(v) ? v.map(r3) : typeof v === 'number' ? round(v) : v);

// ── Easing (cubic-bezier) ────────────────────────────────────────────────────
export const EASE = {
  inOut: [0.42, 0, 0.58, 1],
  out: [0.2, 0.8, 0.4, 1],
  in: [0.5, 0, 0.8, 0.2],
  back: [0.34, 1.56, 0.64, 1],
  linear: [0.25, 0.25, 0.75, 0.75],
};

/**
 * Propriedade animada. `keys` = [[t, valor, ease?], ...]; o ease vale do keyframe até o
 * próximo. `ease: 'hold'` segura o valor (salto). Valor escalar ou array.
 */
export function anim(keys) {
  const k = keys.map(([t, v, ease = 'inOut'], idx) => {
    const s = Array.isArray(v) ? v : [v];
    if (idx === keys.length - 1) return { t, s: r3(s) };
    if (ease === 'hold') return { t, s: r3(s), h: 1 };
    const [x1, y1, x2, y2] = typeof ease === 'string' ? EASE[ease] : ease;
    return { t, s: r3(s), o: { x: [x1], y: [y1] }, i: { x: [x2], y: [y2] } };
  });
  return { a: 1, k };
}

/** Valor estático ou já animado (aceita o retorno de anim()). */
export function val(v) {
  if (v && typeof v === 'object' && !Array.isArray(v) && 'a' in v) return v;
  return { a: 0, k: r3(v) };
}

/** Atalho: oscilação de ida e volta (a → b → a) em `dur` frames, repetida `times` vezes. */
export function pingPong(a, b, dur, { start = 0, times = 1, ease = 'inOut' } = {}) {
  const keys = [];
  const half = dur / 2;
  for (let n = 0; n < times; n++) {
    const t0 = start + n * dur;
    keys.push([t0, a, ease], [t0 + half, b, ease]);
  }
  keys.push([start + times * dur, a]);
  return anim(keys);
}

// ── Caminhos ─────────────────────────────────────────────────────────────────
/** Caminho com tangentes explícitas: pts = [[x,y]] ou {v:[x,y], i:[dx,dy], o:[dx,dy]}. */
export function pathData(pts, closed = true) {
  const v = [], i = [], o = [];
  for (const p of pts) {
    if (Array.isArray(p)) { v.push(p); i.push([0, 0]); o.push([0, 0]); }
    else { v.push(p.v); i.push(p.i ?? [0, 0]); o.push(p.o ?? [0, 0]); }
  }
  return { c: closed, v: r3(v), i: r3(i), o: r3(o) };
}

const KAPPA = 0.5523;
/** Círculo/elipse como caminho (útil para máscaras e morphs). */
export function circleData(cx, cy, r, ry = r) {
  const kx = r * KAPPA, ky = ry * KAPPA;
  return pathData([
    { v: [cx, cy - ry], i: [-kx, 0], o: [kx, 0] },
    { v: [cx + r, cy], i: [0, -ky], o: [0, ky] },
    { v: [cx, cy + ry], i: [kx, 0], o: [-kx, 0] },
    { v: [cx - r, cy], i: [0, ky], o: [0, -ky] },
  ]);
}

/** Polígono de segmentos retos. */
export const polyData = (pts, closed = true) => pathData(pts, closed);

/** Caminho suave (Catmull-Rom → Bézier) passando pelos pontos. */
export function smoothData(pts, closed = true, tension = 1) {
  const n = pts.length;
  const get = (k) => (closed ? pts[(k + n) % n] : pts[Math.max(0, Math.min(n - 1, k))]);
  const out = pts.map((p, k) => {
    const a = get(k - 1), b = get(k + 1);
    const tx = ((b[0] - a[0]) / 6) * tension, ty = ((b[1] - a[1]) / 6) * tension;
    const ends = !closed && (k === 0 || k === n - 1);
    return { v: p, i: ends ? [0, 0] : [-tx, -ty], o: ends ? [0, 0] : [tx, ty] };
  });
  return pathData(out, closed);
}

/** Pontos ao longo de um arco (graus; 0° = direita, sentido horário na tela). */
export function arcPoints(cx, cy, r, a0, a1, n = 12, ry = r) {
  const pts = [];
  for (let k = 0; k <= n; k++) {
    const a = ((a0 + ((a1 - a0) * k) / n) * Math.PI) / 180;
    pts.push([cx + Math.cos(a) * r, cy + Math.sin(a) * ry]);
  }
  return pts;
}

/** Shape de caminho; `data` estático ou anim([[t, pathData], ...]). */
export function sh(data) {
  if (data && data.a === 1) return { ty: 'sh', d: 1, ks: data };
  return { ty: 'sh', d: 1, ks: { a: 0, k: data } };
}

/** Keyframes de caminho (morph). keys = [[t, pathData, ease?], ...]. */
export function morph(keys) {
  return {
    a: 1,
    k: keys.map(([t, d, ease = 'inOut'], idx) => {
      if (idx === keys.length - 1) return { t, s: [d] };
      if (ease === 'hold') return { t, s: [d], h: 1 };
      const [x1, y1, x2, y2] = typeof ease === 'string' ? EASE[ease] : ease;
      if (x1 === undefined) throw new Error(`ease desconhecido: ${ease}`);
      // keyframes de forma usam tangentes escalares (formato do bodymovin); o parser do
      // lottie Flutter rejeita a forma em array, que o lottie-web aceitaria.
      return { t, s: [d], o: { x: x1, y: y1 }, i: { x: x2, y: y2 } };
    }),
  };
}

// ── Primitivas de forma ──────────────────────────────────────────────────────
export const el = (p, s) => ({ ty: 'el', d: 1, p: val(p), s: val(s) });
export const rc = (p, s, r = 0) => ({ ty: 'rc', d: 1, p: val(p), s: val(s), r: val(r) });
/** Estrela (sy:1) ou polígono regular (sy:2). */
export function star(p, points, or, ir = or / 2, rot = 0, polygon = false) {
  const s = { ty: 'sr', sy: polygon ? 2 : 1, d: 1, pt: val(points), p: val(p), r: val(rot), or: val(or), os: val(0) };
  if (!polygon) { s.ir = val(ir); s.is = val(0); }
  return s;
}

export const fill = (color, o = 100) => ({ ty: 'fl', c: val(typeof color === 'string' ? hex(color) : color), o: val(o), r: 1 });
export function stroke(color, w, { o = 100, cap = 2, join = 2, dash } = {}) {
  const s = { ty: 'st', c: val(typeof color === 'string' ? hex(color) : color), o: val(o), w: val(w), lc: cap, lj: join, ml: 4 };
  if (dash) s.d = [{ n: 'd', nm: 'dash', v: val(dash[0]) }, { n: 'g', nm: 'gap', v: val(dash[1]) }, { n: 'o', nm: 'offset', v: val(dash[2] ?? 0) }];
  return s;
}
/** Trim path (desenhar o traço progressivamente). Valores em %. */
export const trim = (s, e, o = 0) => ({ ty: 'tm', s: val(s), e: val(e), o: val(o), m: 1 });
/** Gradiente linear entre dois pontos; stops = [[pos 0–1, '#hex'], ...]. */
export function gradient(start, end, stops, o = 100) {
  const k = stops.flatMap(([pos, c]) => [pos, ...hex(c).slice(0, 3)]);
  return { ty: 'gf', o: val(o), r: 1, t: 1, s: val(start), e: val(end), g: { p: stops.length, k: val(k) } };
}

/** Transform de grupo/camada. */
export function tr({ p = [0, 0], a = [0, 0], s = [100, 100], r = 0, o = 100, sk = 0, sa = 0 } = {}) {
  return { ty: 'tr', p: val(p), a: val(a), s: val(s), r: val(r), o: val(o), sk: val(sk), sa: val(sa) };
}

/** Grupo: itens (formas + fill/stroke + modificadores) e transform opcional. */
export function g(nm, items, transform = {}) {
  return { ty: 'gr', nm, it: [...items, tr(transform)] };
}

// ── Camadas e composição ─────────────────────────────────────────────────────
/**
 * Camada de forma. Coordenadas das formas são relativas à âncora `a` posicionada em `p`
 * (padrão: centro do canvas, então desenhe em torno de [0,0]).
 */
export function layer(nm, shapes, { p, a = [0, 0], s = [100, 100], r = 0, o = 100, mask, parent } = {}, ctx) {
  const L = {
    ddd: 0, ind: 0, ty: 4, nm, sr: 1,
    ks: { o: val(o), r: val(r), p: val(p ?? [ctx.w / 2, ctx.h / 2, 0]), a: val(a.length === 2 ? [...a, 0] : a), s: val(s.length === 2 ? [...s, 100] : s) },
    ao: 0, shapes, ip: 0, op: ctx.op, st: 0, bm: 0,
  };
  if (parent) L.parentName = parent;
  if (mask) {
    L.hasMask = true;
    L.masksProperties = [{ inv: false, mode: 'a', pt: val(mask), o: val(100), x: val(0), nm: 'mask' }];
  }
  // posição/âncora/escala de camada são 3D: completa o 3º componente (estático e keyframes)
  for (const key of ['p', 'a', 's']) {
    const z = key === 's' ? 100 : 0;
    const prop = L.ks[key];
    if (prop.a === 0) { if (prop.k.length === 2) prop.k = [...prop.k, z]; }
    else prop.k.forEach((kf) => { if (kf.s.length === 2) kf.s = [...kf.s, z]; });
  }
  return L;
}

/**
 * Monta a animação. `build(ctx)` devolve as camadas DE CIMA PARA BAIXO (a primeira é a
 * que fica na frente), como na timeline do After Effects.
 */
export function composition(nm, { w = 72, h = 72, op = 120, fr = 60 } = {}, build) {
  const ctx = { w, h, op, fr, cx: w / 2, cy: h / 2 };
  const L = (name, shapes, opts) => layer(name, shapes, opts, ctx);
  const layers = build(ctx, L);
  layers.forEach((l, idx) => { l.ind = idx + 1; });
  for (const l of layers) {
    if (!l.parentName) continue;
    const parent = layers.find((x) => x.nm === l.parentName);
    if (!parent) throw new Error(`${nm}: camada pai '${l.parentName}' não existe`);
    l.parent = parent.ind;
    delete l.parentName;
  }
  return { v: '5.7.4', fr, ip: 0, op, w, h, nm, ddd: 0, assets: [], layers };
}
