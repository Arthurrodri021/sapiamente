import { Component, OnInit, DestroyRef, inject, signal, computed } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, FormGroup, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { DecimalPipe } from '@angular/common';
import { NgApexchartsModule } from 'ng-apexcharts';
import { UserService } from '../../core/services/user.service';
import { ExamEventsService } from '../../core/services/exam-events.service';
import { AuthService } from '../../core/services/auth.service';
import { ThemeService } from '../../core/services/theme.service';
import { DEFAULT_PREFERENCES, UserPreferences, UserProfile } from '../../core/models/user.model';
import { NotificationService } from '../../core/services/notification.service';
import { PushNotificationService } from '../../core/services/push-notification.service';
import { DashboardService } from '../dashboard/dashboard.service';
import { Achievement, DashboardData, PerformanceHistoryResponse } from '../dashboard/dashboard.model';
import { RoletaService } from '../roleta/roleta.service';
import { RoletaStats } from '../roleta/roleta.model';
import { ShareButtonsComponent } from '../../shared/components/share-buttons/share-buttons.component';
import { AnimatedEmojiComponent } from '../../shared/components/animated-emoji/animated-emoji.component';
import { LottieIconComponent } from '../../shared/components/lottie-icon/lottie-icon.component';
import { MedalIconComponent } from '../../shared/components/medal-icon/medal-icon.component';
import { MascotLoaderComponent } from '../../shared/components/mascot-loader/mascot-loader.component';
import { levelProgress } from '../../core/utils/level.util';
import { AvatarTemplate, toTemplates, unlockedDate } from './avatar-templates';

function emailMatchValidator(group: AbstractControl): ValidationErrors | null {
  const a = group.get('newEmail')?.value;
  const b = group.get('confirmNewEmail')?.value;
  return a && b && a !== b ? { emailMismatch: true } : null;
}

function passwordMatchValidator(group: AbstractControl): ValidationErrors | null {
  const a = group.get('newPassword')?.value;
  const b = group.get('confirmNewPassword')?.value;
  return a && b && a !== b ? { passwordMismatch: true } : null;
}

const TIER_NAMES = ['', 'Bronze', 'Prata', 'Ouro', 'Platina', 'Diamante', 'Lendário'];

type PerfilView = 'perfil' | 'dados' | 'desempenho' | 'roleta';

/** Preferências de notificação controladas por toggle (persistem no "Salvar preferências"). */
type NotifyPrefKey = 'notifySimulados' | 'notifyStreak' | 'notifyAchievements'
  | 'notifyHearts' | 'notifyDailyChallenge' | 'notifyExams';

@Component({
  selector: 'app-perfil',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, DecimalPipe, NgApexchartsModule, LottieIconComponent, AnimatedEmojiComponent, MedalIconComponent, ShareButtonsComponent, MascotLoaderComponent],
  templateUrl: './perfil.component.html',
  styleUrl: './perfil.component.scss',
})
export class PerfilComponent implements OnInit {
  private destroyRef = inject(DestroyRef);
  private notify = inject(NotificationService);
  private examEvents = inject(ExamEventsService);
  private dashboardService = inject(DashboardService);
  private roletaService = inject(RoletaService);
  private auth = inject(AuthService);
  theme = inject(ThemeService);
  push = inject(PushNotificationService);

  profile: UserProfile | null = null;
  loading = signal(true);
  saving = false;

  activeView = signal<PerfilView>('perfil');

  // ── Evolução da roleta (#9) ──
  roletaStats = signal<RoletaStats | null>(null);
  roletaLoading = signal(false);
  private roletaLoaded = false;
  readonly areaLabels: Record<string, string> =
    { HUMANAS: 'Humanas', EXATAS: 'Exatas', LINGUAGENS: 'Linguagens', OUTROS: 'Outras' };

  /** Texto para compartilhar nível/ofensiva (#11). */
  profileShareText(): string {
    const level = this.profile?.level ?? 1;
    const streak = this.profile?.streakDays ?? 0;
    return `Estou no nível ${level} com ${streak} dia(s) de ofensiva no Sapiamente! 🔥 Bora estudar também?`;
  }
  allHistory = signal<PerformanceHistoryResponse | null>(null);
  selectedPeriod = signal(7);
  historyLoading = signal(false);
  private historyLoaded = false;

  // Dados das abas "Visão geral" e "Dados e configurações"
  dash = signal<DashboardData | null>(null);

