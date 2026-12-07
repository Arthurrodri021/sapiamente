/**
 * ⚠️ TEMPORÁRIO — SSG/prerender para aprovação do AdSense (ver docs/SSG_ADSENSE.md).
 *
 * Define o modo de renderização por rota no build:
 * - Prerender: gera HTML estático com o conteúdo pronto (o que o crawler do AdSense precisa).
 *   Só as páginas PÚBLICAS e ricas em texto (landing, blog, termos/privacidade, fale-conosco).
 * - Client (catch-all): tudo mais (app logado, auth, admin, trilha-demo interativa) continua
 *   como SPA (CSR shell), sem prerender — essas rotas são `noindex` ou interativas.
 *
 * `/blog/:slug` descobre os slugs publicados na API pública durante o build (getPrerenderParams).
 */
import { RenderMode, ServerRoute } from '@angular/ssr';
import { environment } from '../environments/environment';

/** Slugs de artigos publicados, lidos da API pública no build para prerenderizar cada /blog/:slug. */
async function blogSlugs(): Promise<{ slug: string }[]> {
  try {
    const res = await fetch(`${environment.apiUrl}/public/blog/posts?page=0&size=500`);
    if (!res.ok) return [];
    const data = (await res.json()) as { items?: Array<{ slug?: string }> };
    return (data.items ?? [])
      .filter((p): p is { slug: string } => typeof p?.slug === 'string' && p.slug.length > 0)
      .map((p) => ({ slug: p.slug }));
  } catch {
    // Sem rede/API no build → nenhum artigo prerenderizado (eles ainda funcionam via CSR).
    return [];
  }
}

export const serverRoutes: ServerRoute[] = [
  { path: '', renderMode: RenderMode.Prerender }, // landing (raiz)
  { path: 'blog', renderMode: RenderMode.Prerender },
  { path: 'blog/:slug', renderMode: RenderMode.Prerender, getPrerenderParams: blogSlugs },
  { path: 'termos', renderMode: RenderMode.Prerender },
  { path: 'privacidade', renderMode: RenderMode.Prerender },
  { path: 'exclusao-conta', renderMode: RenderMode.Prerender },
  { path: 'fale-conosco', renderMode: RenderMode.Prerender },
  // Demais rotas (dashboard, trilha, simulados, desafios, ranking, planos, auth, admin,
  // trilha-demo) → CSR. Não têm valor de SEO textual e/ou são interativas (ApexCharts, Lottie).
  { path: '**', renderMode: RenderMode.Client },
];
