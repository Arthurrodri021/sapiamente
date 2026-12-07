import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Leaderboard } from '../models/ranking.model';

/** Cliente do ranking (fundação das dinâmicas de desafios). */
@Injectable({ providedIn: 'root' })
export class RankingService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/ranking`;

  getLeaderboard(board: string, period: string, limit = 20): Observable<Leaderboard> {
    const params = new HttpParams().set('period', period).set('limit', limit);
    return this.http.get<Leaderboard>(`${this.base}/${board}`, { params });
  }
}
