/** Dinâmica 1 — Desafio do Dia (modelos do cliente). */
export interface DcOption { id: string; label: string; text: string; }

export interface DcQuestion {
  id: string;
  statement: string;
  subject: string;
  difficulty: string;
  origin?: string;
  options: DcOption[];
}

export interface DcResult {
  correctCount: number;
  total: number;
  timeMs: number;
  score: number;
  rank: number;
}

export interface DailyChallenge {
  date: string;
  /** AVAILABLE = ainda não jogou hoje (sem questões e sem relógio até chamar start()). */
  status: 'AVAILABLE' | 'IN_PROGRESS' | 'FINISHED' | 'NO_QUESTIONS';
  questions: DcQuestion[];
  result: DcResult | null;
}

export interface DcAnswer { questionId: string; selectedOptionId: string; }

/** Revisão pós-conclusão: alternativa correta, a marcada pelo usuário e a explicação (comment). */
export interface DcReviewOption {
  id: string;
  label: string;
  text: string;
  correct: boolean;
  selected: boolean;
  comment: string | null;
}

export interface DcReviewItem {
  id: string;
  statement: string;
  subject: string;
  difficulty: string;
  origin?: string;
  selectedOptionId: string | null;
  correct: boolean;
  options: DcReviewOption[];
}

export interface DcReview { questions: DcReviewItem[]; }
