import { Component, inject } from '@angular/core';
import { APP_THEMES, ThemeService } from '../../../core/services/theme.service';

/** Switcher flutuante de tema (Design System §5) — fixo embaixo-centro. */
@Component({
  selector: 'app-theme-switch',
  standalone: true,
  template: `
    <div class="theme-switch" role="radiogroup" aria-label="Tema do aplicativo">
      @for (t of themes; track t.id) {
        <button type="button" class="ts-dot" role="radio"
                [attr.aria-checked]="theme.theme() === t.id"
                [class.active]="theme.theme() === t.id"
                [style.background]="t.swatch"
                [title]="t.label"
                (click)="theme.setTheme(t.id)"></button>
      }
    </div>
  `,
  styles: [`
    .theme-switch {
      position: fixed; bottom: 18px; left: 50%; transform: translateX(-50%);
      z-index: 60; display: flex; gap: 10px; padding: 9px 13px;
      background: color-mix(in srgb, var(--surface) 82%, transparent);
      backdrop-filter: blur(10px);
      border: 1px solid var(--line-2); border-radius: 999px;
      box-shadow: var(--sh-soft);
    }
    .ts-dot {
      width: 20px; height: 20px; border-radius: 50%; cursor: pointer;
      border: 2px solid var(--surface);
      box-shadow: 0 0 0 1px var(--line-2);
      transition: transform 0.15s ease, box-shadow 0.15s ease;
    }
    .ts-dot:hover { transform: scale(1.15); }
    .ts-dot.active { transform: scale(1.2); box-shadow: 0 0 0 2px var(--teal); }
  `],
})
export class ThemeSwitchComponent {
  theme = inject(ThemeService);
  readonly themes = APP_THEMES;
}
