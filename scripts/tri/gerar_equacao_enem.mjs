#!/usr/bin/env node
/**
 * Gera os coeficientes de EQUALIZAÇÃO (slope/intercept por área) da nota TRI de um caderno do ENEM,
 * a partir dos microdados do INEP. Roda OFFLINE (o backend nunca processa o arquivo de ~2 GB) e
 * emite um CSV pequeno que é importado em POST /api/admin/tri/equating.
 *
 * Método (spec de cálculo do ENEM, §3–§4):
 *   1. Dos ITENS_PROVA lê, por CO_PROVA (caderno), os parâmetros a,b,c e o gabarito de cada item.
 *   2. Do RESULTADOS (streaming), para uma amostra de participantes PRESENTES com NU_NOTA:
 *        - vetor de acertos u[i] (branco = erro; item anulado = ignorado),
 *        - proficiência θ por EAP (D = 1.0, 41 nós em [-4,4], priori N(0,1)),
 *        - nota_bruta = 500 + 100·θ (métrica interna).
 *   3. Regride a nota oficial sobre a bruta: nota_oficial ≈ slope·nota_bruta + intercept (mín. quadrados).
 *   4. Escreve area;slope;intercept;r;rmse;n.
 *
 * Uso:
 *   node scripts/tri/gerar_equacao_enem.mjs <itens.csv> <resultados.csv> [saida.csv] \
 *        [--coprova CN=1484,CH=1448,LC=1460,MT=1472] [--amostra 20000] [--fonte "ENEM 2025 AMARELO"]
 *
 * Sem --coprova, o script escolhe automaticamente o caderno DOMINANTE (mais frequente) de cada área.
 * O CSV de saída é importado escolhendo a prova (examId) correspondente na tela de admin.
 *
 * D = 1.0 (métrica dos NU_PARAM publicados do INEP) — a MESMA constante usada na correção do backend
 * (SyntheticTriParams.D / TriScorer). Ver validação empírica no comentário da constante D abaixo.
 */
import { readFileSync, createReadStream, writeFileSync } from 'node:fs';
import { createInterface } from 'node:readline';

// D = 1.0: os NU_PARAM publicados nos microdados do INEP estão nesta métrica (validado contra a nota
// oficial: r(D=1.0) ≈ 0,998 vs r(D=1.7) ≈ 0,982). É a MESMA constante usada na correção do backend.
const D = 1.0;
const AREAS = ['CN', 'CH', 'LC', 'MT'];

// ── args ─────────────────────────────────────────────────────────────────────
const args = process.argv.slice(2);
const positional = args.filter(a => !a.startsWith('--'));
const opt = (name, def) => {
  const i = args.indexOf('--' + name);
  return i >= 0 && args[i + 1] ? args[i + 1] : def;
};
const [itensPath, resultadosPath, saidaArg] = positional;
if (!itensPath || !resultadosPath) {
  console.error('Uso: node scripts/tri/gerar_equacao_enem.mjs <itens.csv> <resultados.csv> [saida.csv] ' +
    '[--coprova CN=..,CH=..,LC=..,MT=..] [--amostra 20000] [--fonte "ENEM 2025 AMARELO"]');
  process.exit(1);
}
const saidaPath = saidaArg && !saidaArg.startsWith('--') ? saidaArg : 'equacao_enem.csv';
const amostraMax = parseInt(opt('amostra', '20000'), 10);
const fonte = opt('fonte', '');
const coprovaOverride = {};
for (const pair of (opt('coprova', '') || '').split(',').filter(Boolean)) {
  const [a, c] = pair.split('=');
  if (a && c) coprovaOverride[a.trim().toUpperCase()] = c.trim();
}

// ── CSV util ──────────────────────────────────────────────────────────────────
function splitLine(line, sep) { return line.split(sep); }
function detectSep(header) { return header.includes(';') ? ';' : ','; }
function num(v) {
  if (v == null || v === '') return null;
  const n = Number(String(v).trim().replace(',', '.'));
  return Number.isFinite(n) ? n : null;
}

