import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { MarathonAnswer, MarathonState, MarathonSummary } from '../models/marathon.model';

/** Cliente da Dinâmica 2 (Maratona): iniciar/retomar sessão, responder e encerrar. */
@Injectable({ providedIn: 'root' })
export class MarathonService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/marathon`;

  /** Inicia uma sessão nova ou retoma a que estiver em andamento. */
  start(): Observable<MarathonState> {
    return this.http.post<MarathonState>(`${this.base}/start`, {});
  }

  /** Responde a questão pendente da sessão. */
  answer(sessionId: string, selectedOptionId: string): Observable<MarathonAnswer> {
    return this.http.post<MarathonAnswer>(`${this.base}/answer`, { sessionId, selectedOptionId });
  }

  /** Encerra a sessão em andamento e retorna o resumo. */
  end(): Observable<MarathonSummary> {
    return this.http.post<MarathonSummary>(`${this.base}/end`, {});
  }
}
