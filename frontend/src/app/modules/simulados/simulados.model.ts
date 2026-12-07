export interface ExamSummary {
  id: string;
  title: string;
  examType: string;
  year: number | null;
  totalQuestions: number;
  difficulty: string;
  durationMinutes: number;
  /** Moedas para iniciar (0 = Premium/grátis). */
  coinCost: number;
  /** Prova com seleção de língua estrangeira: aluno escolhe inglês/espanhol ao iniciar. */
  hasLanguageSelection: boolean;
  /** Seção de estudo (VESTIBULAR, OAB, ...) derivada do examType; '' = não classificável. */
  section: string;
}

export interface ExamListResponse {
  items: ExamSummary[];
  page: number;
  size: number;
  totalItems: number;
  /** Seção (módulo) atual do usuário — pré-seleciona o filtro "Tipo". '' = todas. */
  userSectionId: string;
}

export interface AttemptStartResponse {
  attemptId: string;
  examId: string;
  examTitle: string;
  startedAt: string;
  status: string;
  totalQuestions: number;
  durationMinutes: number;
}

export interface QuestionOption {
  id: string;
  label: string | null;
  text: string;
  position: number;
  isCorrect: boolean;
  /** Comentário/explicação da alternativa (só vem na revisão da prova finalizada). */
  comment: string | null;
}

export interface QuestionResponse {
  questionId: string;
  number: number;
  statement: string | null;
  subject: string | null;
  difficulty: string;
  /** 'single' (escolha única) | 'multiple' (várias corretas). */
  questionType: string;
  options: QuestionOption[];
}

export interface SubjectPerformance {
  subject: string;
  totalQuestions: number;
  correctAnswers: number;
  percentage: number;
}

export interface DifficultyBreakdown {
  easyCorrect: number;
  easyTotal: number;
  mediumCorrect: number;
  mediumTotal: number;
  hardCorrect: number;
  hardTotal: number;
}

/** Nota TRI de uma área (escala própria por área — 100·θ+500). */
export interface TriAreaScore {
  area: string;
  score: number;
  theta: number;
  psd: number;
  itemsUsed: number;
  totalItems: number;
  lowPrecision: boolean;
  /** Procedência dos parâmetros: CALIBRATED (INEP) | SYNTHETIC (não calibrado) | MIXED. */
  source: string;
  /** true → nota linkada à escala oficial do INEP (equalizada); false → métrica interna (estimativa). */
  equalized: boolean;
}

/** Resultado TRI; applied=false → caiu no fallback da estimativa por dificuldade. */
export interface TriResult {
  applied: boolean;
  areas: TriAreaScore[];
}

export interface FinishAttemptResponse {
  attemptId: string;
  status: string;
  score: {
    strategy: string;
    percentage: number;
    correctAnswers: number;
    totalQuestions: number;
    officialScore: boolean;
    estimatedScoreMin: number | null;
    estimatedScoreMax: number | null;
    coherence: string | null;
    difficultyBreakdown: DifficultyBreakdown | null;
  };
  subjectPerformance: SubjectPerformance[];
  avgTimePerQuestionSeconds: number;
  totalTimeSeconds: number;
  xpEarned: number;
  unlockedAchievements?: UnlockedAchievement[];
  triResult?: TriResult | null;
  /** true quando a nota veio ofuscada pelo backend (plano Free reconsultando via GET /result). */
  locked?: boolean;
}

export interface UnlockedAchievement {
  code: string;
  name: string;
  xpReward: number;
  icon: string;
}

export interface AttemptResumeResponse {
  attemptId: string;
  examTitle: string;
  totalQuestions: number;
  durationMinutes: number;
  timeRemainingSeconds: number;
  status: string;
}

export interface AttemptSummary {
  id: string;
  examId: string | null;
  examTitle: string | null;
  status: string;
  totalQuestions: number;
  answeredQuestions: number;
  correctAnswers: number;
  percentage: number;
  startedAt: string;
  finishedAt: string | null;
  timeRemainingSeconds: number | null;
  /** true quando correctAnswers/percentage vêm zerados por ofuscação (plano Free, concluída). */
  locked?: boolean;
}

export interface AttemptAnswerDetail {
  questionNumber: number;
  selectedOptionId: string;
  /** Todas as alternativas marcadas (múltipla escolha). */
  selectedOptionIds: string[];
  isCorrect: boolean;
  correctOptionId: string | null;
}