// ── 1) ITENS_PROVA: params a,b,c + gabarito por CO_PROVA, ordenados por CO_POSICAO ─────────────
function lerItens(path) {
  const raw = readFileSync(path, 'latin1').replace(/^﻿/, '');
  const lines = raw.split(/\r?\n/).filter(l => l.trim() !== '');
  const sep = detectSep(lines[0]);
  const head = splitLine(lines[0], sep).map(h => h.trim().toUpperCase());
  const idx = (name) => head.indexOf(name);
  const iProva = idx('CO_PROVA'), iPos = idx('CO_POSICAO'), iArea = idx('SG_AREA');
  const iGab = idx('TX_GABARITO'), iA = idx('NU_PARAM_A'), iB = idx('NU_PARAM_B'), iC = idx('NU_PARAM_C');
  const iAban = idx('IN_ITEM_ABAN'), iLingua = idx('TP_LINGUA');
  if (iProva < 0 || iPos < 0 || iGab < 0) {
    throw new Error('ITENS_PROVA sem CO_PROVA/CO_POSICAO/TX_GABARITO no cabeçalho');
  }
  // cadernos[coProva] = { area, itens: [{pos,a,b,c,gab,anulado,lingua}] }
  // Em LC, as posições 1–5 aparecem 2× (inglês lingua='0' e espanhol lingua='1'); as comuns têm lingua=''.
  const cadernos = {};
  for (let i = 1; i < lines.length; i++) {
    const f = splitLine(lines[i], sep);
    const coProva = (f[iProva] || '').trim();
    if (!coProva) continue;
    const gab = (f[iGab] || '').trim().toUpperCase();
    const anulado = (iAban >= 0 && (f[iAban] || '').trim() === '1') || gab === 'X' || gab === '9' || gab === '.';
    (cadernos[coProva] ??= { area: (f[iArea] || '').trim().toUpperCase(), itens: [] }).itens.push({
      pos: parseInt((f[iPos] || '0').trim(), 10),
      a: num(f[iA]), b: num(f[iB]), c: num(f[iC]),
      gab, anulado,
      lingua: iLingua >= 0 ? (f[iLingua] || '').trim() : '',
    });
  }
  return cadernos;
}

/**
 * Vetor de 45 itens do caderno para a língua do participante (spec §1.3): mantém os itens comuns
 * (lingua vazia) + os 5 de língua estrangeira do idioma escolhido (LC), ordenados por posição.
 * Áreas sem língua (CN/CH/MT) retornam os 45 itens (todos com lingua vazia).
 */
function itensParaLingua(cad, tpLingua) {
  return cad.itens
    .filter(it => it.lingua === '' || it.lingua === tpLingua)
    .sort((x, y) => x.pos - y.pos);
}

// ── 3PL + EAP (D=1.0) ────────────────────────────────────────────────────────
const GRID = Array.from({ length: 41 }, (_, k) => -4 + (8 * k) / 40);
const PRIOR = GRID.map(t => Math.exp(-(t * t) / 2)); // N(0,1) não normalizada (constante cancela)

function prob3pl(theta, a, b, c) {
  let z = -D * a * (theta - b);
  z = Math.max(-35, Math.min(35, z));
  return c + (1 - c) / (1 + Math.exp(z));
}

/** θ por EAP a partir do vetor de acertos u (null = item ignorado/anulado). */
function eapTheta(u, params) {
  const logL = new Array(GRID.length).fill(0);
  for (let i = 0; i < params.length; i++) {
    const it = params[i];
    if (u[i] == null || it.anulado || it.a == null || it.b == null || it.c == null || it.a <= 0) continue;
    for (let k = 0; k < GRID.length; k++) {
      let p = prob3pl(GRID[k], it.a, it.b, it.c);
      p = Math.max(1e-9, Math.min(1 - 1e-9, p));
      logL[k] += u[i] * Math.log(p) + (1 - u[i]) * Math.log(1 - p);
    }
  }
  let mx = -Infinity;
  for (const v of logL) if (v > mx) mx = v;
  let num = 0, den = 0;
  for (let k = 0; k < GRID.length; k++) {
    const w = Math.exp(logL[k] - mx) * PRIOR[k];
    num += GRID[k] * w;
    den += w;
  }
  return den > 0 ? num / den : 0;
}

// ── regressão linear simples (mín. quadrados) + r + rmse ──────────────────────
function regressao(xs, ys) {
  const n = xs.length;
  let sx = 0, sy = 0, sxx = 0, sxy = 0, syy = 0;
  for (let i = 0; i < n; i++) { sx += xs[i]; sy += ys[i]; sxx += xs[i] * xs[i]; sxy += xs[i] * ys[i]; syy += ys[i] * ys[i]; }
  const slope = (n * sxy - sx * sy) / (n * sxx - sx * sx);
  const intercept = (sy - slope * sx) / n;
  const r = (n * sxy - sx * sy) / Math.sqrt((n * sxx - sx * sx) * (n * syy - sy * sy));
  let se = 0;
  for (let i = 0; i < n; i++) { const e = ys[i] - (slope * xs[i] + intercept); se += e * e; }
  const rmse = Math.sqrt(se / n);
  return { slope, intercept, r, rmse, n };
}

// ── colunas do RESULTADOS por nome (robusto à ordem) ──────────────────────────
function colsResultados(header, sep) {
  const head = splitLine(header, sep).map(h => h.trim().toUpperCase());
  const c = (name) => head.indexOf(name);
  const per = {};
  for (const a of AREAS) {
    per[a] = {
      presenca: c('TP_PRESENCA_' + a),
      coProva: c('CO_PROVA_' + a),
      nota: c('NU_NOTA_' + a),
      resp: c('TX_RESPOSTAS_' + a),
      gab: c('TX_GABARITO_' + a),
    };
  }
  return { per, lingua: c('TP_LINGUA') };
}

