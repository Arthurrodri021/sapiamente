import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { RoletaQuestion } from '../roleta/roleta.model';
import { environment } from '../../../environments/environment';

export interface PublicAnswerResult {
  correct: boolean;
  correctOptionId: string | null;
}

interface GuestQuestionsResponse {
  trilhaId: string;
  questions: RoletaQuestion[];
}

/** Disciplina disponível na seleção pública da Trilha (visitante sem login). */
export interface PublicTrilhaSubject {
  subject: string;
  name: string;
  description: string;
  emoji: string;
  questionCount: number;
}

/**
 * Roleta guest — chamadas aos endpoints públicos (sem autenticação).
 * Serve um lote de questões sem gabarito e valida cada resposta no servidor.
 */
@Injectable({ providedIn: 'root' })
export class GuestRoletaService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/public/roleta`;

  /** Disciplinas disponíveis na seleção da Trilha (sem login) — alimenta os cards do visitante. */
  getSubjects(): Observable<PublicTrilhaSubject[]> {
    return this.http.get<PublicTrilhaSubject[]>(`${this.base}/subjects`);
  }

  getQuestions(limit = 10): Observable<GuestQuestionsResponse> {
    return this.http.get<GuestQuestionsResponse>(`${this.base}/questions?limit=${limit}`);
  }

  answer(questionId: string, selectedOptionId: string): Observable<PublicAnswerResult> {
    return this.http.post<PublicAnswerResult>(`${this.base}/answer`, { questionId, selectedOptionId });
  }
}
