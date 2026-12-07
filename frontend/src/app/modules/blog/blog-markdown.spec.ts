import { headingId, renderMarkdown, safeUrl } from './blog-markdown';

describe('renderMarkdown (blog)', () => {
  it('não interpreta HTML cru do autor (vira texto)', () => {
    const { html } = renderMarkdown('Olá <script>alert(1)</script> <img src=x onerror=alert(1)>');
    expect(html).not.toContain('<script>');
    expect(html).not.toContain('<img src=x');
    expect(html).toContain('&lt;script&gt;');
  });

  it('bloqueia links javascript: e mantém só o texto', () => {
    const { html } = renderMarkdown('[clique](javascript:alert(1))');
    expect(html).not.toContain('href');
    expect(html).toContain('clique');
  });

  it('links externos abrem em nova aba; internos não', () => {
    const { html } = renderMarkdown('[site](https://exemplo.com/a_b_c) e [trilha](/trilha)');
    expect(html).toContain('<a href="https://exemplo.com/a_b_c" target="_blank" rel="noopener noreferrer">site</a>');
    expect(html).toContain('<a href="/trilha">trilha</a>');
  });

  it('gera h2 com sumário e ids únicos; # vira h2 (o h1 é o título do artigo)', () => {
    const { html, headings } = renderMarkdown('# Introdução\n\ntexto\n\n## Introdução\n\n### Detalhe');
    expect(html).toContain('<h2>Introdução</h2>');
    expect(html).toContain('<h3>Detalhe</h3>');
    expect(headings.map(h => h.id)).toEqual(['introducao', 'introducao-2']);
  });

  it('renderiza ênfase, código, listas, citação e código em bloco', () => {
    const { html } = renderMarkdown(
      '**forte** e *leve* e `x < 2`\n\n- um\n- dois\n\n1. a\n2. b\n\n> citação\n\n```\n<b>cru</b>\n```');
    expect(html).toContain('<strong>forte</strong>');
    expect(html).toContain('<em>leve</em>');
    expect(html).toContain('<code>x &lt; 2</code>');
    expect(html).toContain('<ul><li>um</li><li>dois</li></ul>');
    expect(html).toContain('<ol><li>a</li><li>b</li></ol>');
    expect(html).toContain('<blockquote><p>citação</p></blockquote>');
    expect(html).toContain('<pre><code>&lt;b&gt;cru&lt;/b&gt;</code></pre>');
  });

  it('fórmulas |math| viram \\( \\) (nunca $), com o LaTeX escapado', () => {
    const { html } = renderMarkdown('Área: |math|\\frac{a<b}{2}|/math|');
    expect(html).toContain('\\(\\frac{a&lt;b}{2}\\)');
    expect(html).not.toContain('$');
  });

  it('imagem sozinha na linha vira figura; URL insegura é descartada', () => {
    expect(renderMarkdown('![capa](https://cdn.x/a.png)').html)
      .toContain('<figure><img src="https://cdn.x/a.png" alt="capa" loading="lazy" /></figure>');
    expect(renderMarkdown('![x](data:image/png;base64,AAA)').html).not.toContain('<img');
  });

  it('negrito com itálico dentro', () => {
    expect(renderMarkdown('**Pratique (*active recall*).** Depois.').html)
      .toContain('<strong>Pratique (<em>active recall</em>).</strong> Depois.');
  });

  it('tabela GFM com cabeçalho e corpo escapados', () => {
    const { html } = renderMarkdown('| Método | Para |\n|---|---|\n| **Pomodoro** | foco <b> |\n| Feynman | conceitos |');
    expect(html).toContain('<div class="bp-table-wrap"><table><thead><tr><th>Método</th><th>Para</th></tr></thead>');
    expect(html).toContain('<td><strong>Pomodoro</strong></td><td>foco &lt;b&gt;</td>');
    expect(html).toContain('<td>Feynman</td>');
  });

  it('caixas de destaque com título padrão e personalizado', () => {
    const dica = renderMarkdown('> [!DICA]\n> Use flashcards.').html;
    expect(dica).toContain('<aside class="bp-callout bp-callout--dica">');
    expect(dica).toContain('Dica</p><p>Use flashcards.</p>');
    const atencao = renderMarkdown('> [!ATENÇÃO] Prazo final\n> Até 20h.').html;
    expect(atencao).toContain('bp-callout--atencao');
    expect(atencao).toContain('Prazo final</p>');
    expect(renderMarkdown('> citação comum').html).toContain('<blockquote>');
  });

  it('bloco ```datas vira cartões', () => {
    const { html } = renderMarkdown('```datas\nPROVA | 6 de dezembro | às **13h30**\n```');
    expect(html).toContain('<ul class="bp-dates"><li class="bp-date"><span class="bp-date-tag">PROVA</span>');
    expect(html).toContain('<b class="bp-date-when">6 de dezembro</b>');
    expect(html).toContain('<span class="bp-date-desc">às <strong>13h30</strong></span>');
  });

  it('bloco ```barras usa classe de largura (sem style) e limita 0–100', () => {
    const { html } = renderMarkdown('```barras\ntitulo: Retenção\nfonte: Ebbinghaus\n1 dia | 33,7\nerro | 140\nlixo | abc\n```');
    expect(html).toContain('<figcaption class="bp-bars-title">Retenção</figcaption>');
    expect(html).toContain('bp-bar-fill bp-w-34');
    expect(html).toContain('33,7%');
    expect(html).toContain('bp-w-100');
    expect(html).not.toContain('lixo');
    expect(html).not.toContain('style=');
    expect(html).toContain('Ebbinghaus</p>');
  });

  it('conteúdo vazio não quebra', () => {
    expect(renderMarkdown('')).toEqual({ html: '', headings: [] });
    expect(renderMarkdown(null)).toEqual({ html: '', headings: [] });
  });

  it('helpers de URL e âncora', () => {
    expect(safeUrl('//evil.com')).toBe('');
    expect(safeUrl('mailto:a@b.com')).toBe('mailto:a@b.com');
    expect(headingId('Ciências da Natureza!')).toBe('ciencias-da-natureza');
  });
});