  readonly PERIODS = [7, 15, 30, 60, 90];

  form: FormGroup;
  showEmailChangeForm = false;
  emailChangeSending = false;
  emailChangeForm: FormGroup;

  // ── Segurança ──
  passwordForm: FormGroup;
  passwordSaving = false;

  // ── Preferências ──
  prefs = signal<UserPreferences>({ ...DEFAULT_PREFERENCES });
  prefsLoaded = signal(false);
  prefsSaving = signal(false);
  showFocusPicker = signal(false);
  focusOptions = signal<{ id: string; name: string }[]>([]);

  // ── Avatar ──
  /** Coleção de ícones (liberados + bloqueados), carregada ao abrir o seletor. */
  avatarTemplates = signal<AvatarTemplate[]>([]);
  readonly unlockedTemplates = computed(() => this.avatarTemplates().filter(t => t.unlocked));
  readonly lockedAnimals = computed(() => this.avatarTemplates().filter(t => !t.unlocked && t.category !== 'SEASONAL'));
  /** Bloqueados sazonais — os da época atual primeiro. */
  readonly lockedSeasonal = computed(() => this.avatarTemplates()
    .filter(t => !t.unlocked && t.category === 'SEASONAL')
    .sort((a, b) => Number(b.inSeason) - Number(a.inSeason)));
  avatarCurrentSeason = signal<string | null>(null);
  readonly unlockedDate = unlockedDate;
  avatarCollectionLoading = signal(false);
  showTemplates = signal(false);
  applyingTemplate = signal<string | null>(null);

  // ── Conta (excluir) ──
  confirmingDelete = signal(false);

  constructor(private userService: UserService, private fb: FormBuilder) {
    this.form = this.fb.group({
      name: ['', [Validators.required, Validators.minLength(2)]],
    });

    this.emailChangeForm = this.fb.group({
      newEmail: ['', [Validators.required, Validators.email]],
      confirmNewEmail: ['', [Validators.required, Validators.email]],
      currentPassword: ['', [Validators.required]],
    }, { validators: emailMatchValidator });

    this.passwordForm = this.fb.group({
      currentPassword: ['', [Validators.required]],
      newPassword: ['', [Validators.required, Validators.minLength(8)]],
      confirmNewPassword: ['', [Validators.required]],
    }, { validators: passwordMatchValidator });
  }

