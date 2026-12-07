import { NotificationService } from '../../core/services/notification.service';
import { Component, OnDestroy, OnInit, effect, inject, signal, computed } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { RoletaService } from './roleta.service';
import { SimuladosService } from '../simulados/simulados.service';
import { GuestRoletaService } from '../experimente/guest-roleta.service';
import { UserService } from '../../core/services/user.service';
import { AuthService } from '../../core/services/auth.service';
import { AchievementCelebrationService } from '../../core/services/achievement-celebration.service';
import {
  RoletaConfig, TrilhaItem, RoletaQuestion,
  SessionState, AnswerResult, SessionSummary, UnlockedAchievement,
  TrilhaProgress, PowerUpGrant, PowerUpItem
} from './roleta.model';
import { AnimatedEmojiComponent } from '../../shared/components/animated-emoji/animated-emoji.component';
import { LottieIconComponent } from '../../shared/components/lottie-icon/lottie-icon.component';
import { MedalIconComponent } from '../../shared/components/medal-icon/medal-icon.component';
import { RfComboComponent, RfComboOption } from '../../shared/components/rf-combo/rf-combo.component';
import { FormatTextPipe } from '../../shared/pipes/format-text.pipe';
import { CoachMarksComponent, CoachStep } from '../../shared/components/coach-marks/coach-marks.component';
import { ShareButtonsComponent } from '../../shared/components/share-buttons/share-buttons.component';
import { AdSlotComponent } from '../../shared/components/ad-slot/ad-slot.component';
import { AdsConfigService } from '../../core/services/ads-config.service';
import { VignetteService } from '../../core/services/vignette.service';
import { AD_SLOTS } from '../../core/config/ad-slots';
import { AnalyticsService } from '../../core/services/analytics.service';

const DIFICULDADES: RfComboOption[] = [
  { value: 'todas',   label: 'Todas',   dotClass: '' },
  { value: 'facil',   label: 'Fácil',   dotClass: 'easy' },
  { value: 'media',   label: 'Média',   dotClass: 'med' },
  { value: 'dificil', label: 'Difícil', dotClass: 'hard' },
];

type ScreenState = 'select' | 'play' | 'summary';

const DIFF_NAMES = ['EASY', 'MEDIUM', 'HARD'] as const;
const DIFF_LABELS: Record<string, string> = { EASY: 'Fácil', MEDIUM: 'Média', HARD: 'Difícil' };

function pickNextQuestion(
  questions: RoletaQuestion[],
  usedIds: Set<string>,
  diff: number
): RoletaQuestion | null {
  const offsets = [0, 1, -1];
  for (const offset of offsets) {
    const d = Math.max(0, Math.min(2, diff + offset));
    const q = questions.find(q => !usedIds.has(q.id) && q.difficulty === DIFF_NAMES[d]);
    if (q) return q;
  }
  return questions.find(q => !usedIds.has(q.id)) ?? null;
}

@Component({
  selector: 'app-roleta',
  standalone: true,
  imports: [CommonModule, RouterLink, LottieIconComponent, AnimatedEmojiComponent, MedalIconComponent, RfComboComponent, FormatTextPipe, CoachMarksComponent, ShareButtonsComponent, AdSlotComponent],
  templateUrl: './roleta.component.html',
  styleUrl: './roleta.component.scss'
})
export class RoletaComponent implements OnInit, OnDestroy {
  /** Ids dos blocos do AdSense (vazio = placeholder) — ver core/config/ad-slots.ts. */
  protected readonly adSlots = AD_SLOTS;
  private svc = inject(RoletaService);
  private analytics = inject(AnalyticsService);
  private userService = inject(UserService);
  private adsConfig = inject(AdsConfigService);
  private vignette = inject(VignetteService);
  private auth = inject(AuthService);
  private guestSvc = inject(GuestRoletaService);
  private router = inject(Router);
  private celebration = inject(AchievementCelebrationService);
  private notify = inject(NotificationService);

  /** Login tardio: visitante vê a seleção de trilhas; jogar exige conta (leva ao login). */
  get isLoggedIn(): boolean {
    return this.auth.isAuthenticated();
  }

  /** Enfileira as conquistas recém-desbloqueadas para a animação de celebração. */
  private celebrate(unlocked?: UnlockedAchievement[]): void {
    this.celebration.enqueue(unlocked);
  }

  /** Level-up: aviso no resumo + redirecionamento automático ao Início. */
  levelUpRedirect = signal(false);
  private redirectTimer: ReturnType<typeof setTimeout> | null = null;

  screen = signal<ScreenState>('select');
  trilhas = signal<TrilhaItem[]>([]);
  config = signal<RoletaConfig | null>(null);

  questions = signal<RoletaQuestion[]>([]);
  session = signal<SessionState | null>(null);
  usedIds = signal<Set<string>>(new Set());
  currentQuestion = signal<RoletaQuestion | null>(null);

  selectedOptionId = signal<string | null>(null);
  confirmed = signal(false);

  // Renderiza fórmulas |math| (MathJax) sempre que a questão exibida muda
  private mathTypeset = effect(() => {
    if (this.currentQuestion()) {
      setTimeout(() => (window as unknown as { MathJax?: { typesetPromise?: () => void } }).MathJax?.typesetPromise?.(), 0);
    }
  });
  answerResult = signal<AnswerResult | null>(null);
  summary = signal<SessionSummary | null>(null);

  showExitDialog = signal(false);
  /** Animação central de coração partido ao perder uma vida (Free). */
  showHeartBreak = signal(false);
  private heartBreakTimer: ReturnType<typeof setTimeout> | null = null;

  // ── Modal de compra de corações (Free, ao zerar as vidas) ───────────────────
  showHeartsModal = signal(false);
  buyingHearts = signal(false);
  heartsModalError = signal<string | null>(null);
  /** O que retomar após a compra: 'play' (continuar a partida) ou 'start' (iniciar a trilha pendente). */
  private heartsModalContext = signal<'play' | 'start' | null>(null);
  private pendingTrilha = signal<TrilhaItem | null>(null);
  /** Oferta escolhida no modal (só compra ao confirmar no botão). */
  selectedHeartPack = signal<'single' | 'pack' | null>(null);
  /** Contagem regressiva (segundos) até a recarga grátis, exibida no modal. */
  heartsResetSeconds = signal(0);
  private heartsResetTimer: ReturnType<typeof setInterval> | null = null;

