export interface UserProfile {
  id: string;
  name: string;
  email: string;
  roles: string[];
  plan: 'free' | 'premium-monthly' | 'premium-annual';
  level: number;
  xp: number;
  streakDays: number;
  emailVerified: boolean;
  coins: number;
  lives: number;
  livesMax: number;
  /** XP que falta para o próximo nível (0 no nível máximo). */
  xpToNextLevel: number;
  /** Tamanho do degrau do nível atual em XP (0 no nível máximo). */
  levelThreshold: number;
  /** Se o usuário tem foto de perfil salva (buscar via GET /users/me/avatar). */
  hasAvatar?: boolean;
  /** Se o usuário já aceitou a versão vigente dos Termos de Uso. */
  termsAccepted?: boolean;
}

export interface UpdateProfileRequest {
  name: string;
}

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

export type RoletaArea = 'LINGUAGENS' | 'HUMANAS' | 'EXATAS' | '';

export interface UserPreferences {
  notifySimulados: boolean;
  notifyStreak: boolean;
  notifyAchievements: boolean;
  darkMode: boolean;
  questionsPerExam: number;
  defaultDifficulty: 'EASY' | 'MEDIUM' | 'HARD';
  focusSubjects: string[];
  /** Coleta de perfil / roleta focada. */
  preferredArea: RoletaArea;
  preferredExamType: string;
  onboardingCompleted: boolean;
  roletaTutorialSeen: boolean;
  /** Formato de exibição de duração no simulado. */
  timeFormat: TimeFormat;
  /** Frequência do e-mail de evolução (enviado se notifySimulados estiver ligado). */
  digestFrequency: DigestFrequency;
  /** Push no navegador: "Seus corações recarregaram" (só Free). */
  notifyHearts: boolean;
  /** Push no navegador: "O Desafio do Dia está esperando você". */
  notifyDailyChallenge: boolean;
  /** Push no navegador: lembrete de provas chegando. */
  notifyExams: boolean;
}

export type TimeFormat = 'MINUTES' | 'HOURS_MINUTES';
export type DigestFrequency = 'WEEKLY' | 'MONTHLY';

export const DEFAULT_PREFERENCES: UserPreferences = {
  notifySimulados: true,
  notifyStreak: true,
  notifyAchievements: true,
  darkMode: false,
  questionsPerExam: 45,
  defaultDifficulty: 'MEDIUM',
  focusSubjects: [],
  preferredArea: '',
  preferredExamType: '',
  onboardingCompleted: false,
  roletaTutorialSeen: false,
  timeFormat: 'MINUTES',
  digestFrequency: 'WEEKLY',
  notifyHearts: true,
  notifyDailyChallenge: true,
  notifyExams: true,
};

export interface OnboardingRequest {
  preferredArea: RoletaArea;
  preferredExamType: string;
}

/** Um ícone da coleção (GET /api/users/me/avatars). */
export interface AvatarCollectionItem {
  /** Id do catálogo = nome do arquivo em assets/avatars/. */
  id: string;
  label: string;
  category: 'STARTER' | 'ANIMAL' | 'SEASONAL';
  season: string | null;
  seasonLabel: string | null;
  /** Sazonal da época atual (dá para ganhar agora). */
  inSeason: boolean;
  unlocked: boolean;
  unlockedAt: string | null;
  /** Como ganhar (só para bloqueados). */
  howToUnlock: string | null;
}

/** Coleção de ícones do aluno: os iniciais + os ganhos no prêmio diário. */
export interface AvatarCollection {
  items: AvatarCollectionItem[];
  unlockedCount: number;
  totalCount: number;
  currentSeason: string | null;
  currentSeasonLabel: string | null;
}
