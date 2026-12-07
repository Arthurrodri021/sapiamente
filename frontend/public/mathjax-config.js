// Configuração do MathJax 3 (antes inline no index.html). Fica em arquivo próprio para a CSP
// poder bloquear scripts inline (script-src sem 'unsafe-inline'). Precisa carregar ANTES do
// tex-chtml.js — o index.html a inclui sem async logo antes dele.
window.MathJax = {
  // Extensão "safe": bloqueia URLs perigosas (javascript:/data:) em \href e afins,
  // mitigando XSS via conteúdo de questão que use LaTeX \href.
  loader: { load: ['ui/safe'] },
  tex: {
    // Só \(...\) e \[...\] são delimitadores de fórmula. O `$`/`$$` foram
    // REMOVIDOS de propósito: o FormatTextPipe converte `|math|` sempre para
    // `\(...\)`, então nenhum conteúdo legítimo depende de `$`. Mantê-los ativos
    // fazia o MathJax "comer" texto normal com cifrão (ex.: "R$ 5 a R$ 10",
    // "$10"), quebrando a formatação da questão. Ver format-text.pipe.ts.
    inlineMath: [['\\(', '\\)']],
    displayMath: [['\\[', '\\]']]
  },
  startup: { typeset: false }
};
