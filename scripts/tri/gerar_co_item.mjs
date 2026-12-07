#!/usr/bin/env node
/**
 * Gera um novo JSON de prova preenchendo `coItem` = CO_ITEM do INEP (preservando o
 * `questionCode` original), casando as questões com os itens do CSV de microdados
 * (ITENS_PROVA_AAAA.csv) por ÁREA + ORDEM.
 *
 * Uso:
 *   node scripts/tri/gerar_co_item.mjs <prova.json> <itens.csv> <cor> [saida.json]
 *
 * Exemplo:
 *   node scripts/tri/gerar_co_item.mjs docs/enem_2025_d2.json ITENS_PROVA_2025.csv Amarelo docs/enem_2025_d2_coitem.json
 *
 * - <cor>: filtra o caderno pela coluna TX_COR (ex.: "Amarelo"). Use "-" para não filtrar.
 * - Casa por área: as questões de CN (na ordem do JSON) recebem os CO_ITEM de CN do CSV
 *   (ordenados por CO_POSICAO), e assim por diante. Não depende da numeração absoluta.
 * - NÃO sobrescreve o gabarito do seu JSON; apenas AVISA quando diverge do TX_GABARITO do CSV.
 */
import { readFileSync, writeFileSync } from 'node:fs';

const [, , provaPath, csvPath, corArg, saidaArg] = process.argv;
if (!provaPath || !csvPath) {
  console.error('Uso: node scripts/tri/gerar_co_item.mjs <prova.json> <itens.csv> <cor> [saida.json]');
  process.exit(1);
}
const cor = (corArg && corArg !== '-') ? corArg.trim().toLowerCase() : null;
const saidaPath = saidaArg || provaPath.replace(/\.json$/i, '_coitem.json');

// ── CSV: detecta delimitador, indexa colunas pelo nome do cabeçalho ──────────────
function lerCsv(path) {
  // ISO-8859-1 cobre os acentos dos microdados; se vier UTF-8, os campos usados (códigos) não têm acento.
  const raw = readFileSync(path, 'latin1').replace(/^﻿/, '');
  const linhas = raw.split(/\r?\n/).filter(l => l.trim().length > 0);
  const sep = (linhas[0].match(/;/g)?.length ?? 0) >= (linhas[0].match(/,/g)?.length ?? 0) ? ';' : ',';
  const header = linhas[0].split(sep).map(h => h.trim().toUpperCase());
  const idx = name => header.indexOf(name);

  const col = {
    coItem: idx('CO_ITEM'),
    gabarito: idx('TX_GABARITO'),
    area: idx('SG_AREA'),
    posicao: idx('CO_POSICAO'),
    cor: idx('TX_COR'),
    aban: idx('IN_ITEM_ABAN'),
  };
  if (col.coItem < 0 || col.area < 0) {
    console.error('Cabeçalho detectado:', header.join(' | '));
    throw new Error('CSV sem CO_ITEM/SG_AREA. Confira o arquivo (cole o cabeçalho que eu ajusto o script).');
  }

  const rows = linhas.slice(1).map(l => l.split(sep)).map(f => ({
    coItem: f[col.coItem]?.trim(),
    gabarito: col.gabarito >= 0 ? f[col.gabarito]?.trim() : '',
    area: f[col.area]?.trim()?.toUpperCase(),
    posicao: col.posicao >= 0 ? parseInt(f[col.posicao], 10) : 0,
    cor: col.cor >= 0 ? f[col.cor]?.trim()?.toLowerCase() : '',
    aban: col.aban >= 0 ? f[col.aban]?.trim() : '0',
  })).filter(r => r.coItem);

  return { rows, temCor: col.cor >= 0, header };
}

// ── área a partir do subject do JSON ─────────────────────────────────────────────
function areaDoSubject(subject = '') {
  const s = subject.toLowerCase();
  if (s.includes('natureza')) return 'CN';
  if (s.includes('matem')) return 'MT';
  if (s.includes('humana')) return 'CH';
  if (s.includes('linguagens') || s.includes('códigos') || s.includes('codigos')) return 'LC';
  return '?';
}

const prova = JSON.parse(readFileSync(provaPath, 'utf8'));
const { rows, temCor } = lerCsv(csvPath);

// Filtra pela cor do caderno (se a coluna existir e a cor foi informada).
let itens = rows;
if (cor && temCor) {
  itens = itens.filter(r => r.cor === cor);
  if (itens.length === 0) {
    console.error(`Nenhum item com TX_COR="${corArg}". Cores disponíveis:`,
      [...new Set(rows.map(r => r.cor))].join(', '));
    process.exit(1);
  }
}

// Agrupa por área, ordena por CO_POSICAO; remove duplicados de CO_ITEM mantendo a 1ª posição.
const porArea = {};
for (const r of itens.sort((a, b) => a.posicao - b.posicao)) {
  (porArea[r.area] ??= []);
  if (!porArea[r.area].some(x => x.coItem === r.coItem)) porArea[r.area].push(r);
}

// Casa questão→item por área+ordem.
const ponteiro = {};
let trocadas = 0;
const avisosGab = [];
const faltaItem = [];

for (const q of prova.questions ?? []) {
  const area = areaDoSubject(q.subject);
  const lista = porArea[area] ?? [];
  const i = (ponteiro[area] ??= 0);
  const item = lista[i];
  if (!item) {
    faltaItem.push(`${q.questionCode} (área ${area}, ${i + 1}º da área)`);
    continue;
  }
  ponteiro[area] = i + 1;

  // gabarito do JSON (label da alternativa correct) vs TX_GABARITO do CSV
  const gabJson = (q.answers ?? []).find(a => a.correct)?.label;
  if (item.gabarito && gabJson && item.gabarito.toUpperCase() !== gabJson.toUpperCase()) {
    avisosGab.push(`${q.questionCode}→${item.coItem}: CSV=${item.gabarito} JSON=${gabJson}`);
  }
  // Preserva o questionCode original; o CO_ITEM (chave TRI) vai para o campo coItem.
  q.coItem = item.coItem;
  if (item.aban === '1') (q.tags ??= []).push('ITEM_ANULADO');
  trocadas++;
}

writeFileSync(saidaPath, JSON.stringify(prova, null, 2), 'utf8');

// ── Relatório ────────────────────────────────────────────────────────────────────
console.log(`\nArquivo gerado: ${saidaPath}`);
console.log(`Questões com questionCode trocado p/ CO_ITEM: ${trocadas}/${(prova.questions ?? []).length}`);
for (const [area, lista] of Object.entries(porArea)) {
  console.log(`  área ${area}: ${ponteiro[area] ?? 0} usados de ${lista.length} disponíveis no CSV`);
}
if (faltaItem.length) console.log(`\n⚠ Sem item correspondente (${faltaItem.length}):\n  ` + faltaItem.join('\n  '));
if (avisosGab.length) console.log(`\n⚠ Gabarito JSON ≠ CSV (${avisosGab.length}) — confira a cor/ordem do caderno:\n  ` + avisosGab.join('\n  '));
if (!faltaItem.length && !avisosGab.length) console.log('\n✓ Tudo casou e os gabaritos batem com o CSV.');
