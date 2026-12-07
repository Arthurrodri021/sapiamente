/** Meta (desafio configurado pelo admin) na visão do aluno, com o progresso do ciclo vigente. */
export interface StudentChallenge {
  code: string;
  title: string;
  description: string | null;
  scope: string;        // DAILY | WEEKLY
  goalType: string;     // ANSWER_QUESTIONS | FINISH_SIMULADO | CORRECT_STREAK | KEEP_STREAK
  goalTarget: number;
  progress: number;
  completed: boolean;
  rewardXp: number;
  rewardCoins: number;
  endsAt: string | null;
}
