export interface DashboardData {
  user: {
    name: string;
    plan: string;
    level: number;
    xp: number;
    streakDays: number;
    coins: number;
    lives: number;
    livesMax: number;
    /** XP que falta para o próximo nível (0 no nível máximo). */
    xpToNextLevel: number;
    /** Tamanho do degrau do nível atual em XP (0 no nível máximo). */
    levelThreshold: number;
    /** Recorde histórico de ofensiva (dias seguidos). */
    longestStreak?: number;
  };
  summary: {
    completedAttempts: number;
    averageAccuracy: number;
    averageTimePerQuestionSeconds: number;
    /** Tempo total de estudo em segundos (soma do tempo respondendo questões). */
    totalStudySeconds?: number;
  };
  weakSubjects: string[];
  strongSubject: string;
  recentAttempts: RecentAttempt[];
  achievements: Achievement[];
  trail: TrailNode[];
  performanceHistory: RecentAttempt[];
  performanceTrend: 'IMPROVING' | 'STABLE' | 'DECLINING';
  /** Seção de estudo atual (VESTIBULAR, OAB, ...); '' = todas. Alimenta o seletor da Trilha. */
  sectionId: string;
}

export interface RecentAttempt {
  attemptId: string;
  examTitle: string;
  percentage: number;
  finishedAt: string;
}

export interface Achievement {
  code: string;
  name: string;
  icon: string;
  xpReward: number;
  unlocked: boolean;
  /** Como conquistar / como foi conquistada. */
  description: string | null;
  /** ISO-8601 de quando foi desbloqueada (null se ainda bloqueada). */
  unlockedAt: string | null;
}

export interface TrailNode {
  code: string;
  label: string;
  emoji: string;
  position: number;
  unlockXp: number;
  state: 'DONE' | 'CURRENT' | 'LOCKED';
}

export interface PerformancePoint {
  attemptId: string;
  examTitle: string;
  percentage: number;
  finishedAt: string;
}

export interface PerformanceHistoryResponse {
  points: PerformancePoint[];
  averagePercentage: number;
  trend: 'IMPROVING' | 'STABLE' | 'DECLINING';
}
