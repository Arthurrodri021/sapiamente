/**
 * IDs dos blocos de anúncio do AdSense (`data-ad-slot`), um por posição.
 *
 * Único lugar para colar os ids depois de criar os blocos no painel do AdSense
 * (Anúncios → Por unidade de anúncio → Display). Enquanto o id estiver vazio, a posição mostra
 * o placeholder. Ver docs/ADSENSE.md.
 */
export const AD_SLOTS = {
  // Banner na página
  dashboard: '',
  simuladosLista: '',
  simuladoResultado: '',
  landingRodape: '',
  blogLista: '',
  blogArtigo: '',
  // Coluna lateral
  trilhaRail: '',
  // Vinheta (tela cheia ao trocar de etapa)
  vinheta: '',
} as const;
