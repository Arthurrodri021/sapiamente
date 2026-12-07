import { parseFormatTags } from './format-text.pipe';

describe('parseFormatTags (segurança XSS)', () => {
  it('neutraliza HTML injetado dentro de bloco |math|', () => {
    const out = parseFormatTags('|math|<img src=x onerror=alert(1)>|/math|');
    expect(out).not.toContain('<img');
    expect(out).not.toContain('onerror=alert(1)>');
    expect(out).toContain('&lt;img');
    // delimitadores do MathJax preservados
    expect(out).toContain('\\(');
    expect(out).toContain('\\)');
  });

  it('neutraliza <script> injetado via code de imagem desconhecida', () => {
    const out = parseFormatTags('|img|"><script>alert(1)</script>|/img|');
    expect(out).not.toContain('<script>');
    expect(out).toContain('&lt;script&gt;');
  });

  it('escapa o code também no atributo title da imagem ausente', () => {
    const out = parseFormatTags('|img|x" onmouseover="alert(1)|/img|', () => '');
    expect(out).not.toContain('onmouseover="alert(1)"');
    expect(out).toContain('&quot;');
  });

  it('preserva o & legítimo do LaTeX (align/array) como entidade', () => {
    const out = parseFormatTags('|math|a & b|/math|');
    expect(out).toContain('a &amp; b');
  });

  it('mantém as tags de formatação próprias funcionando', () => {
    const out = parseFormatTags('|t:n|negrito|/t:n|');
    expect(out).toContain('<strong>negrito</strong>');
  });

  it('escapa HTML do texto plano comum', () => {
    const out = parseFormatTags('5 < 10 e a > b');
    expect(out).toContain('5 &lt; 10');
    expect(out).toContain('a &gt; b');
  });
});

describe('parseFormatTags (parágrafo |t:t| sem fechamento)', () => {
  it('forma o parágrafo terminando em |t:l| (sem |/t:t|) e absorve a quebra final', () => {
    const out = parseFormatTags('|t:t|Primeiro parágrafo.|t:l|');
    expect(out).toBe('<p class="fmt-p">Primeiro parágrafo.</p>');
  });

  it('separa dois parágrafos consecutivos', () => {
    const out = parseFormatTags('|t:t|Um.|t:l||t:t|Dois.|t:l|');
    expect(out).toBe('<p class="fmt-p">Um.</p><p class="fmt-p">Dois.</p>');
  });

  it('encerra o parágrafo antes de um bloco de legenda', () => {
    const out = parseFormatTags('|t:t|Texto base.|t:l||t:legenda|Fonte, 2024.|/t:legenda|');
    expect(out).toContain('<p class="fmt-p">Texto base.</p>');
    expect(out).toContain('<div class="fmt-legenda">Fonte, 2024.</div>');
  });

  it('mantém |t:l| internos (lista) como quebras de linha dentro do parágrafo', () => {
    const out = parseFormatTags('|t:t|1 – um;|t:l|2 – dois;|t:l|');
    expect(out).toBe('<p class="fmt-p">1 – um;<br>2 – dois;</p>');
  });

  it('não deixa a tag |t:t| órfã no texto final', () => {
    const out = parseFormatTags('|t:t|Enunciado.|t:l|A pergunta final');
    expect(out).not.toContain('|t:t|');
    expect(out).toContain('<p class="fmt-p">');
  });
});

describe('parseFormatTags (salto de linha em torno de blocos)', () => {
  it('remove o <br> entre imagem e legenda (evita espaço em branco grande)', () => {
    const out = parseFormatTags(
      '|img|Q1.jpg|/img||t:l||t:legenda|MORGAN, J. 2024.|/t:legenda|',
      (c) => `https://cdn/${c}`,
    );
    expect(out).toContain('<img');
    expect(out).toContain('<div class="fmt-legenda">MORGAN, J. 2024.</div>');
    // nenhum <br> deve sobrar entre a imagem e a legenda
    expect(out).not.toContain('<br>');
  });

  it('remove o <br> imediatamente antes de uma imagem', () => {
    const out = parseFormatTags('Introdução|t:l||img|Q1.jpg|/img|', (c) => `https://cdn/${c}`);
    expect(out).toContain('Introdução<img');
    expect(out).not.toContain('<br>');
  });

  it('preserva <br> entre trechos de texto puro (não adjacentes a bloco)', () => {
    const out = parseFormatTags('linha um|t:l|linha dois');
    expect(out).toBe('linha um<br>linha dois');
  });
});

describe('parseFormatTags (cache-bust do resolver de imagem)', () => {
  it('usa a URL que o resolver devolver (com ?v=) na imagem', () => {
    const out = parseFormatTags('|img|Q1.jpg|/img|', (c) => `https://cdn/${c}?v=123`);
    expect(out).toContain('src="https://cdn/Q1.jpg?v=123"');
  });
});