  ngOnInit(): void {
    // Estado das notificações no navegador (não pede permissão — só lê/re-sincroniza).
    void this.push.init();

    this.userService.getProfile().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (data) => {
        this.profile = data;
        this.form.patchValue({ name: data.name });
        this.loading.set(false);
      },
      error: () => {
        this.notify.error('Não foi possível carregar o perfil.');
        this.loading.set(false);
      },
    });

    this.dashboardService.getDashboard().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: d => this.dash.set(d),
      error: () => { /* estatísticas opcionais — hero e formulários seguem funcionando */ },
    });

    this.loadPreferences();
  }

  setView(view: PerfilView): void {
    this.activeView.set(view);
    if (view === 'roleta' && !this.roletaLoaded) {
      this.roletaLoaded = true;
      this.roletaLoading.set(true);
      this.roletaService.getStats()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: s => { this.roletaStats.set(s); this.roletaLoading.set(false); },
          error: () => {
            this.roletaLoading.set(false);
            this.notify.error('Não foi possível carregar a evolução da roleta.');
          },
        });
    }
    if (view === 'desempenho' && !this.historyLoaded) {
      this.historyLoaded = true;
      this.historyLoading.set(true);
      this.dashboardService.getPerformanceHistory()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: data => {
            this.allHistory.set(data);
            this.historyLoading.set(false);
            const firstEnabled = this.PERIODS.find(p => this.enabledPeriods()[p]);
            if (firstEnabled) this.selectedPeriod.set(firstEnabled);
          },
          error: () => {
            this.historyLoading.set(false);
            this.notify.error('Não foi possível carregar o histórico de desempenho.');
          },
        });
    }
  }

  // ── Gráfico ────────────────────────────────────────────────────────────────

  // Períodos habilitados: um período está ativo se há dados exclusivos nele
  // (além do que o período anterior já cobre). Assim "30d" só habilita quando
  // há simulados entre 15 e 30 dias atrás, o que vai acontecendo com o tempo.
  enabledPeriods = computed<Record<number, boolean>>(() => {
    const pts = this.allHistory()?.points ?? [];
    const MS = 86_400_000;
    const now = Date.now();
    const result: Record<number, boolean> = {};
    this.PERIODS.forEach((days, idx) => {
      const prevDays = idx > 0 ? this.PERIODS[idx - 1] : 0;
      result[days] = pts.some(p => {
        const age = (now - new Date(p.finishedAt).getTime()) / MS;
        return age >= prevDays && age <= days;
      });
    });
    return result;
  });

  // Pontos filtrados pelo período selecionado
  filteredPoints = computed(() => {
    const pts = this.allHistory()?.points ?? [];
    const cutoff = Date.now() - this.selectedPeriod() * 86_400_000;
    return pts.filter(p => new Date(p.finishedAt).getTime() >= cutoff);
  });

  // Tendência calculada sobre os pontos filtrados
  filteredTrend = computed<'IMPROVING' | 'STABLE' | 'DECLINING'>(() => {
    const pts = this.filteredPoints();
    if (pts.length < 4) return 'STABLE';
    const mid = Math.floor(pts.length / 2);
    const first = pts.slice(0, mid).reduce((s, p) => s + p.percentage, 0) / mid;
    const second = pts.slice(mid).reduce((s, p) => s + p.percentage, 0) / (pts.length - mid);
    if (second > first + 5) return 'IMPROVING';
    if (second < first - 5) return 'DECLINING';
    return 'STABLE';
  });

  chartSeries = computed(() => [{
    name: 'Acertos (%)',
    data: this.filteredPoints().map(p => Math.round(p.percentage * 10) / 10),
  }]);

  chartXAxis = computed(() => ({
    categories: this.filteredPoints().map(p => this.formatDate(p.finishedAt)),
    labels: { rotate: -30, style: { fontSize: '11px', fontFamily: 'Roboto, sans-serif' } },
    axisBorder: { show: false },
    axisTicks: { show: false },
  }));

  readonly chartOptions = {
    chart: { type: 'area' as const, height: 260, toolbar: { show: false }, zoom: { enabled: false } },
    stroke: { curve: 'smooth' as const, width: 2 },
    fill: { type: 'gradient', gradient: { shadeIntensity: 1, opacityFrom: 0.35, opacityTo: 0.05, stops: [0, 100] } },
    dataLabels: { enabled: false },
    colors: ['#087B7D'],
    yaxis: { min: 0, max: 100, labels: { formatter: (v: number) => v + '%', style: { fontSize: '11px' } } },
    grid: { borderColor: '#e0e8e7', strokeDashArray: 4 },
    tooltip: { y: { formatter: (v: number) => v.toFixed(1) + '%' } },
    markers: { size: 4, colors: ['#087B7D'], strokeColors: '#fff', strokeWidth: 2 },
  };

  get hasHistory(): boolean {
    return this.filteredPoints().length >= 2;
  }

  /** Data de desbloqueio da conquista formatada (dd/mm/aaaa). */
  achievementDate(iso: string | null): string {
    if (!iso) return '';
    const d = new Date(iso);
    return isNaN(d.getTime()) ? '' : d.toLocaleDateString('pt-BR');
  }

  get trendLabel(): string {
    const map: Record<string, string> = { IMPROVING: '↑ Em melhora', STABLE: '→ Estável', DECLINING: '↓ Queda detectada' };
    return map[this.filteredTrend()] ?? '→ Estável';
  }

  get trendClass(): string {
    const map: Record<string, string> = { IMPROVING: 'trend-up', STABLE: 'trend-stable', DECLINING: 'trend-down' };
    return map[this.filteredTrend()] ?? 'trend-stable';
  }

  get avgPerformance(): number {
    const pts = this.filteredPoints();
    if (!pts.length) return 0;
    return Math.round(pts.reduce((s, p) => s + p.percentage, 0) / pts.length * 10) / 10;
  }

  formatDate(iso: string | null): string {
    if (!iso) return '—';
    const d = new Date(iso);
    return `${String(d.getDate()).padStart(2, '0')}/${String(d.getMonth() + 1).padStart(2, '0')}`;
  }

  // ── Hero / Visão geral ──────────────────────────────────────────────────────

  get avatarUrl(): string | null {
    return this.userService.avatarUrl();
  }

  get initials(): string {
    const name = this.profile?.name ?? '';
    return name.split(/\s+/).filter(Boolean).slice(0, 2)
      .map(p => p.charAt(0).toUpperCase()).join('') || '?';
  }

  get tierName(): string {
    const lvl = this.profile?.level ?? 1;
    return TIER_NAMES[Math.min(lvl, TIER_NAMES.length - 1)] ?? 'Bronze';
  }

  /** Progresso de nível: backend quando disponível, curva de fallback caso contrário. */
  private get progress() {
    return levelProgress(this.profile?.xp ?? 0, this.profile?.levelThreshold, this.profile?.xpToNextLevel);
  }

  get isMaxLevel(): boolean {
    return this.profile != null && this.progress.isMaxLevel;
  }

  /** XP acumulado dentro do nível atual. */
  get xpInLevel(): number {
    return this.progress.xpInLevel;
  }

  /** Tamanho do degrau do nível atual (usado no rótulo "x / y XP"). */
  get levelThreshold(): number {
    return this.progress.levelThreshold;
  }

  get xpPercent(): number {
    if (!this.profile) return 0;
    return this.progress.percent;
  }

  /** Medalha em hover (tooltip flutuante posicionado por JS — escapa o scroll do card). */
  hoveredMedal = signal<Achievement | null>(null);
  hoverPos = signal<{ x: number; y: number }>({ x: 0, y: 0 });

  onMedalHover(a: Achievement, ev: MouseEvent): void {
    const el = ev.currentTarget as HTMLElement;
    const r = el.getBoundingClientRect();
    this.hoverPos.set({ x: r.left + r.width / 2, y: r.top });
    this.hoveredMedal.set(a);
  }

  onMedalLeave(): void {
    this.hoveredMedal.set(null);
  }

  /** Medalhas para a grade: desbloqueadas primeiro, por data (mais recente na frente); depois as bloqueadas. */
  get sortedAchievements(): Achievement[] {
    return [...(this.dash()?.achievements ?? [])].sort((a, b) => {
      if (a.unlocked !== b.unlocked) return a.unlocked ? -1 : 1;
      if (a.unlocked && b.unlocked) return (b.unlockedAt ?? '').localeCompare(a.unlockedAt ?? '');
      return 0;
    });
  }

  /** Conquistas recentes: só desbloqueadas, da mais recente para a mais antiga. */
  get recentAchievements(): Achievement[] {
    return (this.dash()?.achievements ?? [])
      .filter(a => a.unlocked)
      .sort((a, b) => (b.unlockedAt ?? '').localeCompare(a.unlockedAt ?? ''));
  }

  get unlockedAchievements() {
    return (this.dash()?.achievements ?? []).filter(a => a.unlocked);
  }

  /**
   * Medalha em destaque (brilho): a primeira desbloqueada da grade.
   * O backend ainda não expõe `unlockedAt`, então usamos a ordem da lista.
   */
  get highlightedMedalCode(): string | null {
    return this.recentAchievements[0]?.code ?? null;
  }

  get totalAchievements(): number {
    return this.dash()?.achievements?.length ?? 0;
  }

  // ── Estatísticas resumidas (aba Dados) ─────────────────────────────────────

  get studyHoursLabel(): string {
    const secs = this.dash()?.summary?.totalStudySeconds ?? 0;
    const hours = secs / 3600;
    if (hours < 1) return `${Math.round(secs / 60)} min`;
    return `${(Math.round(hours * 10) / 10).toString().replace('.', ',')} h`;
  }

  get longestStreak(): number {
    return Math.max(this.dash()?.user?.longestStreak ?? 0, this.profile?.streakDays ?? 0);
  }

  // ── Avatar (apenas avatares padrão; upload de arquivo foi removido da UI) ───

  /** Abre o popup de datas de prova no modo "escolher provas". */
  editMyExams(): void {
    this.examEvents.openEditor();
  }

  toggleTemplates(): void {
    this.showTemplates.update(v => !v);
    if (this.showTemplates()) this.loadAvatarCollection();
  }

  /** (Re)carrega a coleção: os iniciais + os ganhos no prêmio diário ficam liberados. */
  loadAvatarCollection(): void {
    this.avatarCollectionLoading.set(true);
    this.userService.getAvatarCollection()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: c => {
          this.avatarTemplates.set(toTemplates(c));
          this.avatarCurrentSeason.set(c.currentSeasonLabel);
          this.avatarCollectionLoading.set(false);
        },
        error: () => this.avatarCollectionLoading.set(false),
      });
  }

  /** Aplica um avatar de template como foto de perfil (reaproveita o upload de avatar). */
  applyTemplate(template: AvatarTemplate): void {
    if (this.applyingTemplate()) return;
    if (!template.unlocked) {
      this.notify.info(`${template.label} está bloqueado. ${template.howToUnlock ?? 'Ganhe no prêmio diário.'}`);
      return;
    }
    this.applyingTemplate.set(template.id);
    this.userService.uploadTemplateAvatar(template.asset, template.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.applyingTemplate.set(null);
          this.showTemplates.set(false);
          this.notify.success('Avatar atualizado!');
        },
        error: (err) => {
          this.applyingTemplate.set(null);
          this.notify.error(err?.error?.message ?? 'Não foi possível aplicar o avatar.');
        },
      });
  }

  // ── Segurança ───────────────────────────────────────────────────────────────

  changePassword(): void {
    if (this.passwordForm.invalid || this.passwordSaving) return;
    this.passwordSaving = true;
    const { currentPassword, newPassword } = this.passwordForm.value;
    this.userService.changePassword({ currentPassword, newPassword })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.passwordSaving = false;
          this.passwordForm.reset();
          // O servidor encerrou todas as sessões; guarda o par novo para continuar logado aqui.
          if (res?.accessToken && res?.refreshToken) {
            this.auth.replaceTokens(res.accessToken, res.refreshToken);
          }
          this.notify.success('Senha alterada com sucesso! Outras sessões foram encerradas.');
        },
        error: (err) => {
          this.passwordSaving = false;
          this.notify.error(err.error?.message ?? 'Não foi possível alterar a senha.');
        },
      });
  }

  // ── Preferências ────────────────────────────────────────────────────────────

  private loadPreferences(): void {
    this.userService.getPreferences().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: p => {
        // O tema ativo no momento vence: se o usuário ligou o modo escuro e o
        // servidor ainda não sabia (resposta antiga/concorrente), sincroniza o
        // servidor em vez de desligar o tema.
        const activeDark = this.theme.darkMode();
        this.prefs.set({ ...p, darkMode: activeDark });
        this.prefsLoaded.set(true);
        this.theme.setTimeFormat(p.timeFormat);
        if (p.darkMode !== activeDark) {
          this.persistPreferencesSilently();
        }
      },
      error: () => this.prefsLoaded.set(true),
    });

    this.roletaService.getTrilhas().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: trilhas => this.focusOptions.set(trilhas.map(t => ({ id: t.id, name: t.name }))),
      error: () => { /* picker fica vazio */ },
    });
  }

  togglePref(key: NotifyPrefKey): void {
    this.prefs.update(p => ({ ...p, [key]: !p[key] }));
  }

  /** Liga/desliga o push neste navegador (switch no padrão dos demais). */
  togglePush(): void {
    if (this.push.busy()) return;
    if (this.push.subscribed()) void this.disablePush();
    else void this.enablePush();
  }

  /** Ativa o push neste navegador. Chamado no clique (o navegador exige gesto do usuário). */
  async enablePush(): Promise<void> {
    const result = await this.push.enable();
    switch (result) {
      case 'subscribed':
        this.notify.success('Notificações ativadas neste navegador!');
        break;
      case 'denied':
        this.notify.error('As notificações foram bloqueadas no navegador.');
        break;
      case 'dismissed':
        this.notify.info('Tudo bem! Você pode ativar as notificações quando quiser.');
        break;
      case 'disabled':
        this.notify.error('As notificações estão indisponíveis no momento.');
        break;
      case 'unsupported':
        this.notify.error('Este navegador não suporta notificações.');
        break;
      default:
        this.notify.error('Não foi possível ativar as notificações. Tente novamente.');
    }
  }

  async disablePush(): Promise<void> {
    await this.push.disable();
    this.notify.success('Notificações desativadas neste navegador.');
  }

  toggleDarkMode(): void {
    this.prefs.update(p => ({ ...p, darkMode: !p.darkMode }));
    this.theme.set(this.prefs().darkMode);
    // Modo escuro persiste imediatamente (não depende do botão "Salvar preferências")
    this.persistPreferencesSilently();
  }

  /**
   * Alto contraste: preferência client-side (localStorage via ThemeService).
   * TODO backend: campo não existe em user_preferences — não persiste no servidor.
   */
  toggleHighContrast(): void {
    this.theme.toggleHighContrast();
  }

  /** Formato de duração no simulado — persiste imediatamente, como o modo escuro. */
  setTimeFormat(format: 'MINUTES' | 'HOURS_MINUTES'): void {
    this.prefs.update(p => ({ ...p, timeFormat: format }));
    this.theme.setTimeFormat(format);
    this.persistPreferencesSilently();
  }

  /** Frequência do resumo de evolução por e-mail — segue o botão "Salvar preferências". */
  setDigestFrequency(freq: 'WEEKLY' | 'MONTHLY'): void {
    this.prefs.update(p => ({ ...p, digestFrequency: freq }));
  }

  /** Salva as preferências no backend sem toast — usado pelo auto-save do tema. */
  private persistPreferencesSilently(): void {
    this.userService.savePreferences(this.prefs()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: saved => this.prefs.set(saved),
      error: () => this.notify.error('Não foi possível salvar o modo escuro no servidor.'),
    });
  }

  setQuestionsPerExam(value: string): void {
    const n = Math.max(5, Math.min(180, Number(value) || 45));
    this.prefs.update(p => ({ ...p, questionsPerExam: n }));
  }

  setDifficulty(diff: 'EASY' | 'MEDIUM' | 'HARD'): void {
    this.prefs.update(p => ({ ...p, defaultDifficulty: diff }));
  }

  toggleFocusSubject(id: string): void {
    this.prefs.update(p => {
      const set = new Set(p.focusSubjects);
      set.has(id) ? set.delete(id) : set.add(id);
      return { ...p, focusSubjects: [...set] };
    });
  }

  isFocusSelected(id: string): boolean {
    return this.prefs().focusSubjects.includes(id);
  }

  savePreferences(): void {
    if (this.prefsSaving()) return;
    this.prefsSaving.set(true);
    this.userService.savePreferences(this.prefs()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: saved => {
        this.prefs.set(saved);
        this.prefsSaving.set(false);
        this.theme.set(saved.darkMode);
        this.theme.setTimeFormat(saved.timeFormat);
        this.notify.success('Preferências salvas!');
      },
      error: (err) => {
        this.prefsSaving.set(false);
        this.notify.error(err.error?.message ?? 'Não foi possível salvar as preferências.');
      },
    });
  }

  // ── Perfil ─────────────────────────────────────────────────────────────────

  save(): void {
    if (this.form.invalid || this.saving) return;
    this.saving = true;
    this.userService.updateProfile(this.form.value).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (data) => {
        this.profile = data;
        this.saving = false;
        this.notify.success('Perfil atualizado com sucesso!');
      },
      error: () => {
        this.saving = false;
        this.notify.error('Não foi possível salvar as alterações. Tente novamente.');
      },
    });
  }

  toggleEmailChangeForm(): void {
    this.showEmailChangeForm = !this.showEmailChangeForm;
    if (!this.showEmailChangeForm) this.emailChangeForm.reset();
  }

  requestEmailChange(): void {
    if (this.emailChangeForm.invalid || this.emailChangeSending) return;
    this.emailChangeSending = true;
    const { newEmail, currentPassword } = this.emailChangeForm.value;
    this.userService.requestEmailChange({ newEmail, currentPassword })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.emailChangeSending = false;
          this.showEmailChangeForm = false;
          this.emailChangeForm.reset();
          this.notify.success('Link de verificação enviado. Verifique a caixa de entrada do novo endereço.');
        },
        error: (err) => {
          this.emailChangeSending = false;
          this.notify.error(err.error?.message ?? 'Não foi possível enviar o link. Tente novamente.');
        },
      });
  }

  // ── Conta ───────────────────────────────────────────────────────────────────

  logout(): void {
    this.auth.logout();
  }

  startDeleteAccount(): void {
    this.confirmingDelete.set(true);
  }

  abortDeleteAccount(): void {
    this.confirmingDelete.set(false);
  }

  /** Exclui a conta (irreversível) e desloga em seguida. */
  confirmDeleteAccount(): void {
    this.confirmingDelete.set(false);
    this.userService.deleteAccount().subscribe({
      next: () => {
        this.notify.success('Sua conta foi excluída.');
        this.auth.logout();
      },
      error: () => this.notify.error('Não foi possível excluir a conta. Tente novamente.'),
    });
  }

  get planLabel(): string {
    const labels: Record<string, string> = {
      'free': 'Gratuito',
      'premium-monthly': 'Premium Mensal',
      'premium-annual': 'Premium Anual',
    };
    return labels[this.profile?.plan ?? 'free'] ?? 'Gratuito';
  }

  get isPremium(): boolean {
    return this.profile != null && this.profile.plan !== 'free';
  }
}
