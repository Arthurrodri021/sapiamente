import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { RoletaMetrics, RoletaQuestionSearchItem, RoletaTrilhaAdmin } from './admin.models';

/** Payload de criação/edição de roleta. */
export interface RoletaTrilhaPayload {
  name: string;
  emoji: string;
  description: string | null;
  area: string | null;
  planGate: string;        // FREE | PREMIUM
  selectionMode: string;   // TAGS | QUESTIONS
  tags: string[];
  questionIds: string[];
  active: boolean;
  position?: number;
}

/** Cliente HTTP da Área do Administrador — Roleta (/api/admin/roleta). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminRoletaService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/roleta`;

  list(): Observable<RoletaTrilhaAdmin[]> {
    return this.http.get<RoletaTrilhaAdmin[]>(`${this.base}/trilhas`);
  }

  create(payload: RoletaTrilhaPayload): Observable<RoletaTrilhaAdmin> {
    return this.http.post<RoletaTrilhaAdmin>(`${this.base}/trilhas`, payload);
  }

  update(id: string, payload: RoletaTrilhaPayload): Observable<RoletaTrilhaAdmin> {
    return this.http.put<RoletaTrilhaAdmin>(`${this.base}/trilhas/${id}`, payload);
  }

  remove(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/trilhas/${id}`);
  }

  searchQuestions(subject: string, tag: string, q: string): Observable<RoletaQuestionSearchItem[]> {
    let params = new HttpParams();
    if (subject) params = params.set('subject', subject);
    if (tag) params = params.set('tag', tag);
    if (q) params = params.set('q', q);
    return this.http.get<RoletaQuestionSearchItem[]>(`${this.base}/questions/search`, { params });
  }

  metrics(): Observable<RoletaMetrics[]> {
    return this.http.get<RoletaMetrics[]>(`${this.base}/metrics`);
  }

  /** Customiza uma trilha por disciplina (nome/emoji/descrição/plano). */
  saveSubjectOverride(payload: SubjectOverridePayload): Observable<void> {
    return this.http.put<void>(`${this.base}/subjects`, payload);
  }

  /** Restaura uma trilha por disciplina ao padrão automático. */
  resetSubject(subject: string): Observable<void> {
    let params = new HttpParams().set('subject', subject);
    return this.http.delete<void>(`${this.base}/subjects`, { params });
  }
}

/** Payload de customização de trilha por disciplina. */
export interface SubjectOverridePayload {
  subject: string;
  name: string | null;
  emoji: string | null;
  description: string | null;
  planGate: string;
}
