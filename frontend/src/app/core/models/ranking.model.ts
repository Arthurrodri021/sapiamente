/** Uma linha do placar (fundação de ranking / Desafios). */
export interface LeaderboardEntry {
  rank: number;
  userId: string;
  name: string;
  hasAvatar: boolean;
  score: number;
  isMe: boolean;
}

/** Cartão de jogador (hover no placar). */
export interface PlayerRankRow { board: string; label: string; rank: number; score: number; }
export interface PlayerAch { code?: string; name: string; icon: string; }
export interface PlayerCard {
  userId: string;
  name: string;
  hasAvatar: boolean;
  rankings: PlayerRankRow[];
  achievements: PlayerAch[];
}

/** Placar de um board/ciclo (GET /api/ranking/{board}). `me` = a linha do usuário, mesmo fora do top. */
export interface Leaderboard {
  board: string;
  period: string;
  cycle: string;
  top: LeaderboardEntry[];
  me: LeaderboardEntry | null;
}
