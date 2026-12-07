import { Injectable, PLATFORM_ID, effect, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';

const DARK_KEY = 'answer-dark-mode';
const THEME_KEY = 'answer-theme';
const CONTRAST_KEY = 'answer-high-contrast';
const TIME_FORMAT_KEY = 'answer-time-format';

export type AppTheme = 'energetic' | 'sunset' | 'editorial' | 'aqua';
export type TimeFormat = 'MINUTES' | 'HOURS_MINUTES';

export const APP_THEMES: { id: AppTheme; label: string; swatch: string }[] = [
  { id: 'energetic', label: 'Energetic',       swatch: '#0FB7A6' },
  { id: 'sunset',    label: 'Royal Sunset',    swatch: '#F76B3C' },
  { id: 'editorial', label: 'Coral Editorial', swatch: '#FF6B5E' },
  { id: 'aqua',      label: 'Aqua Pop',        swatch: '#22B7E6' },
];

/**
 * Temas do Design System "Energetic Premium":
 * - 4 paletas via atributo `data-theme` no <html> (tokens em styles.scss);
 * - modo escuro via classe `dark` no <html>, componível com qualquer paleta.
 * Ambos aplicados no documentElement para os aliases de CSS variables do :root
 * reagirem no mesmo elemento. Persistência em localStorage; a preferência
 * darkMode também vive no backend (user_preferences).
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {

  darkMode = signal<boolean>(localStorage.getItem(DARK_KEY) === '1');
  theme = signal<AppTheme>(this.readStoredTheme());

  /**
   * Alto contraste (client-side): aplica a classe `high-contrast` no <html> e
   * persiste em localStorage. TODO backend: campo ainda não existe em
   * user_preferences — quando existir, sincronizar como o darkMode.
   */
  highContrast = signal<boolean>(localStorage.getItem(CONTRAST_KEY) === '1');

  /**
   * Formato de duração exibido no simulado (cronômetro e chips de tempo): "MINUTES" (ex: 80min)
   * ou "HOURS_MINUTES" (ex: 1h 20min). Cache local (leitura instantânea, sem round-trip) + sync
   * com `user_preferences` no backend, no mesmo padrão do darkMode.
   */
  timeFormat = signal<TimeFormat>(this.readStoredTimeFormat());

  // SSG/AdSense: os effects abaixo tocam `document` cru — no prerender (servidor) não há DOM global,
  // então ficam inertes. Sem isto, o erro abortava a renderização e o HTML saía vazio.
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));

  constructor() {
    effect(() => {
      const dark = this.darkMode();
      if (!this.isBrowser) return;
      document.documentElement.classList.toggle('dark', dark);
      document.body.classList.toggle('dark', dark); // compat com estilos legados
      localStorage.setItem(DARK_KEY, dark ? '1' : '0');
    });

    effect(() => {
      const hc = this.highContrast();
      if (!this.isBrowser) return;
      document.documentElement.classList.toggle('high-contrast', hc);
      localStorage.setItem(CONTRAST_KEY, hc ? '1' : '0');
    });

    effect(() => {
      const theme = this.theme();
      if (!this.isBrowser) return;
      if (theme === 'energetic') {
        delete document.documentElement.dataset['theme'];
      } else {
        document.documentElement.dataset['theme'] = theme;
      }
      localStorage.setItem(THEME_KEY, theme);
    });

    effect(() => {
      localStorage.setItem(TIME_FORMAT_KEY, this.timeFormat());
    });
  }

  private readStoredTheme(): AppTheme {
    const stored = localStorage.getItem(THEME_KEY) as AppTheme | null;
    return stored && APP_THEMES.some(t => t.id === stored) ? stored : 'energetic';
  }

  private readStoredTimeFormat(): TimeFormat {
    const stored = localStorage.getItem(TIME_FORMAT_KEY);
    return stored === 'HOURS_MINUTES' ? 'HOURS_MINUTES' : 'MINUTES';
  }

  setTimeFormat(format: TimeFormat): void {
    this.timeFormat.set(format);
  }

  set(dark: boolean): void {
    this.darkMode.set(dark);
  }

  toggle(): void {
    this.darkMode.update(v => !v);
  }

  setTheme(theme: AppTheme): void {
    this.theme.set(theme);
  }

  toggleHighContrast(): void {
    this.highContrast.update(v => !v);
  }
}
