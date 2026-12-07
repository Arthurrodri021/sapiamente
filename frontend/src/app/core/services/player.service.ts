import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, of } from 'rxjs';
import { tap } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { PlayerCard } from '../models/ranking.model';

/** Cartão de jogador (hover no ranking): nome, rankings e conquistas. Com cache por usuário. */
@Injectable({ providedIn: 'root' })
export class PlayerService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/public/players`;
  private readonly cache = new Map<string, PlayerCard>();

  getCard(userId: string): Observable<PlayerCard> {
    const cached = this.cache.get(userId);
    if (cached) return of(cached);
    return this.http.get<PlayerCard>(`${this.base}/${userId}`).pipe(tap(c => this.cache.set(userId, c)));
  }
}
