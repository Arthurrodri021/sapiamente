import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { DailyChallenge, DcAnswer, DcReview } from '../models/daily-challenge.model';

/** Cliente da Dinâmica 1 — Desafio do Dia. */
@Injectable({ providedIn: 'root' })
export class DailyChallengeService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/daily-challenge`;

  /** Só consulta: não liga o relógio (deferStart) — o relógio começa em start(), ao jogar. */
  getToday(): Observable<DailyChallenge> {
    return this.http.get<DailyChallenge>(this.base, { params: { deferStart: 'true' } });
  }

  /** "Jogar": inicia o relógio no servidor (se ainda não começou) e devolve as questões. */
  start(): Observable<DailyChallenge> {
    return this.http.post<DailyChallenge>(`${this.base}/start`, {});
  }

  submit(answers: DcAnswer[]): Observable<DailyChallenge> {
    return this.http.post<DailyChallenge>(`${this.base}/submit`, { answers });
  }

  review(): Observable<DcReview> {
    return this.http.get<DcReview>(`${this.base}/review`);
  }
}
