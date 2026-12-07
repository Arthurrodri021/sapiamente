export interface ReviewSummary {
  due: number;
  total: number;
}

export interface ReviewOption {
  id: string;
  label: string;
  text: string;
}

export interface ReviewQuestion {
  questionId: string;
  statement: string;
  subject: string;
  difficulty: string;
  origin: string;
  questionType: string;
  options: ReviewOption[];
}

export interface ReviewRevealOption {
  id: string;
  label: string;
  text: string;
  correct: boolean;
  selected: boolean;
  comment: string | null;
}

export interface ReviewAnswer {
  correct: boolean;
  correctOptionId: string | null;
  box: number;
  mastered: boolean;
  options: ReviewRevealOption[];
}
