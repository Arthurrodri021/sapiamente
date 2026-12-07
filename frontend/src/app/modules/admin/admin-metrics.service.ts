import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ExamAccessPoint, ExamMetrics } from './admin.models';

/** Métricas de utilização das provas (/api/admin/metrics). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminMetricsService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/metrics`;

  /** Métricas de todas as provas (acessos, usuários distintos, concluídas, % média). */
  listExamMetrics(): Observable<ExamMetrics[]> {
    return this.http.get<ExamMetrics[]>(`${this.base}/exams`);
  }

  /** Série de acessos por dia de uma prova nos últimos {@code days} dias. */
  examAccess(examId: string, days: number): Observable<ExamAccessPoint[]> {
    return this.http.get<ExamAccessPoint[]>(`${this.base}/exams/${examId}/access`, {
      params: { days: String(days) },
    });
  }
}
