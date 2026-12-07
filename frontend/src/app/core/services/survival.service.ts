import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { SurvivalAnswer, SurvivalState } from '../models/survival.model';

/** Cliente da Dinâmica 3 (Morte Súbita): iniciar/retomar rodada e responder questão a questão. */
@Injectable({ providedIn: 'root' })
export class SurvivalService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/survival`;

  /** Inicia uma rodada nova ou retoma a que estiver em andamento. */
  start(): Observable<SurvivalState> {
    return this.http.post<SurvivalState>(`${this.base}/start`, {});
  }

  /** Responde a questão pendente da rodada. */
  answer(runId: string, selectedOptionId: string): Observable<SurvivalAnswer> {
    return this.http.post<SurvivalAnswer>(`${this.base}/answer`, { runId, selectedOptionId });
  }
}
