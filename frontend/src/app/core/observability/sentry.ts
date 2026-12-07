import { ErrorHandler, Provider } from '@angular/core';
import { environment } from '../../../environments/environment';

/**
 * Sentry do frontend, carregado de forma LAZY (import dinâmico) e guardado por
 * `environment.sentryDsn`: sem DSN nada é importado nem inicializado — o SDK fica fora do
 * bundle inicial (num chunk que nunca é buscado). Com DSN, inicializa e registra o ErrorHandler.
 *
 * Chamado no main.ts antes do bootstrap, para injetar os providers do Sentry apenas quando ativo.
 */
export async function loadSentryProviders(): Promise<Provider[]> {
  if (!environment.sentryDsn) return [];
  const Sentry = await import('@sentry/angular');
  Sentry.init({
    dsn: environment.sentryDsn,
    environment: environment.production ? 'prod' : 'dev',
    tracesSampleRate: environment.sentryTracesSampleRate ?? 0.1,
    integrations: [Sentry.browserTracingIntegration()],
  });
  return [{ provide: ErrorHandler, useValue: Sentry.createErrorHandler() }];
}
