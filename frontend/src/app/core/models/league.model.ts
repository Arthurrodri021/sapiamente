export type LeagueZone = 'PROMOTION' | 'RELEGATION' | 'SAFE';
export type LeagueResult = 'PROMOTED' | 'RELEGATED' | null;

export interface LeagueEntry {
  rank: number;
  userId: string;
  name: string;
  hasAvatar: boolean;
  xp: number;
  isMe: boolean;
  zone: LeagueZone;
  /** Divisão do jogador (0 = Bronze .. 5 = Diamante). */
  tierIndex?: number;
  tierName?: string;
  tierEmoji?: string;
}

export interface League {
  tier: string;
  tierName: string;
  tierEmoji: string;
  tierIndex: number;
  totalTiers: number;
  cycle: string;
  promoteCount: number;
  relegateCount: number;
  myRank: number;
  myXp: number;
  lastResult: LeagueResult;
  entries: LeagueEntry[];
}

/** Medalha animada (Lottie) da divisão — Bronze → Diamante, na ordem do LeagueTier do backend. */
export function leagueTierAsset(index: number | null | undefined): string {
  const names = ['bronze', 'prata', 'ouro', 'safira', 'rubi', 'diamante'];
  return `assets/lottie/league-${names[Math.max(0, Math.min(names.length - 1, index ?? 0))]}.json`;
}
