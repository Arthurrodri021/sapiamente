/** Dinâmica 3 — Morte Súbita. Questão servida uma por vez (sem gabarito). */
export interface SurvivalOption { id: string; label: string; text: string; }

export interface SurvivalQuestion {
  id: string;
  statement: string;
  subject: string;
  difficulty: string;
  origin?: string;
  options: SurvivalOption[];
}

/** Estado da rodada em andamento (início/retomada). */
export interface SurvivalState {
  runId: string;
  streak: number;
  question: SurvivalQuestion;
}

/** Resultado de responder: acerto segue com `nextQuestion`; erro → `gameOver` com ofensiva final e `rank`. */
export interface SurvivalAnswer {
  correct: boolean;
  streak: number;
  gameOver: boolean;
  victory: boolean;
  correctOptionId: string;
  nextQuestion: SurvivalQuestion | null;
  rank: number | null;
}
