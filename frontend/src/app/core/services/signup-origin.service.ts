import { Injectable } from '@angular/core';

/** Origem do cadastro enviada ao backend (todos opcionais). */
export interface SignupOrigin {
  source?: string | null;
  medium?: string | null;
  campaign?: string | null;
  referrer?: string | null;
}

interface StoredOrigin extends SignupOrigin {
  at: number;
}

const STORAGE_KEY = 'signup_origin';
const MAX_AGE_MS = 30 * 24 * 60 * 60 * 1000; // 30 dias

/** Referências que não são divulgação: o próprio site, o retorno do login Google e do pagamento. */
const IGNORED_REFERRER_HOSTS = ['sapiamente.com', 'sapiamente.com.br', 'accounts.google.com', 'asaas.com', 'localhost'];

/**
 * Origem do cadastro (divulgação). Ao chegar no site, guarda no navegador de onde o visitante veio:
 * os parâmetros utm_* do link (ex.: ?utm_source=tiktok&utm_campaign=enem-30s) ou, sem eles, o site de
 * referência. O cadastro (senha ou Google) envia essa origem e o admin mostra na lista de usuários.
 *
 * Regra: um link com utm_* sempre substitui o anterior (vale a última campanha clicada); uma visita sem
 * utm só grava a referência se ainda não houver nada guardado. Expira em 30 dias.
 */
@Injectable({ providedIn: 'root' })
export class SignupOriginService {

  /** Chamado uma vez no boot do app. */
  capture(search: string = location.search, referrer: string = document.referrer): void {
    if (location.pathname.startsWith('/auth/google/callback')) return;

    const params = new URLSearchParams(search);
    const source = clean(params.get('utm_source'));
    const ref = externalReferrer(referrer);

    if (source) {
      this.write({
        source,
        medium: clean(params.get('utm_medium')),
        campaign: clean(params.get('utm_campaign')),
        referrer: ref,
        at: Date.now(),
      });
      return;
    }
    if (ref && !this.read()) {
      this.write({ source: null, medium: null, campaign: null, referrer: ref, at: Date.now() });
    }
  }

  /** Origem guardada para enviar no cadastro (undefined = cadastro direto). */
  get(): SignupOrigin | undefined {
    const stored = this.read();
    if (!stored) return undefined;
    const { at: _at, ...origin } = stored;
    return origin;
  }

  clear(): void {
    try { localStorage.removeItem(STORAGE_KEY); } catch { /* modo privado */ }
  }

  private read(): StoredOrigin | null {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return null;
      const value = JSON.parse(raw) as StoredOrigin;
      if (!value?.at || Date.now() - value.at > MAX_AGE_MS) {
        localStorage.removeItem(STORAGE_KEY);
        return null;
      }
      return value;
    } catch {
      return null;
    }
  }

  private write(value: StoredOrigin): void {
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(value)); } catch { /* modo privado */ }
  }
}

function clean(value: string | null): string | null {
  const v = value?.trim();
  return v ? v.slice(0, 150) : null;
}

/** Referência externa (só a URL de outro site; o backend guarda apenas o domínio). */
function externalReferrer(referrer: string): string | null {
  if (!referrer) return null;
  try {
    const host = new URL(referrer).hostname.toLowerCase().replace(/^www\./, '');
    if (host === location.hostname.toLowerCase().replace(/^www\./, '')) return null;
    if (IGNORED_REFERRER_HOSTS.some(h => host === h || host.endsWith('.' + h))) return null;
    return referrer.slice(0, 500);
  } catch {
    return null;
  }
}
