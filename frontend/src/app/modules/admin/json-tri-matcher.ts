/**
 * Cruzamento prova JSON × microdados (ITENS_PROVA_AAAA.csv): grava o `CO_ITEM` do INEP no campo
 * `coItem` de cada questão, preservando o `questionCode` original.
 *
 * Estratégia robusta (o CSV traz TODAS as aplicações/cores/acessibilidade do ano): agrupa por
 * `CO_PROVA` (= um caderno único) e escolhe automaticamente o caderno cujos GABARITOS casam com
 * os do JSON, posição a posição (com `TP_LINGUA` para o desdobramento Inglês/Espanhol e um
 * deslocamento de posição para cobrir Dia 1 vs Dia 2). Não depende de cor nem de aplicação.
 */

export interface CsvItem {
  coItem: string;
  gabarito: string;
  area: string;
  posicao: number;
  cor: string;
  aban: string;
  coProva: string;
  lingua: string; // TP_LINGUA: '0' Espanhol, '1' Inglês, '' não-idioma
}

export interface ParsedCsv {
  rows: CsvItem[];
  hasColorColumn: boolean;
  header: string[];
  colors: string[];
}

export interface MatchReport {
  fileName: string;
  total: number;
  replaced: number;
  chosenProva: string | null;
  detectedColor: string | null;
  gabaritoScore: number;   // gabaritos do caderno escolhido que batem com o JSON
  missing: string[];
  gabaritoMismatch: string[];
}

/** Parser do CSV de itens (string já decodificada). Casa colunas pelo cabeçalho. */
export function parseItensCsv(text: string): ParsedCsv {
  const lines = text.replace(/^﻿/, '').split(/\r?\n/).filter(l => l.trim().length > 0);
  if (lines.length === 0) {
    return { rows: [], hasColorColumn: false, header: [], colors: [] };
  }
  const sep = (lines[0].match(/;/g)?.length ?? 0) >= (lines[0].match(/,/g)?.length ?? 0) ? ';' : ',';
  const header = lines[0].split(sep).map(h => h.trim().toUpperCase());
  const idx = (name: string) => header.indexOf(name);

  const col = {
    coItem: idx('CO_ITEM'),
    gabarito: idx('TX_GABARITO'),
    area: idx('SG_AREA'),
    posicao: idx('CO_POSICAO'),
    cor: idx('TX_COR'),
    aban: idx('IN_ITEM_ABAN'),
    coProva: idx('CO_PROVA'),
    lingua: idx('TP_LINGUA'),
  };
  if (col.coItem < 0 || col.posicao < 0 || col.coProva < 0) {
    throw new Error('CSV sem CO_ITEM/CO_POSICAO/CO_PROVA. Cabeçalho: ' + header.join(' | '));
  }

  const rows: CsvItem[] = lines.slice(1).map(l => l.split(sep)).map(f => ({
    coItem: (f[col.coItem] ?? '').trim(),
    gabarito: col.gabarito >= 0 ? (f[col.gabarito] ?? '').trim().toUpperCase() : '',
    area: col.area >= 0 ? (f[col.area] ?? '').trim().toUpperCase() : '',
    posicao: parseInt(f[col.posicao], 10) || 0,
    cor: col.cor >= 0 ? (f[col.cor] ?? '').trim() : '',
    aban: col.aban >= 0 ? (f[col.aban] ?? '').trim() : '0',
    coProva: (f[col.coProva] ?? '').trim(),
    lingua: col.lingua >= 0 ? (f[col.lingua] ?? '').trim() : '',
  })).filter(r => r.coItem && r.coProva);

  const colors = [...new Set(rows.map(r => r.cor).filter(c => c))];
  return { rows, hasColorColumn: col.cor >= 0, header, colors };
}

/** Área (SG_AREA) a partir do subject do JSON — usado só para relatório informativo. */
export function areaFromSubject(subject = ''): string {
  const s = subject.toLowerCase();
  if (s.includes('natureza')) return 'CN';
  if (s.includes('matem')) return 'MT';
  if (s.includes('humana')) return 'CH';
  if (s.includes('linguagens') || s.includes('código') || s.includes('codigo')) return 'LC';
  return '?';
}

