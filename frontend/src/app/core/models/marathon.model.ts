/** Dinâmica 2 — Maratona. Questão servida uma por vez (sem gabarito), sessão endless. */
export interface MarathonOption { id: string; label: string; text: string; }

export interface MarathonQuestion {
  id: string;
  statement: string;
  subject: string;
  difficulty: string;
  origin?: string;
  options: MarathonOption[];
}

/** Estado da sessão em andamento (início/retomada). */
export interface MarathonState {
  sessionId: string;
  sessionPoints: number;
  combo: number;
  multiplier: number;
  question: MarathonQuestion;
}

/** Resultado de responder: acerto soma `pointsGained` (base × multiplicador) e sobe o combo; erro zera o combo. */
export interface MarathonAnswer {
  correct: boolean;
  correctOptionId: string;
  combo: number;
  multiplier: number;
  pointsGained: number;
  sessionPoints: number;
  nextQuestion: MarathonQuestion | null;
}

/** Resumo ao encerrar a sessão. */
export interface MarathonSummary {
  sessionPoints: number;
  totalCorrect: number;
  totalAnswered: number;
  rank: number | null;
}
