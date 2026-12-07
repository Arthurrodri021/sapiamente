// Modelos da Área do Administrador — conforme .claude/handoff-admin.md (§3 e §5).
// Enquanto o backend não expõe /api/admin/**, os dados vêm de AdminDataService (mock).

// ─── Navegação ────────────────────────────────────────────────────────────────
export type AdminPageId =
  | 'dashboard' | 'provas' | 'editar-provas' | 'metricas-provas' | 'jsontri' | 'conteudo'
  | 'planos' | 'usuarios' | 'cupons' | 'mensagens' | 'roleta' | 'desafios' | 'powerups' | 'blog' | 'anuncios' | 'sistema' | 'config'
  | 'dificuldades' | 'conversao' | 'datas-provas';

// ─── Power-ups (catálogo da Trilha) ───────────────────────────────────────────
export interface AdminPowerUp {
  code: string;
  name: string;
  description: string | null;
  icon: string | null;
  rarity: string;      // COMMON | RARE | EPIC
  weight: number;
  freeOnly: boolean;
  active: boolean;
  position: number;
}

// ─── Fale Conosco (mensagens de contato) ──────────────────────────────────────
export interface ContactMessage {
  id: string;
  name: string;
  email: string;
  topic: string;
  message: string;
  status: 'PENDING' | 'ANSWERED';
  fromUser: boolean;
  reply: string | null;
  repliedBy: string | null;
  repliedAt: string | null;
  createdAt: string;
}

// ─── Planos & moedas (§3.4) ───────────────────────────────────────────────────
export interface AdminPlan {
  id: string;
  name: string;
  price: number;          // editável
  period: string;         // ex.: '/mês', '/ano', ''
  feats: string[];
  active: boolean;
}

export interface CoinPack {
  id: string;
  name: string;
  coins: number;
  price: number;          // editável
}

// ─── Usuários (§3.5) ──────────────────────────────────────────────────────────
export type AdminUserStatus = 'ativo' | 'pendente' | 'inativo' | 'cancelado';
export type AdminUserPlan = 'free' | 'pro' | 'anual';

export interface AdminUser {
  id: string;
  name: string;
  email: string;
  plan: AdminUserPlan;
  status: AdminUserStatus;
  /** Último pagamento: 'YYYY-MM-DD' ou '—' quando nunca pagou. */
  pay: string;
  value: string;          // ex.: 'R$ 19,90'
  /** Expiração do plano: 'YYYY-MM-DD' ou '—' quando free / sem expiração. */
  expires?: string;
  /** Plataforma do acesso mais recente; null quando ainda não há registro. */
  lastPlatform?: AdminUserPlatform | null;
  /** Momento do acesso mais recente (ISO) — vazio quando nunca registrado. */
  lastPlatformAt?: string | null;
  /** Todas as plataformas já usadas, da mais recente para a mais antiga. */
  platforms?: AdminUserPlatform[];
  /** Momento do cadastro (ISO). */
  createdAt?: string | null;
  /** Origem do cadastro (divulgação): utm_source/medium/campaign e domínio de referência; vazio = direto. */
  signupSource?: string | null;
  signupMedium?: string | null;
  signupCampaign?: string | null;
  signupReferrer?: string | null;
}

/** De onde o usuário acessa: aplicativo, navegador no celular ou no computador. */
export type AdminUserPlatform = 'app' | 'web_mobile' | 'web_desktop';

export interface UserFilters {
  q: string;
  status: AdminUserStatus | 'todos';
  plan: AdminUserPlan | 'todos';
  payFrom: string;        // 'YYYY-MM-DD' ou ''
  payTo: string;
  /** Usuários que já acessaram por essa plataforma (opcional; ausente = todas). */
  platform?: AdminUserPlatform | 'todos';
}

/** Registro de auditoria de alteração manual de plano (quem, quando, de→para, motivo). */
export interface PlanChangeAudit {
  userId: string;
  userName: string;
  from: AdminUserPlan;
  to: AdminUserPlan;
  reason: string;
  changedBy: string;
  changedAt: string;      // ISO
}

// ─── Conteúdo: questões reportadas (§3.7) ─────────────────────────────────────
export interface ReportedQuestion {
  id: string;
  reports: number;
  statement: string;
  subject: string;
  topReason: string;
}

/** Quebra das denúncias por motivo (detalhe da fila). */
export interface ReportReasonCount {
  reason: string;   // código
  label: string;    // rótulo legível
  count: number;
}