/** Detecta a cor do caderno no nome da prova (apenas informativo). */
export function detectColor(examName = ''): string | null {
  const cores = ['Amarelo', 'Amarela', 'Azul', 'Branco', 'Branca', 'Rosa', 'Cinza', 'Verde', 'Laranja', 'Roxa'];
  const s = examName.toLowerCase();
  return cores.find(c => s.includes(c.toLowerCase())) ?? null;
}

/** Extrai posição e língua de uma questão a partir do questionCode/optionText. */
export function parsePosLang(code = '', optionText = ''): { pos: number; lang: 'ING' | 'ESP' | null } {
  const m = code.match(/(\d+)(?:[_-]?(ING|ESP|INGLES|ESPANHOL|EN|ES))?\s*$/i);
  const pos = m ? parseInt(m[1], 10) : NaN;
  const suffix = (m && m[2] ? m[2] : '').toUpperCase();
  const ot = (optionText || '').toLowerCase();
  let lang: 'ING' | 'ESP' | null = null;
  if (suffix.startsWith('ING') || suffix === 'EN' || ot.includes('ingl')) lang = 'ING';
  else if (suffix.startsWith('ESP') || suffix === 'ES' || ot.includes('espan')) lang = 'ESP';
  return { pos, lang };
}

/** TP_LINGUA da questão conforme o mapeamento (normal: Inglês=1, Espanhol=0). */
function langTp(lang: 'ING' | 'ESP' | null, swap: boolean): string {
  if (lang === null) return '';
  const ing = swap ? '0' : '1';
  const esp = swap ? '1' : '0';
  return lang === 'ING' ? ing : esp;
}

interface Booklet { color: string; byKey: Map<string, CsvItem>; }
interface QItem { q: any; pos: number; lang: 'ING' | 'ESP' | null; gab: string; area: string; }

/**
 * Preenche o `coItem` de cada questão da prova (mutando o objeto) com o CO_ITEM do INEP,
 * mantendo o `questionCode` original intacto.
 *
 * <p><b>Casamento por área.</b> No microdados, cada ÁREA costuma ser um `CO_PROVA` distinto
 * (ex.: 2023 — Linguagens em um caderno com CO_POSICAO 1–45, Ciências Humanas em outro com 46–90).
 * Por isso o casamento é feito por grupo de área (via `SG_AREA` ↔ `subject`): para cada grupo,
 * escolhe-se o caderno cujos gabaritos mais casam, independentemente dos outros grupos. Assim uma
 * prova de 2 áreas usa 2 cadernos, e casos antigos (um caderno com todas as áreas) seguem funcionando
 * — todos os grupos apontam para o mesmo `CO_PROVA`.</p>
 */
