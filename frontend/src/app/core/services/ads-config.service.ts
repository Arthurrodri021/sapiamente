import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';

/** Bloco web de GET /api/ads/config (flags já efetivas: chave geral && web && formato). */
export interface AdsWebConfig {
  enabled: boolean;
  banner: boolean;
  sidebar: boolean;
  vignette: boolean;
  trilhaVignetteEvery: number;
  vignetteSkipSeconds: number;
}

export interface AdsConfig {
  enabled: boolean;
  web: AdsWebConfig;
}

/** Até a configuração chegar (ou se a chamada falhar), nenhum anúncio aparece. */
const ADS_OFF: AdsConfig = {
  enabled: false,
  web: { enabled: false, banner: false, sidebar: false, vignette: false, trilhaVignetteEvery: 5, vignetteSkipSeconds: 5 },
};

/**
 * Liga-desliga dos anúncios controlado pelo admin (Admin → Configurações → Anúncios), lido de
 * GET /api/ads/config (público). Carregado uma vez no boot (`app.ts`).
 *
 * Só decide SE um formato está ligado — o gate por plano (Premium nunca vê anúncio) continua com
 * quem renderiza o slot / com o VignetteService.
 */
@Injectable({ providedIn: 'root' })
export class AdsConfigService {
  private http = inject(HttpClient);
  private requested = false;

  readonly config = signal<AdsConfig>(ADS_OFF);

  readonly banner = computed(() => this.config().web.banner);
  readonly sidebar = computed(() => this.config().web.sidebar);
  readonly vignette = computed(() => this.config().web.vignette);
  readonly trilhaVignetteEvery = computed(() => Math.max(1, this.config().web.trilhaVignetteEvery || 5));
  readonly vignetteSkipSeconds = computed(() => Math.max(0, this.config().web.vignetteSkipSeconds ?? 5));

  /** Busca a configuração uma única vez (idempotente). Falha → anúncios seguem desligados. */
  load(): void {
    if (this.requested) return;
    this.requested = true;
    this.http.get<AdsConfig>(`${environment.apiUrl}/ads/config`).subscribe({
      next: cfg => this.config.set({ enabled: !!cfg?.enabled, web: { ...ADS_OFF.web, ...(cfg?.web ?? {}) } }),
      error: () => { /* silencioso: sem config, sem anúncio */ },
    });
  }

  /** Recarrega após o admin salvar (para a própria tela refletir na hora). */
  reload(): void {
    this.requested = false;
    this.load();
  }
}
