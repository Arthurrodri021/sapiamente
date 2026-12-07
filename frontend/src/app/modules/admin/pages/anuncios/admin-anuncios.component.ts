import { Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NotificationService } from '../../../../core/services/notification.service';
import { AdminSettingsService, AppSetting } from '../../admin-settings.service';
import { AdsConfigService } from '../../../../core/services/ads-config.service';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

/** Chave geral dos anúncios (botão liga/desliga do card "Anúncios"). */
const ADS_MASTER_KEY = 'ads.enabled';

/** Opções por plataforma (as chaves vêm das migrations V82, V84, V85, V87 e V104). */
const ADS_GROUPS: { title: string; icon: string; platformKey: string; switches: { key: string; label: string }[]; numbers: { key: string; label: string }[] }[] = [
  {
    title: 'Web (AdSense)', icon: 'language', platformKey: 'ads.web.enabled',
    switches: [
      { key: 'ads.web.banner_enabled', label: 'Banner na página' },
      { key: 'ads.web.sidebar_enabled', label: 'Coluna lateral (Trilha)' },
      { key: 'ads.web.vignette_enabled', label: 'Vinheta (Trilha, simulado e desafios)' },
    ],
    numbers: [
      { key: 'ads.web.trilha_vignette_every', label: 'Vinheta na Trilha a cada N questões' },
      { key: 'ads.web.vignette_skip_seconds', label: 'Segundos até poder fechar a vinheta' },
    ],
  },
  {
    title: 'App (AdMob)', icon: 'smartphone', platformKey: 'ads.app.enabled',
    switches: [
      { key: 'ads.app.banner_enabled', label: 'Banner na tela Início' },
      { key: 'ads.app.rewarded_enabled', label: 'Premiado (power-up, simulado grátis, ver nota)' },
      { key: 'ads.app.interstitial_enabled', label: 'Intersticiais (todos: simulado, Trilha e desafios)' },
      { key: 'ads.app.simulado_start_interstitial_enabled', label: 'Intersticial ao abrir o simulado' },
      { key: 'ads.app.simulado_end_interstitial_enabled', label: 'Intersticial ao concluir o simulado' },
      { key: 'ads.app.simulado_pause_interstitial_enabled', label: 'Intersticial ao pausar/sair do simulado' },
      { key: 'ads.app.powerup_use_rewarded_enabled', label: 'Vídeo premiado ao usar um power-up' },
      { key: 'ads.app.hearts_rewarded_enabled', label: 'Vídeo premiado para ganhar corações (quando acabam)' },
    ],
    numbers: [
      { key: 'ads.app.trilha_first_ad_after_questions', label: 'Trilha: 1º anúncio após N questões (0 = desliga)' },
      { key: 'ads.app.trilha_first_ad_after_minutes', label: 'Trilha: 1º anúncio após N minutos (0 = desliga)' },
      { key: 'ads.app.trilha_interstitial_minutes', label: 'Trilha: depois do 1º, anúncio a cada N minutos (0 = desliga)' },
      { key: 'ads.app.trilha_interstitial_every', label: 'Trilha: depois do 1º, anúncio a cada N questões (0 = desliga)' },
      { key: 'ads.app.review_interstitial_every', label: 'Revisar meus erros: anúncio a cada N questões (0 = desliga)' },
      { key: 'ads.reward.simulado_start_daily_limit', label: 'Simulados grátis por anúncio por dia' },
      { key: 'ads.reward.trilha_coins', label: 'Moedas do intersticial premiado da Trilha' },
      { key: 'ads.reward.trilha_daily_limit', label: 'Recompensas da Trilha por anúncio por dia' },
      { key: 'ads.reward.hearts_amount', label: 'Corações ganhos por vídeo' },
      { key: 'ads.reward.hearts_cooldown_minutes', label: 'Minutos entre um vídeo de corações e o próximo' },
    ],
  },
];

/** App ID do AdMob — fixo no AndroidManifest do app (trocar exige nova versão do app). */
const ADMOB_APP_ID = 'ca-app-pub-5142653450969334~5407214190';

/** ID de bloco do AdMob (mesma regra do backend). O App ID usa "~" e não é aceito aqui. */
const AD_UNIT_ID = /^ca-app-pub-\d{16}\/\d{10}$/;

/** Blocos do AdMob por ponto de exibição no app (chaves das migrations V84 e V85). */
const ADMOB_UNITS: { key: string; label: string; format: string; where: string; optional?: boolean }[] = [
  { key: 'ads.app.unit.banner_home', label: 'Banner da tela Início', format: 'Banner', where: 'Início' },
  { key: 'ads.app.unit.simulado_start_interstitial', label: 'Início do simulado', format: 'Intersticial', where: 'Ao abrir o simulado, antes do cronômetro' },
  { key: 'ads.app.unit.simulado_result_interstitial', label: 'Fim do simulado', format: 'Intersticial', where: 'Ao concluir o simulado, antes do resultado' },
  { key: 'ads.app.unit.challenge_interstitial', label: 'Início dos desafios', format: 'Intersticial', where: 'Desafio Diário, Morte Súbita e Maratona' },
  { key: 'ads.app.unit.simulado_rewarded', label: 'Premiado do simulado', format: 'Premiado', where: 'Começar grátis e liberar a nota (Free)' },
  { key: 'ads.app.unit.trilha_rewarded_interstitial', label: 'Trilha (por tempo / questões)', format: 'Intersticial premiado', where: 'Entre questões da Trilha, com tela de introdução' },
  { key: 'ads.app.unit.powerup_rewarded', label: 'Dobrar power-up', format: 'Premiado', where: 'Level-up da Trilha' },
  { key: 'ads.app.unit.trilha_start_interstitial', label: 'Trilha (por tempo / questões)', format: 'Intersticial', where: 'Entre questões da Trilha, se o premiado não carregou' },
  { key: 'ads.app.unit.powerup_use_rewarded', label: 'Usar power-up', format: 'Premiado', where: 'Ao usar um power-up na Trilha' },
  { key: 'ads.app.unit.hearts_rewarded', label: 'Corações por vídeo', format: 'Premiado', where: 'Quando os corações acabam (Free)' },
  { key: 'ads.app.unit.review_interstitial', label: 'Revisar meus erros', format: 'Intersticial', where: 'Entre questões da revisão (vazio = usa o bloco da Trilha)', optional: true },
];

