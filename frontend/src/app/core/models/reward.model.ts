/** Tipo de prêmio de um dia: moedas, ícone novo (quarta), power-up (quinta), coração, simulado grátis. */
export type RewardKind = 'COINS' | 'AVATAR' | 'POWERUP' | 'HEART' | 'VOUCHER';

/** Um dia do ciclo de recompensa (PD-4) com o que ele concede. */
export interface RewardDay {
  day: number;
  /** Moedas do dia (0 quando o prêmio é ícone/power-up/coração). */
  coins: number;
  xp: number;
  voucherDay: boolean;
  heartDay: boolean;
  /** Ausente em backends antigos (inferir por voucherDay/heartDay). */
  kind?: RewardKind;
  /** Época do ícone sazonal a ganhar ("Natal"), ou null. */
  seasonLabel?: string | null;
}

/** Ícone ganho numa coleta. */
export interface RewardAvatarPrize {
  id: string;
  label: string;
  seasonLabel: string | null;
}

/** Power-up ganho numa coleta (icon = nome do Material Icon). */
export interface RewardPowerUpPrize {
  code: string;
  name: string;
  description: string;
  icon: string;
  rarity: string;
  quantity: number;
}

/**
 * Estado de um dia da semana atual: CLAIMED (coletou) · AVAILABLE (hoje, a coletar) ·
 * NOT_CLAIMED (passou: acessou e não coletou) · MISSED (passou: não acessou) · UPCOMING (futuro) ·
 * NONE (antes do cadastro).
 */
export type RewardDayStatus = 'CLAIMED' | 'AVAILABLE' | 'NOT_CLAIMED' | 'MISSED' | 'UPCOMING' | 'NONE';

/** Um dia da semana atual (segunda = 1 … domingo = 7). */
export interface RewardWeekDay {
  day: number;
  /** ISO yyyy-MM-dd. */
  date: string;
  status: RewardDayStatus;
}

/** Estado do calendário de recompensas (GET /api/rewards/calendar). */
export interface RewardCalendar {
  days: RewardDay[];
  currentDay: number;
  /** Dia (1–7) que uma coleta agora concederia — destaca a casa atual. */
  todayDay: number;
  claimedToday: boolean;
  claimableToday: boolean;
  voucherBalance: number;
  totalDays: number;
  daysToMonthlyGift: number;
  /** Semana atual (segunda a domingo). Ausente em backends antigos. */
  week?: RewardWeekDay[];
}

/** Resultado da coleta (POST /api/rewards/claim). */
export interface RewardClaim {
  claimed: boolean;
  day: number;
  coins: number;
  xp: number;
  vouchers: number;
  hearts: number;
  monthlyGift: boolean;
  voucherBalance: number;
  totalDays: number;
  avatar?: RewardAvatarPrize | null;
  powerUp?: RewardPowerUpPrize | null;
}
