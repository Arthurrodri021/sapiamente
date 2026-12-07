export interface RoletaConfig {
  livesGate: boolean;
  maxLives: number;
  adFreq: number;
  adaptTrigger: number;
  regenSec: number;
  filtersPremiumOnly: boolean;
  /** Preços (em moedas) da compra de corações — modal ao zerar as vidas. */
  heartSingleCost: number;
  heartPackCost: number;
  heartPackSize: number;
}

export interface TrilhaItem {
  id: string;
  name: string;
  description: string;
  emoji: string;
  questionCount: number;
  progressPercent: number;
  requiredLevel: number;
  locked: boolean;
  hasActiveSession: boolean;
  /** Área da trilha (LINGUAGENS | HUMANAS | EXATAS) ou "" — filtro "Área". */
  area: string;
  /** Famílias de prova presentes na trilha (ENEM, FUVEST...) — filtro "Prova". */
  examTypes: string[];
  /** Questões por dificuldade — filtro "Dificuldade". */
  easyCount: number;
  mediumCount: number;
  hardCount: number;
  /** Gate da roleta: "FREE" | "PREMIUM" (trilhas por disciplina são sempre "FREE"). */
  planGate?: string;
  /** true quando a roleta é PREMIUM e o usuário não é assinante (distinto de locked). */
  premiumLocked?: boolean;
  /** XP total exigido para desbloquear esta trilha (limiar por posição). 0 = sempre liberada. */
  unlockXp?: number;
  /** XP que ainda falta para desbloquear (0 quando já liberada) — alimenta a barra de progresso. */
  xpToUnlock?: number;
  /** Seção de estudo da trilha (ENEM, VESTIBULAR, ...) ou "" — filtro "Seção". */
  section?: string;
  /** true = "Trilha Infinita" (todas as questões de um tipo de prova) — mostra o ∞ animado. */
  infinite?: boolean;
}

export interface RoletaQuestion {
  id: string;
  statement: string;
  subject: string;
  difficulty: 'EASY' | 'MEDIUM' | 'HARD';
  /** Origem da questão (ex.: "ENEM 2023") — selo de procedência. */
  origin?: string;
  options: { id: string; label: string; text: string }[];
}

export interface SessionState {
  sessionId: string;
  trilhaId: string;
  status: string;
  diff: number;
  consecutivos: number;
  sessionXp: number;
  sessionCoins: number;
  livesRemaining: number;
  totalAnswered: number;
  totalCorrect: number;
  livesGate: boolean;
  maxLives: number;
  usedQuestionIds: string[];
  heartsBlocked: boolean;
  heartsResetAt: string | null;
  secondsToReset: number;
  /** Nível da Trilha ao (re)abrir a sessão — mostra o HUD já certo, antes da 1ª resposta. */
  trilhaProgress?: TrilhaProgress | null;
}

export interface AnswerResult {
  correct: boolean;
  correctOptionId: string;
  xpEarned: number;
  streak: number;
  sessionXp: number;
  sessionCoins: number;
  livesRemaining: number;
  livesBlocked: boolean;
  diffLeveled: boolean;
  newDiff: number;
  totalAnswered: number;
  totalCorrect: number;
  heartsResetAt: string | null;
  secondsToReset: number;
  unlockedAchievements?: UnlockedAchievement[];
  /** Progresso do Nível da Trilha (HUD). */
  trilhaProgress?: TrilhaProgress;
  /** Power-up ganho neste acerto (null se não subiu de nível). */
  powerUpGrant?: PowerUpGrant | null;
}

/** Progresso do Nível da Trilha (por trilha). */
export interface TrilhaProgress {
  level: number;
  correctInLevel: number;
  correctNeeded: number;
  leveledUp: boolean;
  globalLevel: number;
}

/** Power-up concedido num level-up (splash de comemoração). */
export interface PowerUpGrant {
  grantId: string;
  code: string;
  name: string;
  description: string;
  icon: string;
  rarity: string;            // COMMON | RARE | EPIC
  quantity: number;
  canDoubleViaAd: boolean;   // Free pode dobrar via AD
  premiumAutoDoubled: boolean;
}

/** Item do inventário de power-ups. */
export interface PowerUpItem {
  code: string;
  name: string;
  description: string;
  icon: string;
  rarity: string;
  quantity: number;
}

/** Resultado da ativação de um power-up. */
export interface ActivatePowerUpResult {
  type: string;
  remaining: number;
  correctOptionId?: string | null;
  comment?: string | null;
  hiddenOptionIds?: string[] | null;
  lives?: number | null;
}

export interface UnlockedAchievement {
  code: string;
  name: string;
  xpReward: number;
  icon: string;
}

/** Evolução de desempenho da roleta (#9). */
export interface RoletaStats {
  totalSessions: number;
  totalAnswered: number;
  totalCorrect: number;
  accuracyPercent: number;
  totalXp: number;
  totalCoins: number;
  bestStreak: number;
  accuracyByDay: { date: string; answered: number; correct: number; accuracyPercent: number }[];
  byArea: { area: string; answered: number; correct: number; accuracyPercent: number }[];
}

export interface HeartsStatus {
  lives: number;
  max: number;
  blocked: boolean;
  resetAt: string | null;
  secondsToReset: number;
  premium: boolean;
}

export interface SessionSummary {
  sessionId: string;
  status: string;
  abandoned: boolean;
  totalAnswered: number;
  totalCorrect: number;
  accuracyPercent: number;
  sessionXp: number;
  sessionCoins: number;
  diffStats: { difficulty: string; answered: number; correct: number }[];
  /** A trilha de progresso avançou ao concluir esta sessão (level-up). */
  trailAdvanced?: boolean;
  unlockedAchievements?: UnlockedAchievement[];
}