/** Bloco que pode ficar vazio (o backend reaproveita outro bloco do mesmo formato). */
function isOptionalUnit(key: string): boolean {
  return ADMOB_UNITS.some(u => u.key === key && u.optional);
}

/**
 * Anúncios: liga/desliga geral, formatos por plataforma (web e app) e os IDs dos blocos do
 * AdMob. Edita as chaves "ads.*" de app_settings — as demais ficam em Configurações.
 */
@Component({
  selector: 'app-admin-anuncios',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminSpinnerComponent],
  templateUrl: './admin-anuncios.component.html',
})
export class AdminAnunciosComponent {
  private notify = inject(NotificationService);
  private settingsApi = inject(AdminSettingsService);
  private adsConfig = inject(AdsConfigService);

  /** Só as chaves de anúncio + rascunho editável (chave → valor). */
  protected settings = signal<AppSetting[]>([]);
  protected draft = signal<Record<string, string>>({});
  protected saving = signal(false);
  protected savingMaster = signal(false);

  protected readonly adsGroups = ADS_GROUPS;
  protected readonly admobUnits = ADMOB_UNITS;
  protected readonly admobAppId = ADMOB_APP_ID;
  protected adsLoaded = computed(() => this.settings().some(s => s.key === ADS_MASTER_KEY));
  protected adsOn = computed(() => {
    const s = this.settings().find(x => x.key === ADS_MASTER_KEY);
    return String(s?.value ?? '').toLowerCase() === 'true';
  });

  /** Há mudança não salva em algum parâmetro. */
  protected dirty = computed(() =>
    this.settings().some(s => this.draft()[s.key] !== s.value));

  constructor() {
    this.loadSettings();
  }

  private loadSettings(): void {
    this.settingsApi.list().subscribe({
      next: list => {
        const ads = list.filter(s => s.key.startsWith('ads.'));
        this.settings.set(ads);
        const d: Record<string, string> = {};
        ads.forEach(s => (d[s.key] = s.value));
        this.draft.set(d);
      },
      error: () => this.notify.error('Não foi possível carregar as configurações de anúncios.'),
    });
  }

  /** Botão liga/desliga geral dos anúncios — salva na hora (sem passar pelo "Salvar"). */
  protected toggleAds(on: boolean): void {
    this.savingMaster.set(true);
    this.settingsApi.update([{ key: ADS_MASTER_KEY, value: on ? 'true' : 'false' }]).subscribe({
      next: () => {
        this.savingMaster.set(false);
        this.notify.success(on ? 'Anúncios ligados.' : 'Anúncios desligados em todo o sistema.');
        this.loadSettings();
        this.adsConfig.reload();
      },
      error: () => {
        this.savingMaster.set(false);
        this.notify.error('Falha ao alterar os anúncios.');
      },
    });
  }

  protected setValue(key: string, value: unknown): void {
    // Inputs numéricos emitem number; normaliza tudo para string (o draft é string→string).
    this.draft.update(d => ({ ...d, [key]: value == null ? '' : String(value) }));
  }

  protected setBool(key: string, checked: boolean): void {
    this.setValue(key, checked ? 'true' : 'false');
  }

  /** O rascunho do bloco está num formato aceito pelo AdMob (vazio só vale em bloco opcional). */
  protected unitValid(key: string): boolean {
    const v = String(this.draft()[key] ?? '').trim();
    return AD_UNIT_ID.test(v) || (v === '' && isOptionalUnit(key));
  }

  protected isTrue(key: string): boolean {
    return String(this.draft()[key] ?? '').toLowerCase() === 'true';
  }

  protected saveSettings(): void {
    const updates = this.settings()
      .filter(s => String(this.draft()[s.key] ?? '') !== s.value)
      .map(s => ({ key: s.key, value: String(this.draft()[s.key] ?? '').trim() }));
    if (!updates.length) return;

    const badUnit = updates.find(u => u.key.startsWith('ads.app.unit.') && !AD_UNIT_ID.test(u.value)
      && !(u.value === '' && isOptionalUnit(u.key)));
    if (badUnit) {
      const unit = ADMOB_UNITS.find(x => x.key === badUnit.key);
      this.notify.error(`ID de bloco inválido em "${unit?.label ?? badUnit.key}". Use ca-app-pub-0000000000000000/0000000000.`);
      return;
    }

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
        this.notify.success('Anúncios salvos.');
        this.loadSettings();
        this.adsConfig.reload();
      },
      error: () => {
        this.saving.set(false);
        this.notify.error('Falha ao salvar os anúncios.');
      },
    });
  }
}
