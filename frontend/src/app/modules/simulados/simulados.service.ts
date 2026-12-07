import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  AttemptAnswerDetail,
  AttemptResumeResponse,
  AttemptStartResponse,
  AttemptSummary,
  ExamListResponse,
  FinishAttemptResponse,
  QuestionResponse,
} from './simulados.model';
import { environment } from '../../../environments/environment';

const API = environment.apiUrl;

@Injectable({ providedIn: 'root' })
export class SimuladosService {
  private http = inject(HttpClient);

  listExams(page = 0, size = 200): Observable<ExamListResponse> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ExamListResponse>(`${API}/exams`, { params });
  }

  /** Inicia a tentativa. `language` (en|es) só é usado em provas com seleção de língua. */
  startAttempt(examId: string, language?: string): Observable<AttemptStartResponse> {
    return this.http.post<AttemptStartResponse>(`${API}/exams/${examId}/attempts`,
      language ? { language } : {});
  }

  getQuestion(attemptId: string, questionNumber: number): Observable<QuestionResponse> {
    return this.http.get<QuestionResponse>(`${API}/attempts/${attemptId}/questions/${questionNumber}`);
  }

  submitAnswer(attemptId: string, questionId: string, selectedOptionIds: string[], timeSpentSeconds = 0): Observable<{ saved: boolean }> {
    return this.http.post<{ saved: boolean }>(`${API}/attempts/${attemptId}/answers`, {
      questionId,
      // Mantém selectedOptionId (primeiro) para compatibilidade; selectedOptionIds cobre múltipla escolha.
      selectedOptionId: selectedOptionIds[0] ?? null,
      selectedOptionIds,
      timeSpentSeconds,
    });
  }

  finishAttempt(attemptId: string): Observable<FinishAttemptResponse> {
    return this.http.post<FinishAttemptResponse>(`${API}/attempts/${attemptId}/finish`, {});
  }

  listAttempts(status?: string): Observable<AttemptSummary[]> {
    const params = status ? new HttpParams().set('status', status) : new HttpParams();
    return this.http.get<AttemptSummary[]>(`${API}/attempts`, { params });
  }

  getAttemptAnswers(attemptId: string): Observable<AttemptAnswerDetail[]> {
    return this.http.get<AttemptAnswerDetail[]>(`${API}/attempts/${attemptId}/answers`);
  }

  /** Resultado (nota/TRI) de uma tentativa já finalizada — para a tela de revisão (read-only). */
  getAttemptResult(attemptId: string): Observable<FinishAttemptResponse> {
    return this.http.get<FinishAttemptResponse>(`${API}/attempts/${attemptId}/result`);
  }

  pauseAttempt(attemptId: string): Observable<{ saved: boolean }> {
    return this.http.post<{ saved: boolean }>(`${API}/attempts/${attemptId}/pause`, {});
  }

  /** (Re)abre a tentativa — tempo restante autoritativo do servidor (à prova de F5). */
  resumeAttempt(attemptId: string): Observable<AttemptResumeResponse> {
    return this.http.post<AttemptResumeResponse>(`${API}/attempts/${attemptId}/resume`, {});
  }

  /** Reporta uma questão com problema (motivo + comentário opcional). */
  reportQuestion(questionId: string, reason: string, comment?: string): Observable<{ reported: boolean }> {
    return this.http.post<{ reported: boolean }>(`${API}/questions/${questionId}/report`, { reason, comment: comment ?? null });
  }
}