/** Uma denúncia individual (motivo + comentário do aluno). */
export interface ReportEntry {
  reporter: string;
  reason: string;
  label: string;
  comment: string | null;
  createdAt: string;  // ISO
}

/** Alternativa para a pré-visualização da questão reportada. */
export interface ReportedOption {
  label: string;
  text: string;
  correct: boolean;
  comment: string | null;
}

/** Detalhe de uma questão reportada (denúncias, motivos e a questão p/ preview/edição). */
export interface ReportedQuestionDetail {
  id: string;
  examId: string | null;
  statement: string;
  subject: string;
  language: string;
  questionType: string;
  totalReports: number;
  reasonBreakdown: ReportReasonCount[];
  reports: ReportEntry[];
  options: ReportedOption[];
}

/** Item do histórico de moderação (denúncia já resolvida). */
export interface ResolvedReport {
  id: string;
  statement: string;
  subject: string;
  reports: number;
  topReason: string;
  action: 'REVISADO' | 'REMOVIDO';
  resolvedBy: string | null;
  resolvedAt: string;  // ISO
}

// ─── Cupons (§3.7) ────────────────────────────────────────────────────────────
export type CupomTipo = 'DISCOUNT' | 'COINS' | 'PREMIUM_DAYS' | 'HEARTS' | 'FREE_SIMULADO';

export interface Cupom {
  code: string;
  type: CupomTipo;
  value: number;          // % / moedas / dias / corações / vouchers, conforme o tipo
  discountPct: number;
  maxUses: number;
  used: number;
  validUntil: string;     // 'YYYY-MM-DD'
}

// ─── Desafios (scaffold CRUD admin) ───────────────────────────────────────────
export type ChallengeScope = 'DAILY' | 'WEEKLY';
export type ChallengeGoalType = 'ANSWER_QUESTIONS' | 'FINISH_SIMULADO' | 'CORRECT_STREAK' | 'KEEP_STREAK';

