/**
 * ⚠️ TEMPORÁRIO — SSG/prerender para aprovação do AdSense (ver docs/SSG_ADSENSE.md).
 * Reversão pós-aprovação: apagar este arquivo + server-polyfills.ts + app.config.server.ts +
 * app.routes.server.ts e remover `server`/`outputMode` do angular.json.
 *
 * Entry do servidor usado APENAS no build para prerenderizar as rotas públicas em HTML estático.
 * Não há servidor em runtime (outputMode: static). Sentry não entra aqui (é browser-only).
 */
import './server-polyfills'; // deve vir ANTES do bootstrap (shim de Web Storage no servidor)
import { bootstrapApplication, BootstrapContext } from '@angular/platform-browser';
import { App } from './app/app';
import { config } from './app/app.config.server';

// Angular 21: a função de bootstrap do servidor recebe um BootstrapContext que DEVE ser
// repassado ao bootstrapApplication (senão: NG0401 "Missing Platform").
const bootstrap = (context: BootstrapContext) => bootstrapApplication(App, config, context);

export default bootstrap;