// stream do RESULTADOS chamando cb(area, coProva, nota, resp, gab, tpLingua) por participante presente.
// shouldStop() (opcional) é checado a cada linha — retorna true para encerrar a leitura antecipadamente.
async function streamResultados(path, onRow, shouldStop) {
  const rl = createInterface({ input: createReadStream(path, { encoding: 'latin1' }), crlfDelay: Infinity });
  let cols = null, sep = ';', lines = 0;
  for await (const line of rl) {
    if (!line) continue;
    if (!cols) { sep = detectSep(line); cols = colsResultados(line, sep); continue; }
    if (shouldStop && (++lines & 0x3FFF) === 0 && shouldStop()) { rl.close(); break; }
    const f = splitLine(line, sep);
    if (f.length < 42) continue; // linha truncada (spec §1.1)
    const tpLingua = cols.lingua >= 0 ? (f[cols.lingua] || '').trim() : '0';
    for (const area of AREAS) {
      const cc = cols.per[area];
      if (cc.presenca < 0 || (f[cc.presenca] || '').trim() !== '1') continue;
      const coProva = (f[cc.coProva] || '').trim();
      const nota = num(f[cc.nota]);
      const resp = (f[cc.resp] || '').trim().toUpperCase();
      if (!coProva || nota == null || resp.length < 45) continue;
      onRow(area, coProva, nota, resp, (f[cc.gab] || '').trim().toUpperCase(), tpLingua);
    }
  }
}

// ── main ──────────────────────────────────────────────────────────────────────
const cadernos = lerItens(itensPath);
console.error(`ITENS: ${Object.keys(cadernos).length} cadernos (CO_PROVA) lidos.`);

// Passo 1: escolher CO_PROVA por área (override ou dominante entre os presentes).
const coProvaAlvo = { ...coprovaOverride };
if (AREAS.some(a => !coProvaAlvo[a])) {
  console.error('Passo 1/2: detectando caderno dominante por área (streaming)…');
  const contagem = {}; // area -> {coProva -> n}
  await streamResultados(resultadosPath, (area, coProva) => {
    if (coProvaAlvo[area]) return;
    ((contagem[area] ??= {})[coProva] ??= 0, contagem[area][coProva]++);
  });
  for (const a of AREAS) {
    if (coProvaAlvo[a]) continue;
    const m = contagem[a] || {};
    coProvaAlvo[a] = Object.entries(m).sort((x, y) => y[1] - x[1])[0]?.[0];
  }
}
console.error('Cadernos alvo por área:', coProvaAlvo);

// Passo 2: amostrar e acumular (nota_bruta, nota_oficial) do caderno alvo de cada área.
console.error(`Passo 2/2: calculando θ/nota bruta (amostra ${amostraMax} por área)…`);
const dados = {}; // area -> {xs:[], ys:[]}
for (const a of AREAS) dados[a] = { xs: [], ys: [] };
// para antecipadamente quando todas as áreas com caderno alvo já atingiram a amostra.
const areasAlvo = AREAS.filter(a => coProvaAlvo[a] && cadernos[coProvaAlvo[a]]);
const cheio = () => areasAlvo.every(a => dados[a].xs.length >= amostraMax);
await streamResultados(resultadosPath, (area, coProva, nota, resp, gabRaw, tpLingua) => {
  if (coProva !== coProvaAlvo[area]) return;
  if (dados[area].xs.length >= amostraMax) return;
  const cad = cadernos[coProva];
  if (!cad) return;
  const par = itensParaLingua(cad, tpLingua); // 45 itens (LC: bloco da língua escolhida)
  if (par.length < 45) return;
  const u = par.map((it, i) => it.anulado ? null : (resp[i] === it.gab ? 1 : 0)); // branco '.'/'*' → 0
  const theta = eapTheta(u, par);
  dados[area].xs.push(500 + 100 * theta);
  dados[area].ys.push(nota);
}, cheio);

// ── saída ─────────────────────────────────────────────────────────────────────
const linhas = ['area;slope;intercept;r;rmse;n'];
for (const a of AREAS) {
  const { xs, ys } = dados[a];
  if (xs.length < 100) {
    console.error(`AVISO: área ${a} com amostra insuficiente (${xs.length}) — pulando.`);
    continue;
  }
  const { slope, intercept, r, rmse, n } = regressao(xs, ys);
  linhas.push([a, slope.toFixed(4), intercept.toFixed(4), r.toFixed(4), rmse.toFixed(2), n].join(';'));
  console.error(`${a}: slope=${slope.toFixed(4)} intercept=${intercept.toFixed(2)} r=${r.toFixed(4)} rmse=${rmse.toFixed(1)} n=${n}`);
}
// O CSV só tem cabeçalho + linhas de dados (nada de comentário — quebraria o parser do import).
// A "fonte" no import é derivada do NOME do arquivo; nomeie a saída de forma descritiva (ex.: eq_2024_azul.csv).
writeFileSync(saidaPath, linhas.join('\n') + '\n', 'utf8');
console.error(`\nOK → ${saidaPath}${fonte ? `  (fonte: ${fonte})` : ''}`);
console.error('Importe em: Admin → Provas → Revisar prova → card "Equalização TRI".');