export interface AdminChallenge {
  id: string;
  code: string;
  title: string;
  description: string | null;
  scope: ChallengeScope;
  goalType: ChallengeGoalType;
  goalTarget: number;
  /** Filtro de conteúdo (disciplina). null = qualquer conteúdo. Só metas de questão o usam. */
  contentFilter: string | null;
  rewardXp: number;
  rewardCoins: number;
  startsAt: string | null;   // 'YYYY-MM-DD'
  endsAt: string | null;     // 'YYYY-MM-DD'
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

// ─── Roleta (roletas curadas pelo admin) ──────────────────────────────────────
export type RoletaPlanGate = 'FREE' | 'PREMIUM';
export type RoletaSelectionMode = 'TAGS' | 'QUESTIONS' | 'SUBJECT';

export interface RoletaQuestionRef {
  id: string;
  code: string;
  subject: string;
  difficulty: string;
  statementPreview: string;
}

export interface RoletaTrilhaAdmin {
  id: string;
  name: string;
  emoji: string;
  description: string;
  area: string;
  planGate: RoletaPlanGate;
  selectionMode: RoletaSelectionMode;
  active: boolean;
  position: number;
  tags: string[];
  questions: RoletaQuestionRef[];
  questionCount: number;
  /** true = roleta curada; false = trilha automática por disciplina (editável só nome/emoji/plano). */
  managed: boolean;
  /** Só p/ trilhas por disciplina: true = já tem customização salva (pode ser restaurada). */
  overridden: boolean;
}

export interface RoletaQuestionSearchItem {
  id: string;
  code: string;
  subject: string;
  difficulty: string;
  tags: string[];
  statementPreview: string;
}

export interface RoletaMetrics {
  id: string;
  name: string;
  planGate: RoletaPlanGate;
  active: boolean;
  totalPlays: number;
  distinctUsers: number;
  finishedPlays: number;
  avgAccuracy: number | null;
}

// ─── Configurações (§3.6) ─────────────────────────────────────────────────────
export interface EconomyConfig {
  xpPerCorrect: number;
  coinsPerQuestion: number;
  maxLives: number;
  lifeRegenMin: number;
  refillCostCoins: number;
  streakBonus: number;
}

export interface FeatureFlags {
  roleta: boolean;
  novoMotorSimulado: boolean;
  loja: boolean;
  /** Bloqueia o acesso dos alunos quando ligado. */
  manutencao: boolean;
}

// ─── Inserir provas ───────────────────────────────────────────────────────────
// Status reais da prova/upload no backend.
export type ProvaStatus = 'DRAFT' | 'PUBLISHED' | 'SCHEDULED' | 'REVIEW_REQUIRED' | 'ERROR';

/** Resposta de POST /api/admin/provas. */
export interface ProvaUploadResponse {
  uploadId: string;
  provaId: string | null;
  questoesDetectadas: number;
  imagensDetectadas: number;
  status: ProvaStatus;
  avisos: string[];
}

/** Resposta de POST /api/admin/provas/{id}/images (envio avulso de imagens). */
export interface AddImagesResponse {
  stored: number;
  warnings: string[];
}

/** Item de GET /api/admin/provas/exams (todas as provas do sistema, para edição). */
export interface ExamListItem {
  provaId: string;
  examCode: string;
  name: string;
  examType: string;
  year: number | null;
  status: ProvaStatus;
  questionsCount: number;
}

/** Métricas de utilização de uma prova (GET /api/admin/metrics/exams). */
export interface ExamMetrics {
  provaId: string;
  examCode: string;
  name: string;
  examType: string;
  status: ProvaStatus;
  totalAttempts: number;
  distinctUsers: number;
  finishedAttempts: number;
  avgPercentage: number | null;
}

/** Ponto da série de acessos por dia (GET /api/admin/metrics/exams/{id}/access). */
export interface ExamAccessPoint {
  date: string;   // yyyy-MM-dd
  count: number;
}

/** Item de GET /api/admin/provas (uploads recentes). */
export interface ProvaListItem {
  uploadId: string;
  provaId: string | null;
  fileName: string;
  fileType: string;
  examName: string;
  questions: number;
  images: number;
  status: ProvaStatus;
  uploadedAt: string;     // 'YYYY-MM-DD'
}

// ─── Revisão de prova (detalhe + edição) ──────────────────────────────────────
export interface AdminAnswer {
  id: string;
  label: string;
  text: string;
  correct: boolean;
  position: number;
  comment: string | null;
}

/** Par chave-valor de metadados internos (admin-only). */
export interface MetaEntry {
  key: string;
  value: string;
}

export interface AdminQuestion {
  id: string;
  code: string;
  /** questionCode original do JSON de import (null em questões criadas manualmente). */
  sourceQuestionCode: string | null;
  /** CO_ITEM do INEP (chave TRI), preenchido pelo fluxo "JSON x TRI ENEM"; null se não calibrada. */
  coItem: string | null;
  statement: string;
  difficulty: string;      // EASY | MEDIUM | HARD
  subject: string;
  language: string;
  questionType: string;    // single | multiple
  optionText: string;
  answers: AdminAnswer[];
  // Metadados (admin-only) — nunca exibidos ao aluno.
  tags: string[];
  internalNote: string | null;
  metadata: MetaEntry[];
  origin: string;          // "ENEM 2023" (derivado; read-only)
  examYear: number | null;
  examType: string;
}

export interface ProvaDetail {
  provaId: string;
  examCode: string;
  name: string;
  examType: string;
  year: number | null;
  examDay: number | null;
  durationMinutes: number | null;
  status: ProvaStatus;
  /** Prova com seleção de língua estrangeira (aluno escolhe inglês/espanhol). */
  hasLanguageSelection: boolean;
  tags: string[];
  questions: AdminQuestion[];
}

/** Corpo de PUT .../questions/{id}. */
export interface UpdateQuestionPayload {
  statement: string;
  difficulty: string;
  subject: string;
  questionType: string;    // single | multiple
  answers: { label: string; text: string; correct: boolean; comment: string | null }[];
  // Metadados (admin-only).
  tags: string[];
  internalNote: string | null;
  metadata: MetaEntry[];
}

/** Corpo de PUT /api/admin/provas/{id} — edição de metadados. */
export interface UpdateProvaMetadataPayload {
  name: string;
  examType: string;
  year: number | null;
  durationMinutes: number | null;
  /** Opcionais: quando omitidos, o backend mantém o valor atual (útil ao aplicar só o card de dados). */
  examDay?: number | null;
  tags?: string[];
  hasLanguageSelection?: boolean;
}

/** Questão lida no cliente apenas para a pré-visualização (o parsing oficial é no backend). */
export interface ParsedQuestion {
  numero: number;
  /** questionCode do JSON (ex.: 'ENEM_2025_REG_D1_06'), se informado no arquivo. */
  codigo?: string;
  disciplina: string;
  dificuldade: string;
  enunciado: string;
  /** Identificador da imagem vinculada (ex.: 'Q3'), se houver. */
  imagem?: string;
  alternativas?: string[];
  correta?: number;
}

export interface ExamMetadata {
  nome: string;
  banca: string;
  ano: number | null;
  /** Duração em minutos (combo 30–600, passo 30). */
  duracaoMin: number | null;
  disciplina: string;
  numQuestoes: number | null;
  visibilidade: 'publicar' | 'rascunho' | 'agendar';
}

// ─── Observabilidade (§4) ─────────────────────────────────────────────────────
export interface DashboardMetrics {
  reqPerMin: number;
  errorRatePct: number;
  latencyP95Ms: number;
  dau: number;
  /** Série de req/min (últimos 60 min). */
  reqSeries: number[];
  /** Sparklines dos KPIs. */
  errSeries: number[];
  p95Series: number[];
  dauSeries: number[];
  /** Donut de status agrupado em classes. */
  status: { ok2xx: number; err4xx: number; err5xx: number };
  /** Req/min por endpoint (barras). */
  topEndpoints: { label: string; value: number }[];
}

export type LogLevel = 'INFO' | 'WARN' | 'ERROR' | 'DEBUG';

export interface LogLine {
  ts: string;             // HH:mm:ss
  level: LogLevel;
  msg: string;
}

// ─── Inteligência (/api/admin/insights) ───────────────────────────────────────
// Campos opcionais: o backend omite os nulos (sem base para calcular).

export type InsightsSource = 'ALL' | 'SIMULADO' | 'TRILHA';

export interface DifficultyInsights {
  findings: string[];
  summary: { answers: number; students: number; questions: number; accuracyPct?: number; avgTimeSeconds?: number };
  subjects: SubjectInsight[];
  hardestQuestions: QuestionInsight[];
  miscalibrated: QuestionInsight[];
  examTypes: string[];
  minAnswers: number;
  /** Saídas do simulado sem finalizar (eventos de navegação). */
  exits: { exits: number; pauses: number; leaves: number; avgAnswered?: number; avgProgressPct?: number };
}

export interface SubjectInsight {
  subject: string;
  area?: 'LINGUAGENS' | 'HUMANAS' | 'EXATAS';
  answers: number;
  students: number;
  accuracyPct?: number;
  easyPct?: number;
  mediumPct?: number;
  hardPct?: number;
  avgTimeCorrect?: number;
  avgTimeWrong?: number;
  fastWrongPct?: number;
}

export interface QuestionInsight {
  questionId: string;
  examId: string;
  questionCode: string;
  examName: string;
  subject?: string;
  difficulty?: 'EASY' | 'MEDIUM' | 'HARD';
  answers: number;
  accuracyPct?: number;
  avgTimeSeconds?: number;
  snippet?: string;
  correctLabel?: string;
  topWrongLabel?: string;
  topWrongPct?: number;
  options: { label: string; correct: boolean; count: number; pct?: number }[];
  calibration?: 'HARDER' | 'EASIER';
}

export interface ConversionInsights {
  findings: string[];
  summary: {
    users: number; payers: number; payingNow: number; conversionPct?: number;
    medianDaysToConvert?: number; churned: number; courtesy: number;
  };
  funnel: { key: string; label: string; users: number; pctOfUsers?: number; dropFromPrevious?: number }[];
  comparison: { label: string; payers?: number; nonPayers?: number; unit: string }[];
  friction: { key: string; label: string; users: number; pctOfUsers?: number; conversionPct?: number }[];
  byOrigin: SegmentInsight[];
  byPlatform: SegmentInsight[];
  bySection: SegmentInsight[];
  engagedFree: {
    userId: string; name: string; email: string; answers30d: number; activeDays30d: number;
    lastSeenAt?: string; origin: string; platform: string;
  }[];
  days: number;
  /** Camada 2: o que os eventos de navegação mostram (só de quem aceitou a medição). */
  events: EventsInsight;
}

export interface EventsInsight {
  collectingSince?: string;
  trackedUsers: number;
  trackedVisitors: number;
  purchaseFunnel: { key: string; label: string; users: number; dropFromPrevious?: number }[];
  coinCheckouts: number;
  planSources: {
    source: string; label: string; viewers: number; checkouts: number; paid: number;
    checkoutPct?: number; paidPct?: number;
  }[];
  paywalls: {
    reason: string; label: string; shown: number; openedPlans: number; startedCheckout: number;
    openedPct?: number; checkoutPct?: number;
  }[];
}

export interface SegmentInsight { label: string; users: number; payers: number; conversionPct?: number }
