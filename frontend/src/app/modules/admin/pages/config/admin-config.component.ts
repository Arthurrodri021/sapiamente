import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NotificationService } from '../../../../core/services/notification.service';
import { AdminSettingsService, AppSetting } from '../../admin-settings.service';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

/**
 * Configurações: parâmetros do sistema (app_settings reais — economia, vidas, ranking,
 * feature flags). Os anúncios ("ads.*") têm tela própria (Anúncios) e a concessão de
 * moedas/vidas fica em Planos & preços.
 */
const SECTION_TITLES: Record<string, { title: string; icon: string }> = {
  gamification: { title: 'Gamificação', icon: 'sports_esports' },
  economy:      { title: 'Economia', icon: 'paid' },
  feature:      { title: 'Recursos', icon: 'toggle_on' },
  ranking:      { title: 'Ranking', icon: 'leaderboard' },
  challenges:   { title: 'Desafios', icon: 'emoji_events' },
};

@Component({
  selector: 'app-admin-config',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminSpinnerComponent],
  templateUrl: './admin-config.component.html',
})
export class AdminConfigComponent {
  private notify = inject(NotificationService);
  private settingsApi = inject(AdminSettingsService);

  /** Parâmetros vindos do backend (sem os de anúncio) + rascunho editável (chave → valor). */
  protected settings = signal<AppSetting[]>([]);
  protected draft = signal<Record<string, string>>({});
  protected saving = signal(false);

  protected genericSettings = computed(() => this.settings());

  /** Seções da tela: parâmetros agrupados pelo prefixo da chave (só exibição). */
  protected sections = computed(() => {
    const groups = new Map<string, AppSetting[]>();
    for (const s of this.genericSettings()) {
      const prefix = s.key.split('.')[0];
      groups.set(prefix, [...(groups.get(prefix) ?? []), s]);
    }
    return [...groups.entries()].map(([prefix, items]) => ({
      prefix, items,
      title: SECTION_TITLES[prefix]?.title ?? prefix,
      icon: SECTION_TITLES[prefix]?.icon ?? 'tune',
    }));
  });

  /** Unidade exibida ao lado de um parâmetro numérico, deduzida do sufixo da chave. */
  protected unitOf(key: string): string {
    if (/_minutes$/.test(key)) return 'min';
    if (/_hours$/.test(key)) return 'h';
    if (/_seconds$/.test(key)) return 's';
    if (/_days$/.test(key)) return 'dias';
    if (/_(pct|percent)$/.test(key)) return '%';
    if (/(_cost|_coins|coins_)/.test(key)) return 'moedas';
    if (/_xp$/.test(key)) return 'XP';
    return '';
  }

  /** Há mudança não salva em algum parâmetro. */
  protected dirty = computed(() =>
    this.settings().some(s => this.draft()[s.key] !== s.value));

  constructor() {
    this.loadSettings();
  }

  private loadSettings(): void {
    this.settingsApi.list().subscribe({
      next: list => {
        const generic = list.filter(s => !s.key.startsWith('ads.'));
        this.settings.set(generic);
        const d: Record<string, string> = {};
        generic.forEach(s => (d[s.key] = s.value));
        this.draft.set(d);
      },
      error: () => this.notify.error('Não foi possível carregar as configurações.'),
    });
  }

  protected label(s: AppSetting): string {
    return s.description || s.key;
  }

  protected setValue(key: string, value: unknown): void {
    // Inputs numéricos emitem number; normaliza tudo para string (o draft é string→string).
    this.draft.update(d => ({ ...d, [key]: value == null ? '' : String(value) }));
  }

  protected setBool(key: string, checked: boolean): void {
    this.setValue(key, checked ? 'true' : 'false');
  }

  protected isTrue(key: string): boolean {
    return String(this.draft()[key] ?? '').toLowerCase() === 'true';
  }

  protected saveSettings(): void {
    const updates = this.settings()
      .filter(s => String(this.draft()[s.key] ?? '') !== s.value)
      .map(s => ({ key: s.key, value: String(this.draft()[s.key] ?? '').trim() }));
    if (!updates.length) return;

    const badInt = this.settings().some(s =>
      s.valueType === 'INT'
      && updates.some(u => u.key === s.key)
      && !/^-?\d+$/.test(String(this.draft()[s.key] ?? '').trim()));
    if (badInt) {
      this.notify.error('Há valores numéricos inválidos.');
      return;
    }

    this.saving.set(true);
    this.settingsApi.update(updates).subscribe({
      next: () => {
        this.saving.set(false);
        this.notify.success('Configurações salvas.');
        this.loadSettings();
      },
      error: () => {
        this.saving.set(false);
        this.notify.error('Falha ao salvar configurações.');
      },
    });
  }
}
