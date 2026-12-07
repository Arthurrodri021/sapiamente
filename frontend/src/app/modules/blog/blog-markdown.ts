/**
 * Renderizador de Markdown do blog — usado no artigo público E na pré-visualização do admin
 * (mesma saída nos dois lugares).
 *
 * Seguro por construção: TODO o texto do autor é escapado antes de virar HTML; só as marcações
 * Markdown abaixo geram tags. HTML cru no conteúdo aparece como texto (não é interpretado).
 * Links/imagens só aceitam http(s), mailto e caminhos relativos ("/..." ou "#...").
 * O [innerHTML] do Angular ainda sanitiza a saída como segunda camada.
 *
 * Suporte: títulos (# a ####), parágrafos, **negrito**, *itálico*, `código`, blocos ```,
 * listas (- / 1.), citações (>), linha (---), links, imagens e fórmulas |math|LaTeX|/math|
 * (viram \( \) para o MathJax — NUNCA $/$$, ver regras de MathJax do projeto).
 *
 * Blocos visuais do blog:
 * - Tabela (GFM): `| A | B |` + linha `|---|---|`.
 * - Destaque: citação iniciada por `[!DICA]`, `[!ATENCAO]`, `[!INFO]` ou `[!RESUMO]`
 *   (texto depois do marcador vira o título da caixa).
 * - Datas: bloco ```datas com uma linha por evento — `RÓTULO | data | descrição`.
 * - Barras: bloco ```barras com `titulo:`, `fonte:`, `sufixo:` (opcionais) e linhas
 *   `rótulo | valor` (0–100). A largura sai por classe (bp-w-N), pois o sanitizador
 *   do Angular remove o atributo style.
 */

export interface BlogHeading {
  id: string;
  text: string;
}

export interface RenderedMarkdown {
  html: string;
  /** Títulos de nível 2 (h2), na ordem — base do sumário "Neste artigo". */
  headings: BlogHeading[];
}

const HOLE = '\u0000';