export function matchProva(prova: any, parsed: ParsedCsv, fileName = ''): MatchReport {
  // Agrupa o CSV por CO_PROVA → mapa (posição|língua) → item.
  const booklets = new Map<string, Booklet>();
  for (const r of parsed.rows) {
    let b = booklets.get(r.coProva);
    if (!b) { b = { color: r.cor, byKey: new Map() }; booklets.set(r.coProva, b); }
    b.byKey.set(`${r.posicao}|${r.lingua}`, r);
  }

  const questions: QItem[] = (prova.questions ?? []).map((q: any) => {
    const { pos, lang } = parsePosLang(q.questionCode, q.optionText);
    return {
      q, pos, lang,
      gab: ((q.answers ?? []).find((a: any) => a.correct)?.label ?? '').toUpperCase(),
      area: areaFromSubject(q.subject),
    };
  });

  // Agrupa as questões por área.
  const groups = new Map<string, QItem[]>();
  for (const it of questions) {
    let g = groups.get(it.area);
    if (!g) { g = []; groups.set(it.area, g); }
    g.push(it);
  }

  const offsets = [0, -90, 90];
  const report: MatchReport = {
    fileName, total: questions.length, replaced: 0,
    chosenProva: null, detectedColor: null, gabaritoScore: 0, missing: [], gabaritoMismatch: [],
  };
  const cadernos: string[] = [];
  const colors: string[] = [];

  // Para cada área, procura (caderno, deslocamento, mapa de língua) que maximiza os gabaritos certos,
  // sobre TODOS os cadernos (o próprio gabarito garante que só o caderno da área pontua).
  for (const items of groups.values()) {
    let best = { coProva: '', offset: 0, swap: false, score: -1, color: '' };
    for (const [coProva, b] of booklets) {
      for (const offset of offsets) {
        for (const swap of [false, true]) {
          let score = 0;
          for (const it of items) {
            if (!Number.isFinite(it.pos)) continue;
            const row = b.byKey.get(`${it.pos + offset}|${langTp(it.lang, swap)}`);
            if (row && it.gab && row.gabarito === it.gab) score++;
          }
          if (score > best.score) best = { coProva, offset, swap, score, color: b.color };
        }
      }
    }

    const chosen = booklets.get(best.coProva);
    if (!chosen) { for (const it of items) report.missing.push(it.q.questionCode); continue; }
    if (best.coProva) cadernos.push(best.coProva);
    if (best.color) colors.push(best.color);
    report.gabaritoScore += Math.max(0, best.score);

    for (const it of items) {
      const row = Number.isFinite(it.pos)
        ? chosen.byKey.get(`${it.pos + best.offset}|${langTp(it.lang, best.swap)}`)
        : undefined;
      if (!row) { report.missing.push(it.q.questionCode); continue; }
      if (row.gabarito && it.gab && row.gabarito !== it.gab) {
        report.gabaritoMismatch.push(`${it.q.questionCode}→${row.coItem}: CSV=${row.gabarito} JSON=${it.gab}`);
      }
      // Preserva o questionCode original; o CO_ITEM (chave TRI) vai para um campo próprio.
      it.q.coItem = row.coItem;
      if (row.aban === '1') (it.q.tags ??= []).push('ITEM_ANULADO');
      report.replaced++;
    }
  }

  const uCad = [...new Set(cadernos)];
  const uCol = [...new Set(colors)];
  report.chosenProva = uCad.length ? uCad.join(', ') : null;
  report.detectedColor = uCol.length ? uCol.join(', ') : null;
  return report;
}

/**
 * Garante um `examCode` distinto por dia para provas SEPARADAS. Vários JSONs do INEP usam o mesmo
 * `examCode` (ex.: "ENEM_2024") no Dia 1 e no Dia 2 — o que faz o 2º import colidir. Se o código já
 * distingue o dia (…D1, _D2, -d1), mantém; senão acrescenta `_D{examDay}`.
 */
export function dayScopedExamCode(exam: any): string {
  const code = (exam?.examCode ?? '').trim();
  if (!code) return code;
  if (/(?:^|[_-])d\s*\d/i.test(code)) return code; // já tem o dia no código
  return exam?.examDay ? `${code}_D${exam.examDay}` : code;
}

/** Mescla várias provas (Dia 1 + Dia 2) numa só, concatenando as questões. */
export function mergeProvas(provas: any[], year: number | null): any {
  if (provas.length === 1) return provas[0];
  const base = provas[0];
  const questions = provas.flatMap(p => p.questions ?? []);
  const tags = [...new Set(provas.flatMap(p => p.exam?.tags ?? []))];
  return {
    exam: {
      examCode: `ENEM_${year ?? base.exam?.year ?? ''}_COMPLETO`,
      name: `ENEM ${year ?? base.exam?.year ?? ''} — Completo (Dia 1 + Dia 2)`,
      year: year ?? base.exam?.year ?? null,
      examType: 'ENEM',
      examDay: null,
      durationMinutes: provas.reduce((acc, p) => acc + (p.exam?.durationMinutes ?? 0), 0) || null,
      tags,
    },
    questions,
  };
}
