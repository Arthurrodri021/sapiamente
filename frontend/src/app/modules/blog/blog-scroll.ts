/**
 * Volta a página ao topo. O scroller real do app é o `<body>` (ver scrollPageToTop do
 * simulado-execucao), então zera todos os candidatos — `window.scrollTo` sozinho não rola no web.
 */
export function scrollPageToTop(): void {
  try { window.scrollTo({ top: 0, left: 0, behavior: 'auto' }); } catch { window.scrollTo(0, 0); }
  const scroller = document.scrollingElement as HTMLElement | null;
  if (scroller) scroller.scrollTop = 0;
  document.documentElement.scrollTop = 0;
  document.body.scrollTop = 0;
}
