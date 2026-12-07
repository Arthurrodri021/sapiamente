/**
 * ⚠️ TEMPORÁRIO — SSG/prerender para aprovação do AdSense (ver docs/SSG_ADSENSE.md).
 *
 * Config do servidor (merge sobre o appConfig do browser). Habilita a renderização no servidor
 * com as rotas de prerender definidas em app.routes.server.ts.
 *
 * Nota: NÃO adicionamos `provideClientHydration` de propósito — o HTML prerenderizado serve só
 * de snapshot para o crawler (SEO/AdSense); no cliente o app re-renderiza por completo. Isso
 * evita qualquer mismatch de hidratação e zera o risco comportamental (ver docs/SSG_ADSENSE.md).
 */
import { mergeApplicationConfig, ApplicationConfig } from '@angular/core';
import { provideServerRendering, withRoutes } from '@angular/ssr';
import { appConfig } from './app.config';
import { serverRoutes } from './app.routes.server';

const serverConfig: ApplicationConfig = {
  providers: [provideServerRendering(withRoutes(serverRoutes))],
};

export const config = mergeApplicationConfig(appConfig, serverConfig);
