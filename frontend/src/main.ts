import { bootstrapApplication } from '@angular/platform-browser';
import { appConfig } from './app/app.config';
import { App } from './app/app';
import { loadSentryProviders } from './app/core/observability/sentry';

// Sentry é lazy: sem DSN, loadSentryProviders resolve para [] sem carregar o SDK.
loadSentryProviders().then((sentryProviders) =>
  bootstrapApplication(App, {
    ...appConfig,
    providers: [...appConfig.providers, ...sentryProviders],
  }).catch((err) => console.error(err)),
);