export function escapeHtml(s: string): string {
  return s
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

/** URL permitida (http/https/mailto/relativa). Retorna '' quando bloqueada. */
export function safeUrl(raw: string): string {
  const url = raw.trim();
  if (!url) return '';
  if (url.startsWith('/') && !url.startsWith('//')) return url;
  if (url.startsWith('#')) return url;
  if (/^(https?:|mailto:)/i.test(url)) return url;
  return '';
}

/** "Como estudar Matemática" → "como-estudar-matematica" (âncora dos títulos). */
export function headingId(text: string): string {
  return text
    .normalize('NFD').replace(/\p{M}+/gu, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '') || 'secao';
}

/** Marcações inline sobre texto JÁ escapado (os placeholders guardam código/fórmulas). */
function inline(raw: string): string {
  const holes: string[] = [];
  const hold = (html: string) => `${HOLE}${holes.push(html) - 1}${HOLE}`;

  // Fórmulas e código inline saem antes do escape (conteúdo literal).
  let s = raw
    .replace(/\|math\|([\s\S]*?)\|\/math\|/g, (_, f: string) => hold(`<span class="bp-math">\\(${escapeHtml(f)}\\)</span>`))
    .replace(/`([^`]+)`/g, (_, c: string) => hold(`<code>${escapeHtml(c)}</code>`));

  s = escapeHtml(s);

  // Imagem: ![alt](url)
  s = s.replace(/!\[([^\]]*)\]\(([^)\s]+)\)/g, (_, alt: string, url: string) => {
    const src = safeUrl(unescapeAttr(url));
    return src ? hold(`<img src="${escapeHtml(src)}" alt="${alt}" loading="lazy" />`) : alt;
  });
  // Link: [texto](url)
  s = s.replace(/\[([^\]]+)\]\(([^)\s]+)\)/g, (_, text: string, url: string) => {
    const href = safeUrl(unescapeAttr(url));
    if (!href) return text;
    const external = /^https?:/i.test(href);
    const attrs = external ? ' target="_blank" rel="noopener noreferrer"' : '';
    // As tags ficam guardadas para o negrito/itálico abaixo não mexerem em "_" / "*" da URL.
    return `${hold(`<a href="${escapeHtml(href)}"${attrs}>`)}${text}${hold('</a>')}`;
  });

  s = s
    // Negrito aceita itálico dentro (**texto *ênfase* texto**): "*" sozinho não fecha o negrito.
    .replace(/\*\*((?:[^*]|\*(?!\*))+?)\*\*/g, '<strong>$1</strong>')
    .replace(/__([^_]+?)__/g, '<strong>$1</strong>')
    .replace(/(^|[^*\w])\*([^*\s][^*]*?)\*(?!\w)/g, '$1<em>$2</em>')
    .replace(/(^|[^_\w])_([^_\s][^_]*?)_(?!\w)/g, '$1<em>$2</em>');

  return s.replace(new RegExp(`${HOLE}(\\d+)${HOLE}`, 'g'), (_, i: string) => holes[+i]);
}

const CALLOUTS: Record<string, { cls: string; icon: string; title: string }> = {
  DICA:    { cls: 'dica',    icon: '💡', title: 'Dica' },
  ATENCAO: { cls: 'atencao', icon: '⚠️', title: 'Atenção' },
  INFO:    { cls: 'info',    icon: 'ℹ️', title: 'Saiba mais' },
  RESUMO:  { cls: 'resumo',  icon: '📌', title: 'Resumo' },
};

const TABLE_ALIGN = /^\s*\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)*\|?\s*$/;

/** Divide uma linha de tabela/bloco por "|" (ignora as bordas). */
function cells(line: string): string[] {
  return line.trim().replace(/^\|/, '').replace(/\|$/, '').split('|').map(c => c.trim());
}

/** ```datas — cartões de cronograma (`RÓTULO | data | descrição`). */
function renderDates(body: string[]): string {
  const items = body.filter(l => l.trim()).map(l => {
    const [tag = '', when = '', desc = ''] = cells(l);
    return `<li class="bp-date"><span class="bp-date-tag">${inline(tag)}</span>`
      + `<b class="bp-date-when">${inline(when)}</b>`
      + (desc ? `<span class="bp-date-desc">${inline(desc)}</span>` : '') + '</li>';
  });
  return `<ul class="bp-dates">${items.join('')}</ul>`;
}

/** ```barras — gráfico de barras horizontal de uma série (valores 0–100). */
function renderBars(body: string[]): string {
  let title = '';
  let source = '';
  let suffix = '%';
  const rows: string[] = [];
  for (const raw of body) {
    const l = raw.trim();
    if (!l) continue;
    const meta = /^(titulo|título|fonte|sufixo):\s*(.*)$/i.exec(l);
    if (meta) {
      const key = meta[1].toLowerCase();
      if (key === 'fonte') source = meta[2];
      else if (key === 'sufixo') suffix = meta[2];
      else title = meta[2];
      continue;
    }
    const [label = '', value = ''] = cells(l);
    const n = Number(value.replace(',', '.'));
    if (!label || !value || !Number.isFinite(n)) continue;
    const pct = Math.max(0, Math.min(100, Math.round(n)));
    const shown = `${escapeHtml(value)}${escapeHtml(suffix)}`;
    rows.push(`<li class="bp-bar" title="${escapeHtml(label)}: ${shown}">`
      + `<span class="bp-bar-label">${inline(label)}</span>`
      + `<span class="bp-bar-track"><span class="bp-bar-fill bp-w-${pct}"></span></span>`
      + `<span class="bp-bar-value">${shown}</span></li>`);
  }
  return '<figure class="bp-bars">'
    + (title ? `<figcaption class="bp-bars-title">${inline(title)}</figcaption>` : '')
    + `<ul>${rows.join('')}</ul>`
    + (source ? `<p class="bp-bars-source">${inline(source)}</p>` : '')
    + '</figure>';
}

/** Tabela GFM (cabeçalho + linha de alinhamento + corpo). */
function renderTable(header: string, rows: string[]): string {
  const head = cells(header).map(c => `<th>${inline(c)}</th>`).join('');
  const body = rows.map(r => `<tr>${cells(r).map(c => `<td>${inline(c)}</td>`).join('')}</tr>`).join('');
  return `<div class="bp-table-wrap"><table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table></div>`;
}

/** Reverte o escape de &amp; da URL (o texto inteiro já passou por escapeHtml). */
function unescapeAttr(s: string): string {
  return s.replace(/&amp;/g, '&');
}

export function renderMarkdown(source: string | null | undefined): RenderedMarkdown {
  const lines = (source ?? '').replace(/\r\n?/g, '\n').split('\n');
  const out: string[] = [];
  const headings: BlogHeading[] = [];
  const usedIds = new Set<string>();
  let i = 0;

  const uniqueId = (text: string) => {
    const base = headingId(text);
    let id = base;
    for (let n = 2; usedIds.has(id); n++) id = `${base}-${n}`;
    usedIds.add(id);
    return id;
  };

  const isBlockStart = (l: string) =>
    /^\s*$/.test(l) || /^#{1,6}\s/.test(l) || /^```/.test(l) || /^>\s?/.test(l) || /^\s*\|/.test(l)
    || /^\s*([-*+]|\d+[.)])\s+/.test(l) || /^\s*(---+|\*\*\*+)\s*$/.test(l);

  while (i < lines.length) {
    const line = lines[i];

    if (/^\s*$/.test(line)) { i++; continue; }

    // Bloco de código cercado.
    if (/^```/.test(line)) {
      const lang = line.replace(/^```/, '').trim().toLowerCase();
      const body: string[] = [];
      i++;
      while (i < lines.length && !/^```/.test(lines[i])) body.push(lines[i++]);
      i++; // fecha ```
      if (lang === 'datas') out.push(renderDates(body));
      else if (lang === 'barras') out.push(renderBars(body));
      else out.push(`<pre><code>${escapeHtml(body.join('\n'))}</code></pre>`);
      continue;
    }

    // Tabela: linha com "|" seguida da linha de alinhamento (|---|---|).
    if (/^\s*\|/.test(line) && i + 1 < lines.length && TABLE_ALIGN.test(lines[i + 1])) {
      const header = line;
      const rows: string[] = [];
      i += 2;
      while (i < lines.length && /^\s*\|/.test(lines[i])) rows.push(lines[i++]);
      out.push(renderTable(header, rows));
      continue;
    }

    // Títulos: # e ## → h2 (o h1 é o título do artigo), ### → h3, #### ou mais → h4.
    const h = /^(#{1,6})\s+(.*?)\s*#*\s*$/.exec(line);
    if (h) {
      const level = h[1].length <= 2 ? 2 : h[1].length === 3 ? 3 : 4;
      const text = h[2];
      if (level === 2) {
        const id = uniqueId(text);
        headings.push({ id, text: text.replace(/[*_`]/g, '') });
        out.push(`<h2>${inline(text)}</h2>`);
      } else {
        out.push(`<h${level}>${inline(text)}</h${level}>`);
      }
      i++;
      continue;
    }

    if (/^\s*(---+|\*\*\*+)\s*$/.test(line)) { out.push('<hr />'); i++; continue; }

    // Citação (linhas consecutivas iniciadas por ">").
    if (/^>\s?/.test(line)) {
      const body: string[] = [];
      while (i < lines.length && /^>\s?/.test(lines[i])) body.push(lines[i++].replace(/^>\s?/, ''));
      const marker = /^\[!(DICA|ATENCAO|ATENÇÃO|INFO|RESUMO)\]\s*(.*)$/i.exec(body[0]?.trim() ?? '');
      if (marker) {
        const kind = CALLOUTS[marker[1].toUpperCase().replace('Ç', 'C').replace('Ã', 'A')];
        const title = marker[2] || kind.title;
        out.push(`<aside class="bp-callout bp-callout--${kind.cls}">`
          + `<p class="bp-callout-title"><span aria-hidden="true">${kind.icon}</span> ${inline(title)}</p>`
          + `${renderMarkdown(body.slice(1).join('\n')).html}</aside>`);
      } else {
        out.push(`<blockquote>${renderMarkdown(body.join('\n')).html}</blockquote>`);
      }
      continue;
    }

    // Listas.
    const ul = /^\s*[-*+]\s+/.test(line);
    const ol = /^\s*\d+[.)]\s+/.test(line);
    if (ul || ol) {
      const items: string[] = [];
      const marker = ul ? /^\s*[-*+]\s+/ : /^\s*\d+[.)]\s+/;
      while (i < lines.length && marker.test(lines[i])) {
        items.push(`<li>${inline(lines[i].replace(marker, ''))}</li>`);
        i++;
      }
      out.push(ul ? `<ul>${items.join('')}</ul>` : `<ol>${items.join('')}</ol>`);
      continue;
    }

    // Imagem sozinha na linha → figura em largura total.
    if (/^!\[[^\]]*\]\([^)\s]+\)\s*$/.test(line.trim())) {
      out.push(`<figure>${inline(line.trim())}</figure>`);
      i++;
      continue;
    }

    // Parágrafo: junta as linhas até o próximo bloco.
    const para: string[] = [line.trim()];
    i++;
    while (i < lines.length && !isBlockStart(lines[i])) para.push(lines[i++].trim());
    out.push(`<p>${inline(para.join(' '))}</p>`);
  }

  return { html: out.join('\n'), headings };
}
