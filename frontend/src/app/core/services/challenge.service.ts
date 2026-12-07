import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { StudentChallenge } from '../models/challenge.model';

/** Metas do aluno (desafios do admin) — GET /api/challenges com progresso do ciclo. */
@Injectable({ providedIn: 'root' })
export class ChallengeService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/challenges`;

  list(): Observable<StudentChallenge[]> {
    return this.http.get<StudentChallenge[]>(this.base);
  }
}
