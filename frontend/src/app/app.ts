import { Component, DestroyRef, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { RouterOutlet } from '@angular/router';
import { ThemeService } from './core/services/theme.service';
import { SessionService } from './core/services/session.service';
import { AdsService } from './core/services/ads.service';
import { AdsConfigService } from './core/services/ads-config.service';
import { SignupOriginService } from './core/services/signup-origin.service';
import { AnalyticsService } from './core/services/analytics.service';
import { AchievementCelebrationComponent } from './shared/components/achievement-celebration/achievement-celebration.component';
import { CookieConsentComponent } from './shared/components/cookie-consent/cookie-consent.component';
import { SessionWarningComponent } from './shared/components/session-warning/session-warning.component';
import { AppInviteComponent } from './shared/components/app-invite/app-invite.component';
import { AdVignetteComponent } from './shared/components/ad-vignette/ad-vignette.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, AchievementCelebrationComponent, CookieConsentComponent, SessionWarningComponent, AppInviteComponent, AdVignetteComponent],
  template: '<router-outlet /><app-achievement-celebration /><app-cookie-consent /><app-session-warning /><app-app-invite /><app-ad-vignette />',
})
export class App {
  // Instancia o ThemeService na raiz para aplicar tema/dark salvos antes de qualquer tela
  private theme = inject(ThemeService);
  // Instancia a vigilância de sessão no boot (aviso de expiração + manter viva no simulado)
  private session = inject(SessionService);
  // Carrega o script do AdSense no boot (só em produção, onde adsenseClientId está preenchido) —
  // necessário para a verificação da conta e Auto Ads; em dev fica no-op (client id vazio).
  private ads = inject(AdsService);
  // Liga-desliga dos anúncios definido no admin (GET /api/ads/config) — vale para todos os slots.
  private adsConfig = inject(AdsConfigService);
  // Guarda de onde o visitante veio (utm_* / site de referência) para enviar no cadastro.
  private signupOrigin = inject(SignupOriginService);
  // Medição de navegação (só com cookies de medição aceitos) — Inteligência do admin, Camada 2.
  private analytics = inject(AnalyticsService);

  constructor() {
    // SSG/AdSense: no prerender (servidor) estes boot-calls tocam window/location/HTTP e não têm
    // efeito útil num snapshot estático — rodam só no browser. (Reversão: remover o if, manter o corpo.)
    if (isPlatformBrowser(inject(PLATFORM_ID))) {
      this.ads.loadScript();
      this.adsConfig.load();
      this.signupOrigin.capture();
      this.analytics.start(inject(DestroyRef));
    }
  }
}