  heartSingleCost = computed(() => this.config()?.heartSingleCost ?? 50);
  heartPackCost = computed(() => this.config()?.heartPackCost ?? 200);
  heartPackSize = computed(() => this.config()?.heartPackSize ?? 5);
  /** Desconto % do pacote sobre comprar avulso (5×avulso). 0 = sem desconto. */
  heartPackDiscount = computed(() => {
    const full = this.heartSingleCost() * this.heartPackSize();
    if (full <= 0) return 0;
    return Math.max(0, Math.round((full - this.heartPackCost()) / full * 100));
  });

  /** Saldo de moedas do usuário (header), usado para habilitar as ofertas. */
  get coins(): number {
    return this.userService.currentProfile()?.coins ?? 0;
  }

  /** Custo (moedas) da oferta selecionada. */
  get selectedHeartCost(): number {
    const p = this.selectedHeartPack();
    if (p === 'pack') return this.heartPackCost();
    if (p === 'single') return this.heartSingleCost();
    return 0;
  }

  /** Pode confirmar a compra: tem oferta escolhida, saldo suficiente e não está comprando. */
  get canBuySelected(): boolean {
    return !!this.selectedHeartPack() && this.coins >= this.selectedHeartCost && !this.buyingHearts();
  }

  /** Contagem regressiva formatada (HH:MM:SS) até a recarga grátis dos corações. */
  get heartsCountdown(): string {
    const total = Math.max(0, this.heartsResetSeconds());
    const h = Math.floor(total / 3600);
    const m = Math.floor((total % 3600) / 60);
    const s = total % 60;
    const pad = (n: number) => n.toString().padStart(2, '0');
    return `${pad(h)}:${pad(m)}:${pad(s)}`;
  }
  // ── Power-ups da Trilha ─────────────────────────────────────────────────────
  /** Inventário de power-ups (quantidade por code). */
  powerUps = signal<PowerUpItem[]>([]);
  /** Progresso do Nível da Trilha (HUD). */
  trilhaProgress = signal<TrilhaProgress | null>(null);
  /** Power-up ganho no último level-up → abre a splash de comemoração. */
  levelUpGrant = signal<PowerUpGrant | null>(null);
  /** AD (simulado) em andamento ao dobrar a recompensa. */
  doublingAd = signal(false);
  /** Power-up sendo ativado (evita duplo clique). */
  activatingPowerUp = signal<string | null>(null);
  /** Ativou "Responder a questão": correta revelada + comentário (questão resolvida pelo power-up). */
  powerUpReveal = signal<{ correctId: string; comment: string | null } | null>(null);
  /** Ativou "Remover incorretas": alternativas ocultadas nesta questão. */
  hiddenOptionIds = signal<Set<string>>(new Set());

  /** Barra de progresso do Nível da Trilha (0–100). */
  trilhaProgressPercent = computed(() => {
    const p = this.trilhaProgress();
    if (!p || p.correctNeeded <= 0) return 0;
    return Math.max(0, Math.min(100, (p.correctInLevel / p.correctNeeded) * 100));
  });

  /** Power-ups do inventário com quantidade > 0 (disponíveis para usar). */
  availablePowerUps = computed(() => this.powerUps().filter(p => p.quantity > 0));

  showDiffToast = signal(false);
  diffToastLabel = signal('');
  loading = signal(false);
  /** Questões respondidas na sessão (conta para a vinheta a cada N — config do admin). */
  adAnswerCount = signal(0);
  /** A vinheta fica pendente e aparece ao avançar para a próxima questão (nunca sobre o feedback). */
  private vignettePending = false;

  diffLabel = computed(() => DIFF_LABELS[DIFF_NAMES[this.session()?.diff ?? 0]] ?? 'Fácil');

  /** Circunferência do anel de % do resumo (r = 54). Apenas visual. */
  readonly ringCircumference = 2 * Math.PI * 54;

  /** Offset do stroke do anel de acerto conforme o % do resumo. Apenas visual. */
  ringOffset = computed(() => {
    const pct = Math.max(0, Math.min(100, this.summary()?.accuracyPercent ?? 0));
    return this.ringCircumference * (1 - pct / 100);
  });

  dynamicAchievement = computed(() => {
    const s = this.summary();
    if (!s) return null;
    const streak = s.diffStats.reduce((acc, d) => acc + d.correct, 0);
    if (s.accuracyPercent >= 80) return { code: 'precisao_95', icon: '🎯', label: 'Pontaria Afiada!', desc: '≥80% de acertos' };
    const consec5 = s.diffStats.some(d => d.correct >= 5);
    if (consec5) return { code: 'genio', icon: '🧠', label: 'Gênio!', desc: '5 ou mais acertos' };
    if (s.totalCorrect === 0 || (s.totalAnswered > 0 && s.totalCorrect / s.totalAnswered < 0.3)) {
      return { code: 'preciso_de_ajuda', icon: '🆘', label: 'Preciso de Ajuda', desc: 'Continue praticando!' };
    }
    return null;
  });

  /** Animação do herói do resumo conforme o desfecho da sessão (≥70 ouro, 40–69 prata, <40 bronze). */
  summaryAnim = computed(() => {
    const s = this.summary();
    if (!s || s.abandoned) return 'assets/lottie/star.json';
    if (s.accuracyPercent >= 70) return 'assets/lottie/trophy.json';
    if (s.accuracyPercent >= 40) return 'assets/lottie/trophy-silver.json';
    return 'assets/lottie/trophy-bronze.json';
  });

  /** Ofensiva (streak global) exibida no card da tela de seleção. Apenas visual. */
  get streakDays(): number {
    return this.userService.currentProfile()?.streakDays ?? 0;
  }

  /** Tom decorativo do topo do card de trilha (cicla pelos tokens da marca). Apenas visual. */
  trilhaTone(index: number): string {
    const tones = ['teal', 'lime', 'gold', 'violet', 'coral'];
    return tones[index % tones.length];
  }

