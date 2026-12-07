import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter, withComponentInputBinding, TitleStrategy } from '@angular/router';
import { provideHttpClient, withInterceptors, withFetch } from '@angular/common/http';
import { provideAnimationsAsync } from '@angular/platform-browser/animations/async';

import { routes } from './app.routes';
import { jwtInterceptor } from './core/interceptors/jwt.interceptor';
import { payloadDecryptionInterceptor } from './core/interceptors/payload-decryption.interceptor';
import { SeoTitleStrategy } from './core/seo/seo-title-strategy';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding()),
    // withFetch(): backend fetch do HttpClient — necessário no prerender/SSG (server) e benéfico no browser.
    provideHttpClient(withInterceptors([jwtInterceptor, payloadDecryptionInterceptor]), withFetch()),
    provideAnimationsAsync(),
    { provide: TitleStrategy, useClass: SeoTitleStrategy },
  ],
};
