import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import {
  RoletaConfig, TrilhaItem, SessionState, AnswerResult, SessionSummary, HeartsStatus, RoletaStats,
  PowerUpItem, PowerUpGrant, ActivatePowerUpResult
} from './roleta.model';

interface TrilhaQuestionsResponse {
  trilhaId: string;
  questions: import('./roleta.model').RoletaQuestion[];
}

@Injectable({ providedIn: 'root' })
export class RoletaService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/roleta`;

  getConfig(): Observable<RoletaConfig> {
    return this.http.get<RoletaConfig>(`${this.base}/config`);
  }

  /** Evolução de desempenho da roleta (#9). */
  getStats(): Observable<RoletaStats> {
    return this.http.get<RoletaStats>(`${this.base}/stats`);
  }

  getHearts(): Observable<HeartsStatus> {
    return this.http.get<HeartsStatus>(`${this.base}/hearts`);
  }

  /** Compra corações com moedas. 402 quando o saldo é insuficiente. */
  buyHearts(pack: 'single' | 'pack'): Observable<HeartsStatus> {
    return this.http.post<HeartsStatus>(`${this.base}/hearts/buy`, { pack });
  }

  getTrilhas(): Observable<TrilhaItem[]> {
    return this.http.get<TrilhaItem[]>(`${this.base}/trilhas`);
  }

  /**
   * Busca um LOTE (não o banco inteiro) de questões da trilha. `excludeIds` evita repetir
   * questões já obtidas em chamadas anteriores desta sessão — usado para "reabastecer" o pool
   * local quando ele se esgota, sem nunca pedir/expor o acervo completo de uma vez.
   */
  getQuestions(trilhaId: string, excludeIds?: string[]): Observable<TrilhaQuestionsResponse> {
    let params = new HttpParams();
    if (excludeIds && excludeIds.length > 0) {
      params = params.set('excludeIds', excludeIds.join(','));
    }
    return this.http.get<TrilhaQuestionsResponse>(
      `${this.base}/trilhas/${encodeURIComponent(trilhaId)}/questoes`,
      { params }
    );
  }

  /** @param restart "Recomeçar": abre um novo ciclo da trilha (progresso volta a 0%). */
  startSession(trilhaId: string, restart = false): Observable<SessionState> {
    return this.http.post<SessionState>(`${this.base}/sessions`, restart ? { trilhaId, restart } : { trilhaId });
  }

  submitAnswer(sessionId: string, questionId: string, selectedOptionId: string): Observable<AnswerResult> {
    return this.http.post<AnswerResult>(`${this.base}/sessions/${sessionId}/answers`, {
      questionId,
      selectedOptionId
    });
  }

  finishSession(sessionId: string): Observable<SessionSummary> {
    return this.http.post<SessionSummary>(`${this.base}/sessions/${sessionId}/finish`, {});
  }

  abandonSession(sessionId: string): Observable<SessionSummary> {
    return this.http.post<SessionSummary>(`${this.base}/sessions/${sessionId}/abandon`, {});
  }

  getActiveSession(trilhaId: string): Observable<SessionState | null> {
    return this.http.get<SessionState>(`${this.base}/sessions/active?trilhaId=${encodeURIComponent(trilhaId)}`)
      .pipe(catchError(() => of(null)));
  }

  // ── Power-ups ──────────────────────────────────────────────────────────────

  /** Inventário de power-ups do usuário. */
  getPowerUps(): Observable<PowerUpItem[]> {
    return this.http.get<PowerUpItem[]>(`${this.base}/powerups`);
  }

  /** Dobra o power-up ganho (chamado após o usuário assistir ao AD). */
  doublePowerUp(grantId: string): Observable<PowerUpGrant> {
    return this.http.post<PowerUpGrant>(`${this.base}/powerups/grants/${grantId}/double`, {});
  }

  /** Ativa um power-up do inventário na questão atual da sessão. */
  activatePowerUp(sessionId: string, code: string, questionId: string): Observable<ActivatePowerUpResult> {
    return this.http.post<ActivatePowerUpResult>(
      `${this.base}/sessions/${sessionId}/powerups/${code}/activate`, { questionId });
  }
}