  /** % de XP acumulado rumo ao limiar de desbloqueio de uma trilha travada (0–100). */
  unlockPercent(t: TrilhaItem): number {
    const req = t.unlockXp ?? 0;
    if (req <= 0) return 100;
    const have = req - (t.xpToUnlock ?? 0);
    return Math.max(0, Math.min(100, (have / req) * 100));
  }

  /** Rótulo PT da dificuldade — helper de template. */
  diffName(difficulty: string | undefined): string {
    return DIFF_LABELS[difficulty ?? ''] ?? 'Fácil';
  }

  /**
   * Ícone Lottie animado por matéria, resolvido por palavra-chave da disciplina
   * (acento-insensível) — cada área do ENEM ganha sua própria animação. Cobre
   * tanto as áreas amplas quanto disciplinas granulares (Física, História...).
   * Qualquer matéria sem correspondência recebe um ícone genérico animado
   * (lâmpada), em vez do livro padrão.
   */
  private static readonly SUBJECT_ANIMS: { keys: string[]; anim: string }[] = [
    { keys: ['matemat', 'geometr', 'algebr', 'aritmet', 'trigonom'], anim: 'assets/lottie/math.json' },
    // 'human'/'histor'... antes de Natureza: "Ciências Humanas" e "Ciências da
    // Natureza" compartilham "ciências"; humanas tem prioridade pelo termo próprio.
    { keys: ['human', 'histor', 'geograf', 'filosof', 'sociolog'],   anim: 'assets/lottie/planet.json' },
    { keys: ['natureza', 'fisic', 'quimic', 'biolog'],               anim: 'assets/lottie/atom.json' },
    { keys: ['linguag', 'codig', 'portugu', 'literatur', 'redac', 'ingl', 'espanh', 'lingua', 'gramatic'],
      anim: 'assets/lottie/book.json' },
  ];

