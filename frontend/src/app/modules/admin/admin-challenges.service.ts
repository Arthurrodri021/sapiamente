import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AdminChallenge } from './admin.models';

/** Payload de criação/edição de desafio (datas em 'YYYY-MM-DD' ou null). */
export interface ChallengePayload {
  code: string;
  title: string;
  description: string | null;
  scope: string;
  goalType: string;
  goalTarget: number;
  /** Filtro de conteúdo (disciplina) ou null = qualquer conteúdo. */
  contentFilter: string | null;
  rewardXp: number;
  rewardCoins: number;
  startsAt: string | null;
  endsAt: string | null;
  active: boolean;
}

/** Cliente HTTP da Área do Administrador — Desafios (/api/admin/challenges). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminChallengesService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/challenges`;

  /** GET lista de desafios (mais recentes primeiro); filtro opcional por ativo. */
  list(active?: boolean): Observable<AdminChallenge[]> {
    let params = new HttpParams();
    if (active !== undefined) params = params.set('active', String(active));
    return this.http.get<AdminChallenge[]>(this.base, { params });
  }

  /** GET disciplinas (subjects) disponíveis para o filtro de conteúdo do desafio. */
  subjects(): Observable<string[]> {
    return this.http.get<string[]>(`${this.base}/subjects`);
  }

  /** POST cria um desafio (o backend normaliza o código para maiúsculas). */
  create(payload: ChallengePayload): Observable<AdminChallenge> {
    return this.http.post<AdminChallenge>(this.base, payload);
  }

  /** PUT edita um desafio. */
  update(id: string, payload: ChallengePayload): Observable<AdminChallenge> {
    return this.http.put<AdminChallenge>(`${this.base}/${id}`, payload);
  }

  /** DELETE remove um desafio. */
  remove(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  /** PATCH alterna o ativo (toggle da linha). */
  setActive(id: string, active: boolean): Observable<AdminChallenge> {
    return this.http.patch<AdminChallenge>(`${this.base}/${id}/active`, { active });
  }
}
