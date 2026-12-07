import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

/** Prova cadastrada (data para a contagem regressiva e os lembretes dos alunos). */
export interface AdminExamEvent {
  id: string;
  name: string;
  examType: string;
  /** yyyy-MM-dd */
  date: string;
  details: string | null;
  active: boolean;
  /** Alunos que marcaram que vão prestar. */
  students: number;
}

export interface AdminExamEventPayload {
  name: string;
  examType: string;
  date: string;
  details: string | null;
  active: boolean;
}

/** Cliente HTTP do admin — Datas de prova (/api/admin/exam-events). Exige ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminExamEventsService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/exam-events`;

  list(): Observable<AdminExamEvent[]> {
    return this.http.get<AdminExamEvent[]>(this.base);
  }

  create(payload: AdminExamEventPayload): Observable<AdminExamEvent> {
    return this.http.post<AdminExamEvent>(this.base, payload);
  }

  update(id: string, payload: AdminExamEventPayload): Observable<AdminExamEvent> {
    return this.http.put<AdminExamEvent>(`${this.base}/${id}`, payload);
  }

  remove(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }
}