  private static normalizeSubject(s: string): string {
    return (s ?? '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  }

  /** Sempre devolve um Lottie (fallback animado) — nenhuma matéria fica no emoji estático. */
  trilhaAnim(trilha: TrilhaItem): string {
    const hay = RoletaComponent.normalizeSubject(`${trilha.name} ${trilha.id} ${trilha.description}`);
    for (const m of RoletaComponent.SUBJECT_ANIMS) {
      if (m.keys.some(k => hay.includes(k))) return m.anim;
    }
    return 'assets/lottie/lightbulb.json';
  }

  // ── Filtros (Handoff Filtros da Roleta) ─────────────────────────────────────

  readonly diffOptions: RfComboOption[] = DIFICULDADES;

  /**
   * Provas disponíveis: derivadas dos tipos de prova REALMENTE presentes no
   * banco (via lista de simulados) — sem provas fictícias na combo.
   * TODO backend: GET /provas com o mapa prova→disciplinas quando a importação
   * (Fase 7) trouxer outras provas; hoje cada prova presente exibe todas as
   * trilhas (todo o conteúdo atual é ENEM).
   */
  provasDisponiveis = signal<RfComboOption[]>([{ value: 'todas', label: 'Todas' }]);
  provaOptions = computed(() => this.provasDisponiveis());

  provaFilter = signal('todas');
  diffFilter = signal<'todas' | 'facil' | 'media' | 'dificil'>('todas');
  /** Filtro de Área (pré-selecionado pela preferência do usuário na 1ª carga). */
  areaFilter = signal<'todas' | 'HUMANAS' | 'EXATAS' | 'LINGUAGENS'>('todas');
  /** Áreas presentes nas trilhas atuais — alimenta as pílulas de Área. */
  areasDisponiveis = computed(() => {
    const set = new Set(this.trilhas().map(t => t.area).filter(a => !!a));
    return (['HUMANAS', 'EXATAS', 'LINGUAGENS'] as const).filter(a => set.has(a));
  });
  areaLabels: Record<string, string> = { HUMANAS: 'Humanas', EXATAS: 'Exatas', LINGUAGENS: 'Linguagens' };

  /** Área preferida do usuário (da coleta de perfil) — pré-seleciona o filtro na 1ª carga. */
  private preferredArea = signal<string>('');
  private preferAreaApplied = false;

  /** Filtro de Seção (PD-3) — pré-selecionado pela seção do perfil na 1ª carga. */
  secaoFilter = signal<string>('todas');
  /** Seções presentes nas trilhas atuais — alimenta as pílulas de Seção. */
  secoesDisponiveis = computed(() =>
    [...new Set(this.trilhas().map(t => t.section).filter((s): s is string => !!s))]);
  secaoLabels: Record<string, string> = {
    ENEM: 'ENEM', VESTIBULAR: 'Vestibular', CONCURSO: 'Concurso', OAB: 'OAB', RESIDENCIA: 'Residência',
  };
  private preferredSection = signal<string>('');
  private preferSectionApplied = false;
  /** Tutorial guiado (coach-marks): visto? e visível agora? */
  tutorialSeen = signal(true);
  showTutorial = signal(false);
  readonly tutorialSteps: CoachStep[] = [
    { title: 'Bem-vindo à Trilha!',
      text: 'Pratique questões de forma gamificada: acerte para ganhar XP e moedas e subir de dificuldade.' },
    { target: '[data-tut="areas"]', title: 'Sua área favorita',
      text: 'As trilhas da área que você escolheu vêm primeiro. Toque em uma pílula para trocar de área quando quiser.' },
    { target: '[data-tut="trilhas"]', title: 'Escolha uma trilha',
      text: 'Cada trilha é uma matéria. Quanto mais você acerta, mais difíceis ficam as questões.' },
  ];

  /**
   * Trilhas visíveis conforme os filtros (instantâneo):
   * - Área: a trilha pertence à área selecionada;
   * - Prova: a trilha tem questões da família selecionada (examTypes do backend);
   * - Dificuldade: a trilha tem ao menos uma questão daquele nível.
   */
  trilhasVisiveis = computed(() => {
    const prova = this.provaFilter();
    const diff = this.diffFilter();
    const area = this.areaFilter();
    const secao = this.secaoFilter();
    return this.trilhas().filter(t => {
      // A Trilha Infinita abrange todas as áreas — nunca some pelo filtro de Área.
      const areaOk = t.infinite || area === 'todas' || (t.area ?? '') === area;
      const secaoOk = secao === 'todas' || (t.section ?? '') === secao;
      const provaOk = prova === 'todas'
        || (t.examTypes ?? []).some(et => et.toLowerCase() === prova);
      const diffOk = diff === 'todas'
        || (diff === 'facil'   && (t.easyCount   ?? 0) > 0)
        || (diff === 'media'   && (t.mediumCount ?? 0) > 0)
        || (diff === 'dificil' && (t.hardCount   ?? 0) > 0);
      return areaOk && secaoOk && provaOk && diffOk;
    });
  });

  /**
   * Contagem de questões exibida no card da trilha: total quando o filtro é "todas",
   * ou apenas as da dificuldade selecionada (Fácil/Média/Difícil).
   */
  visibleCount(t: TrilhaItem): number {
    switch (this.diffFilter()) {
      case 'facil':   return t.easyCount ?? 0;
      case 'media':   return t.mediumCount ?? 0;
      case 'dificil': return t.hardCount ?? 0;
      default:        return t.questionCount ?? 0;
    }
  }

  provaNome = computed(() =>
    this.provaOptions().find(p => p.value === this.provaFilter())?.label ?? 'Todas');

  /**
   * Subtítulo reativo da tela (Handoff Filtros): reage SÓ à dificuldade —
   * 'todas' = texto adaptativo; nível fixo = modo treino com o rótulo humano.
   */
  introSub = computed(() => {
    const label = this.trainModeLabel;
    return label
      ? `Modo treino: as questões virão sempre no nível ${label}.`
      : 'Escolha uma trilha e pratique no seu ritmo — quanto mais você acerta, mais difíceis as questões ficam.';
  });

  /** Modo treino: 'todas' → null (adaptativo); senão índice 0/1/2 (Fácil/Média/Difícil). */
  get fixedDiff(): number | null {
    const d = this.diffFilter();
    return d === 'todas' ? null : ['facil', 'media', 'dificil'].indexOf(d);
  }

  /** Nível usado na seleção da próxima questão: fixo (treino) ou adaptativo. */
  private effectiveDiff(sessionDiff: number): number {
    return this.fixedDiff ?? sessionDiff;
  }

  get trainModeLabel(): string | null {
    const fd = this.fixedDiff;
    return fd === null ? null : (DIFF_LABELS[DIFF_NAMES[fd]] ?? null);
  }

  private simuladosService = inject(SimuladosService);

  ngOnInit(): void {
    // Login tardio: o visitante só vê a seleção de trilhas (via endpoint público). Nada de
    // config/preferências/corações/power-ups/sessão — isso tudo exige conta.
    if (!this.isLoggedIn) {
      this.loadGuestTrilhas();
      return;
    }
    this.svc.getConfig().subscribe(c => this.config.set(c));
    this.loadPreferences();
    this.loadTrilhas();
    this.loadProvasDisponiveis();
    this.refreshHeartsCountdown();
    this.loadPowerUps();
  }

  /**
   * Carrega as disciplinas disponíveis (endpoint público) e as mapeia para cards de trilha
   * destravados — o visitante vê a seleção real; tocar numa trilha leva ao login (startTrilha).
   */
  private loadGuestTrilhas(): void {
    this.guestSvc.getSubjects().subscribe({
      next: subjects => this.trilhas.set(subjects.map(s => ({
        id: s.subject,
        name: s.name,
        description: s.description,
        emoji: s.emoji,
        questionCount: s.questionCount,
        progressPercent: 0,
        requiredLevel: 0,
        locked: false,
        hasActiveSession: false,
        area: '',
        examTypes: [],
        easyCount: 0,
        mediumCount: 0,
        hardCount: 0,
      }))),
      error: () => { /* mantém vazio (estado "nenhuma trilha") */ },
    });
  }

  /** Carrega o inventário de power-ups do usuário. */
  private loadPowerUps(): void {
    this.svc.getPowerUps().subscribe({
      next: items => this.powerUps.set(items),
      error: () => { /* mantém o inventário atual */ },
    });
  }

  /** Carrega a preferência (área favorita) e o estado do tutorial guiado. */
  private loadPreferences(): void {
    this.userService.getPreferences().subscribe({
      next: p => {
        this.preferredArea.set(p.preferredArea ?? '');
        this.preferredSection.set(p.preferredExamType ?? '');
        this.tutorialSeen.set(p.roletaTutorialSeen);
        this.applyPreferredArea();
        this.applyPreferredSection();
        this.maybeStartTutorial();
      },
      error: () => { /* mantém defaults */ },
    });
  }

  /**
   * Decisão de produto: os filtros da Trilha começam em "Todos" (não pré-selecionam a preferência).
   * A preferência de área/seção segue guardada (usada em outras telas), mas aqui o usuário vê tudo
   * por padrão. A trilha de progresso já é isolada por seção no servidor.
   */
  private applyPreferredArea(): void { /* no-op: filtro de Área começa em "Todas" */ }

  private applyPreferredSection(): void { /* no-op: filtro de Seção começa em "Todas" */ }

  /** Abre o tutorial guiado na 1ª visita (só na tela de seleção). */
  private maybeStartTutorial(): void {
    if (!this.tutorialSeen() && this.screen() === 'select') {
      this.showTutorial.set(true);
    }
  }

  /** Encerra o tutorial e persiste que já foi visto (não repete). */
  finishTutorial(): void {
    this.showTutorial.set(false);
    if (!this.tutorialSeen()) {
      this.tutorialSeen.set(true);
      this.userService.markRoletaTutorialSeen().subscribe({ error: () => {} });
    }
  }

  /** Texto para compartilhar o resultado da sessão (#11). */
  roletaShareText(s: SessionSummary): string {
    return `Consegui ${s.totalCorrect}/${s.totalAnswered} acertos na Trilha do Sapiamente! 🎯 Bora treinar também?`;
  }

  /** Lê o estado dos corações e (re)inicia a contagem global até a recarga grátis. */
  private refreshHeartsCountdown(): void {
    this.svc.getHearts().subscribe({
      next: hs => this.startHeartsCountdown(!hs.premium ? hs.secondsToReset : 0),
      error: () => { /* mantém o estado atual */ },
    });
  }

  /** Só entram na combo as provas que existem de fato no banco. */
  private loadProvasDisponiveis(): void {
    this.simuladosService.listExams().subscribe({
      next: res => {
        const tipos = [...new Set(res.items.map(e => e.examType).filter(Boolean))];
        this.provasDisponiveis.set([
          { value: 'todas', label: 'Todas' },
          ...tipos.map(t => ({ value: t.toLowerCase(), label: t })),
        ]);
      },
      error: () => { /* mantém só "Todas" */ },
    });
  }

  loadTrilhas(): void {
    this.svc.getTrilhas().subscribe(t => {
      this.trilhas.set(t);
      this.applyPreferredArea();
      this.applyPreferredSection();
    });
  }

  startTrilha(trilha: TrilhaItem): void {
    if (trilha.locked) return;
    // Login tardio: jogar a Trilha exige conta — leva ao login voltando para cá.
    if (!this.auth.requireLogin('/trilha')) return;
    // Roleta premium para usuário free: leva ao upsell de planos (distinto do lock de trilha).
    if (trilha.premiumLocked) {
      this.analytics.paywall('trilha_premium');
      this.router.navigate(['/planos'], { queryParams: { from: 'trilha_premium' } });
      return;
    }
    this.loading.set(true);

    this.svc.startSession(trilha.id).subscribe(sess => {
      this.session.set(sess);
      this.trilhaProgress.set(sess.trilhaProgress ?? null);

      // Free sem corações: oferece comprar mais corações com moedas (modal),
      // em vez de só redirecionar para Planos. A trilha fica pendente até a compra.
      if (sess.heartsBlocked) {
        this.loading.set(false);
        this.pendingTrilha.set(trilha);
        this.openHeartsModal('start');
        return;
      }

      this.enterPlay(trilha, sess);
    });
  }

  /** Carrega as questões da trilha e entra na tela de partida. */
  private enterPlay(trilha: TrilhaItem, sess: SessionState): void {
    const existingUsed = new Set<string>(sess.usedQuestionIds ?? []);
    this.usedIds.set(existingUsed);

    this.svc.getQuestions(trilha.id, Array.from(existingUsed)).subscribe(res => {
      // Nova sessão com histórico global: mostrar apenas as questões restantes
      const isNewWithHistory = existingUsed.size > 0 && sess.totalAnswered === 0;
      const pool = isNewWithHistory
        ? res.questions.filter(q => !existingUsed.has(q.id))
        : res.questions;
      const toUse = pool.length > 0 ? pool : res.questions;
      this.questions.set(toUse);
      const next = pickNextQuestion(toUse, existingUsed, this.effectiveDiff(sess.diff));
      this.currentQuestion.set(next);
      this.resetQuestionState();
      this.screen.set('play');
      this.loading.set(false);
    });
  }

  selectOption(optionId: string): void {
    if (this.confirmed() || this.powerUpReveal()) return;  // reveal = questão resolvida pelo power-up
    this.selectedOptionId.set(optionId);
  }

  confirm(): void {
    const optId = this.selectedOptionId();
    const q = this.currentQuestion();
    const sess = this.session();
    if (!optId || !q || !sess || this.confirmed()) return;

    this.confirmed.set(true);
    const prevLives = sess.livesRemaining;
    this.svc.submitAnswer(sess.sessionId, q.id, optId).subscribe({
      next: result => {
        this.answerResult.set(result);
        this.celebrate(result.unlockedAchievements);

        // Gamificação da Trilha: atualiza o HUD e, se subiu de nível, abre a splash com o power-up.
        if (result.trilhaProgress) this.trilhaProgress.set(result.trilhaProgress);
        if (result.powerUpGrant) {
          this.levelUpGrant.set(result.powerUpGrant);
          this.loadPowerUps();
        }

        // #4 Feedback imediato: XP e moedas são creditados no servidor a cada acerto —
        // recarrega o perfil para o header (moedas/XP/nível) atualizar na hora.
        this.userService.loadProfile().subscribe();

        // Perdeu um coração (Free): animação central de coração partido.
        if (!result.correct && result.livesRemaining < prevLives) {
          this.triggerHeartBreak();
        }

        // Mantém a contagem de recarga sincronizada com o servidor (premium → 0).
        this.startHeartsCountdown(result.secondsToReset);

        // Update session state from result
        this.session.update(s => s ? {
          ...s,
          diff: result.newDiff,
          consecutivos: result.streak,
          sessionXp: result.sessionXp,
          sessionCoins: result.sessionCoins,
          livesRemaining: result.livesRemaining,
          totalAnswered: result.totalAnswered,
          totalCorrect: result.totalCorrect
        } : s);

        // Mark question as used
        const used = new Set(this.usedIds());
        used.add(q.id);
        this.usedIds.set(used);

        // Show diff toast — no modo treino (nível fixo) não há escalonamento
        if (result.diffLeveled && this.fixedDiff === null) {
          const label = DIFF_LABELS[DIFF_NAMES[result.newDiff]] ?? '';
          this.diffToastLabel.set(label);
          this.showDiffToast.set(true);
          setTimeout(() => this.showDiffToast.set(false), 2500);
        }

        // Vinheta a cada N questões — SÓ plano gratuito (o VignetteService ignora Premium e
        // formato desligado no admin). Mostrada ao avançar, não por cima do gabarito.
        if (this.isFreePlan) {
          const count = this.adAnswerCount() + 1;
          this.adAnswerCount.set(count);
          if (count % this.adsConfig.trilhaVignetteEvery() === 0) {
            this.vignettePending = true;
          }
        }
      },
      error: err => this.onSubmitError(err),
    });
  }

  /**
   * Resposta recusada pelo servidor. 402 = Free sem corações (ex.: saiu da trilha e entrou de
   * novo com 0 corações): libera a questão e abre o mesmo modal de "sem corações".
   */
  private onSubmitError(err: { status?: number }): void {
    this.confirmed.set(false);
    if (err?.status === 402) {
      this.session.update(s => s ? { ...s, livesRemaining: 0, heartsBlocked: true } : s);
      this.refreshHeartsCountdown();
      this.openHeartsModal('play');
    }
  }

  nextQuestion(): void {
    // Sem corações (Free): oferece comprar mais corações antes de avançar.
    if (this.answerResult()?.livesBlocked) {
      this.openHeartsModal('play');
      return;
    }
    if (this.vignettePending) {
      this.vignettePending = false;
      this.vignette.show('trilha').then(ok => { if (ok) this.advanceToNext(); });
      return;
    }
    this.advanceToNext();
  }

  /** Avança para a próxima questão (ou resumo, se acabaram). */
  private advanceToNext(): void {
    const sess = this.session();
    if (!sess) return;

    const next = pickNextQuestion(this.questions(), this.usedIds(), this.effectiveDiff(sess.diff));
    if (next) {
      this.currentQuestion.set(next);
      this.resetQuestionState();
      this.scrollToTop();
      return;
    }

    // O lote local (limitado no servidor) se esgotou — busca um novo lote excluindo tudo que já
    // foi respondido, em vez de encerrar a sessão cedo demais. Só finaliza se o reabastecimento
    // também não trouxer nada de novo (acervo da trilha realmente esgotado).
    if (!sess.trilhaId) {
      this.doFinish();
      return;
    }
    this.svc.getQuestions(sess.trilhaId, Array.from(this.usedIds())).subscribe(res => {
      if (res.questions.length === 0) {
        this.doFinish();
        return;
      }
      this.questions.set(res.questions);
      const refilled = pickNextQuestion(res.questions, this.usedIds(), this.effectiveDiff(sess.diff));
      if (!refilled) {
        this.doFinish();
        return;
      }
      this.currentQuestion.set(refilled);
      this.resetQuestionState();
      this.scrollToTop();
    });
  }

  /**
   * Rola ao topo ao passar de questão (o enunciado da próxima começa visível, sem herdar o
   * scroll da anterior). Zera todos os candidatos a scroller: no web o container real é o
   * `<body>` (`styles.scss`: `overflow-x: hidden` + `height: 100%` faz `overflow-y` virar
   * `auto`), então `window.scrollTo` sozinho (age no `<html>`) não rolava nada.
   */
  private scrollToTop(): void {
    try { window.scrollTo({ top: 0, left: 0, behavior: 'auto' }); } catch { window.scrollTo(0, 0); }
    const scroller = document.scrollingElement as HTMLElement | null;
    if (scroller) scroller.scrollTop = 0;
    document.documentElement.scrollTop = 0;
    document.body.scrollTop = 0;
  }

  // ── Modal de compra de corações ─────────────────────────────────────────────

  private openHeartsModal(context: 'play' | 'start'): void {
    this.analytics.paywall('no_hearts');
    this.heartsModalContext.set(context);
    this.heartsModalError.set(null);
    // Pré-seleciona a melhor oferta que o saldo cobre (pacote > avulso).
    this.selectedHeartPack.set(
      this.coins >= this.heartPackCost() ? 'pack'
        : this.coins >= this.heartSingleCost() ? 'single'
        : null
    );
    // Garante a contagem ativa ao abrir (caso o cronômetro global ainda não tenha valor).
    if (this.heartsResetSeconds() <= 0) {
      const seconds = context === 'play'
        ? (this.answerResult()?.secondsToReset ?? 0)
        : (this.session()?.secondsToReset ?? 0);
      this.startHeartsCountdown(seconds);
    }
    this.showHeartsModal.set(true);
  }

  closeHeartsModal(): void {
    this.showHeartsModal.set(false);
    this.heartsModalError.set(null);
    this.selectedHeartPack.set(null);
    // Não para o cronômetro: ele segue alimentando o card da tela de seleção.
  }

  /** Apenas seleciona a oferta (a compra acontece ao confirmar no botão). */
  selectHeartPack(pack: 'single' | 'pack'): void {
    if (this.buyingHearts()) return;
    this.heartsModalError.set(null);
    this.selectedHeartPack.set(pack);
  }

  /** (Re)inicia a contagem regressiva global. seconds<=0 zera e para o cronômetro. */
  private startHeartsCountdown(seconds: number): void {
    if (this.heartsResetTimer) { clearInterval(this.heartsResetTimer); this.heartsResetTimer = null; }
    this.heartsResetSeconds.set(Math.max(0, seconds));
    if (seconds <= 0) return;
    this.heartsResetTimer = setInterval(() => {
      const left = this.heartsResetSeconds() - 1;
      if (left <= 0) {
        this.heartsResetSeconds.set(0);
        if (this.heartsResetTimer) { clearInterval(this.heartsResetTimer); this.heartsResetTimer = null; }
      } else {
        this.heartsResetSeconds.set(left);
      }
    }, 1000);
  }

  /** Confirma a compra da oferta selecionada e retoma o fluxo (continuar partida ou iniciar trilha). */
  confirmHeartsPurchase(): void {
    const pack = this.selectedHeartPack();
    if (!pack || this.buyingHearts()) return;
    this.buyingHearts.set(true);
    this.heartsModalError.set(null);

    this.svc.buyHearts(pack).subscribe({
      next: hs => {
        this.buyingHearts.set(false);
        // Atualiza header (moedas + vidas) e o estado local da sessão/resposta.
        this.userService.loadProfile().subscribe();
        this.session.update(s => s ? { ...s, livesRemaining: hs.lives, heartsBlocked: hs.blocked } : s);
        this.answerResult.update(r => r ? { ...r, livesRemaining: hs.lives, livesBlocked: hs.blocked } : r);
        this.startHeartsCountdown(hs.secondsToReset); // compra limpa a janela → para o cronômetro

        const ctx = this.heartsModalContext();
        this.closeHeartsModal();

        if (ctx === 'start') {
          const trilha = this.pendingTrilha();
          const sess = this.session();
          this.pendingTrilha.set(null);
          if (trilha && sess) {
            this.loading.set(true);
            this.enterPlay(trilha, sess);
          }
        } else if (ctx === 'play') {
          // Bloqueado ANTES de responder (402): continua na mesma questão; senão, avança.
          if (this.answerResult()) this.advanceToNext();
        }
      },
      error: err => {
        this.buyingHearts.set(false);
        this.heartsModalError.set(err?.status === 402
          ? 'Você não tem moedas suficientes. Acerte questões na Trilha ou compre moedas na loja.'
          : 'Não foi possível concluir a compra. Tente novamente.');
      },
    });
  }

  /** Recusa a compra: encerra a partida com resumo parcial (play) ou volta à lista (start). */
  declineHearts(): void {
    const ctx = this.heartsModalContext();
    this.pendingTrilha.set(null);
    this.closeHeartsModal();

    if (ctx === 'play') {
      const sess = this.session();
      if (sess) {
        this.svc.abandonSession(sess.sessionId).subscribe({
          next: sum => {
            this.summary.set(sum);
            this.screen.set('summary');
            this.celebrate(sum.unlockedAchievements);
            this.userService.loadProfile().subscribe();
          },
          error: () => this.screen.set('select'),
        });
      } else {
        this.screen.set('select');
      }
    }
    // ctx 'start' → permanece na lista de trilhas.
  }

  /** CTA do modal: ver planos Premium (corações ilimitados). */
  goPremium(): void {
    this.closeHeartsModal();
    this.router.navigate(['/planos'], { queryParams: { from: 'no_hearts' } });
  }

  pauseSession(): void {
    this.showExitDialog.set(false);
    this.loadTrilhas();
    this.screen.set('select');
  }

  confirmExit(): void {
    this.showExitDialog.set(false);
    const sess = this.session();
    if (!sess) { this.screen.set('select'); return; }
    this.svc.abandonSession(sess.sessionId).subscribe(sum => {
      this.summary.set(sum);
      this.screen.set('summary');
      this.celebrate(sum.unlockedAchievements);
      this.userService.loadProfile().subscribe();
    });
  }

  restartTrilha(trilha: TrilhaItem, event: Event): void {
    event.stopPropagation();
    this.loading.set(true);
    this.svc.getActiveSession(trilha.id).subscribe(active => {
      if (active) {
        this.svc.abandonSession(active.sessionId).subscribe(() => {
          this.userService.loadProfile().subscribe();
          this.startFreshSession(trilha);
        });
      } else {
        this.startFreshSession(trilha);
      }
    });
  }

  /** "Recomeçar": novo ciclo da trilha no servidor (progresso 0%, nenhuma questão excluída). */
  private startFreshSession(trilha: TrilhaItem): void {
    this.svc.startSession(trilha.id, true).subscribe({
      next: sess => {
        this.session.set(sess);
        this.trilhaProgress.set(sess.trilhaProgress ?? null);
        // Mesmo gate do "Continuar": Free sem corações vê o modal em vez de ganhar uma questão.
        if (sess.heartsBlocked) {
          this.loading.set(false);
          this.pendingTrilha.set(trilha);
          this.openHeartsModal('start');
          return;
        }
        this.enterPlay(trilha, sess);
      },
      // Ex.: limite diário de "Recomeçar" (400) — o servidor explica; o progresso continua de onde parou.
      error: err => {
        this.loading.set(false);
        this.notify.error(err?.error?.message ?? 'Não foi possível recomeçar a trilha agora.');
      },
    });
  }

  cancelExit(): void {
    this.showExitDialog.set(false);
  }

  doFinish(): void {
    const sess = this.session();
    if (!sess) return;
    this.svc.finishSession(sess.sessionId).subscribe(sum => {
      this.summary.set(sum);
      this.screen.set('summary');
      this.celebrate(sum.unlockedAchievements);
      this.userService.loadProfile().subscribe();

      // Level-up na trilha: mostra os prêmios e redireciona ao Início para
      // o usuário VER a trilha avançando (animação de celebração).
      if (sum.trailAdvanced && !sum.abandoned) {
        this.levelUpRedirect.set(true);
        this.redirectTimer = setTimeout(
          () => this.router.navigate(['/dashboard'], { queryParams: { levelup: 1 } }),
          4000,
        );
      }
    });
  }

  ngOnDestroy(): void {
    if (this.redirectTimer) clearTimeout(this.redirectTimer);
    if (this.heartBreakTimer) clearTimeout(this.heartBreakTimer);
    if (this.heartsResetTimer) clearInterval(this.heartsResetTimer);
  }

  /** Mostra a animação do coração se partindo e despedaçando no centro por ~2s (quadros 0–110 ≈ 1,8s). */
  private triggerHeartBreak(): void {
    if (this.heartBreakTimer) clearTimeout(this.heartBreakTimer);
    this.showHeartBreak.set(false);
    // rearma no próximo tick para reiniciar a animação mesmo em erros consecutivos
    setTimeout(() => {
      this.showHeartBreak.set(true);
      this.heartBreakTimer = setTimeout(() => this.showHeartBreak.set(false), 2000);
    }, 0);
  }

  continueTrilha(): void {
    const trilhaId = this.session()?.trilhaId;
    if (!trilhaId) { this.screen.set('select'); return; }
    this.loading.set(true);
    this.svc.getTrilhas().subscribe(list => {
      this.trilhas.set(list);
      const trilha = list.find(t => t.id === trilhaId);
      if (!trilha) { this.loading.set(false); this.screen.set('select'); return; }
      this.startTrilha(trilha);
    });
  }

  chooseOtherTrilha(): void {
    this.session.set(null);
    this.questions.set([]);
    this.summary.set(null);
    this.loadTrilhas();
    this.screen.set('select');
  }

  /** Coluna lateral de anúncio: plano gratuito + formato ligado no admin. */
  get showRailAd(): boolean {
    return this.isFreePlan && this.adsConfig.sidebar();
  }

  optionClass(optId: string): string {
    // Power-up "Responder a questão": destaca a correta revelada.
    const reveal = this.powerUpReveal();
    if (reveal) return optId === reveal.correctId ? 'correct' : '';
    const result = this.answerResult();
    if (!result) return this.selectedOptionId() === optId ? 'sel' : '';
    if (optId === result.correctOptionId) return 'correct';
    if (optId === this.selectedOptionId() && !result.correct) return 'wrong';
    return '';
  }

  get isFreePlan(): boolean {
    // Robusto a maiúsc/minúsc: só 'free' vê anúncio; qualquer premium (premium-monthly/annual) não.
    return String(this.userService.currentProfile()?.plan ?? 'free').toLowerCase() === 'free';
  }

  /** Posições da fileira de corações: o máximo, ou mais quando comprados/ganhos acima dele. */
  heartSlots(maxLives: number, livesRemaining: number): number[] {
    const n = Math.max(maxLives > 0 ? maxLives : 5, livesRemaining);
    return Array.from({ length: n }, (_, i) => i);
  }

  /** Filtros Prova/Dificuldade: liberados ao Premium ou quando a flag está desligada. */
  get canUseFilters(): boolean {
    return !(this.config()?.filtersPremiumOnly ?? true) || !this.isFreePlan;
  }

  get streakVisible(): boolean {
    return (this.session()?.consecutivos ?? 0) >= 2;
  }

  get noMoreQuestions(): boolean {
    const sess = this.session();
    if (!sess) return false;
    return pickNextQuestion(this.questions(), this.usedIds(), sess.diff) === null;
  }

  trackByOpt = (_: number, o: { id: string }) => o.id;
  trackByTrilha = (_: number, t: TrilhaItem) => t.id;
  trackByDiff = (_: number, d: { difficulty: string }) => d.difficulty;

  // ── Power-ups na partida ────────────────────────────────────────────────────

  /** Ícone Material do power-up (fallback genérico). */
  powerUpIcon(code: string): string {
    return this.powerUps().find(p => p.code === code)?.icon
      ?? { skip_question: 'skip_next', reveal_answer: 'lightbulb', remove_wrong: 'filter_alt', extra_heart: 'favorite' }[code]
      ?? 'bolt';
  }

  /** Uma alternativa foi ocultada pelo power-up "Remover incorretas"? */
  isOptionHidden(optId: string): boolean {
    return this.hiddenOptionIds().has(optId);
  }

  /** Pode usar power-ups agora? Só antes de confirmar a resposta e sem uma revelação em curso. */
  get canUsePowerUps(): boolean {
    return !this.confirmed() && !this.powerUpReveal();
  }

  /** Ativa um power-up do inventário na questão atual. */
  activatePowerUp(code: string): void {
    const sess = this.session();
    const q = this.currentQuestion();
    if (!sess || !q || this.activatingPowerUp() || !this.canUsePowerUps) return;

    this.activatingPowerUp.set(code);
    this.svc.activatePowerUp(sess.sessionId, code, q.id).subscribe({
      next: res => {
        this.activatingPowerUp.set(null);
        this.loadPowerUps();
        switch (res.type) {
          case 'skip_question':
            // Pula sem penalidade: marca como usada e avança.
            this.markUsedAndAdvance(q.id);
            break;
          case 'reveal_answer':
            this.powerUpReveal.set({ correctId: res.correctOptionId ?? '', comment: res.comment ?? null });
            this.selectedOptionId.set(res.correctOptionId ?? null);
            setTimeout(() => (window as unknown as { MathJax?: { typesetPromise?: () => void } }).MathJax?.typesetPromise?.(), 0);
            break;
          case 'remove_wrong':
            this.hiddenOptionIds.set(new Set(res.hiddenOptionIds ?? []));
            // Se a alternativa selecionada foi ocultada, limpa a seleção.
            if (this.selectedOptionId() && this.hiddenOptionIds().has(this.selectedOptionId()!)) {
              this.selectedOptionId.set(null);
            }
            break;
          case 'extra_heart':
            if (res.lives != null) {
              this.session.update(s => s ? { ...s, livesRemaining: res.lives!, heartsBlocked: false } : s);
              this.answerResult.update(r => r ? { ...r, livesRemaining: res.lives!, livesBlocked: false } : r);
            }
            this.userService.loadProfile().subscribe();
            break;
        }
      },
      error: () => this.activatingPowerUp.set(null),
    });
  }

  /** Marca a questão como usada e avança (usado pelo power-up "Pular questão"). */
  private markUsedAndAdvance(questionId: string): void {
    const used = new Set(this.usedIds());
    used.add(questionId);
    this.usedIds.set(used);
    this.advanceToNext();
  }

  /** Após "Responder a questão": consome a questão (sem contar acerto) e vai para a próxima. */
  continueAfterReveal(): void {
    const q = this.currentQuestion();
    if (!q) return;
    this.markUsedAndAdvance(q.id);
  }

  // ── Splash de level-up + dobrar via AD ──────────────────────────────────────

  closeLevelUp(): void {
    this.levelUpGrant.set(null);
    this.doublingAd.set(false);
  }

  /** Free: assiste ao vídeo (simulado por ora) e dobra o power-up ganho. */
  watchAdAndDouble(): void {
    const grant = this.levelUpGrant();
    if (!grant || this.doublingAd() || !grant.canDoubleViaAd) return;
    this.doublingAd.set(true);
    // Rewarded ad NÃO é AdSense (display). Na web, o formato recompensado é do Google Ad Manager
    // (GPT rewarded) — planejado como "cenário B" (ver AdsService). No app mobile, será AdMob
    // rewarded. Por ora (cenário C), "assistir" é um placeholder simulado (~1,2s) que credita o dobro.
    setTimeout(() => {
      this.svc.doublePowerUp(grant.grantId).subscribe({
        next: updated => {
          this.doublingAd.set(false);
          this.levelUpGrant.set({ ...updated, canDoubleViaAd: false });
          this.loadPowerUps();
        },
        error: () => this.doublingAd.set(false),
      });
    }, 1200);
  }

  private resetQuestionState(): void {
    this.selectedOptionId.set(null);
    this.confirmed.set(false);
    this.answerResult.set(null);
    this.powerUpReveal.set(null);
    this.hiddenOptionIds.set(new Set());
  }
}
