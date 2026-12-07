import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ConversionInsights, DifficultyInsights, InsightsSource } from './admin.models';

/** Área "Inteligência" do admin (/api/admin/insights). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminInsightsService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/insights`;

  /** Onde os alunos mais erram: {@code days} 0 = todo o histórico. */
  difficulties(days: number, source: InsightsSource, examType: string, minAnswers: number): Observable<DifficultyInsights> {
    return this.http.get<DifficultyInsights>(`${this.base}/difficulties`, {
      params: { days: String(days), source, examType, minAnswers: String(minAnswers) },
    });
  }

  /** Por que não viram Premium: alunos cadastrados nos últimos {@code days} dias (0 = todos). */
  conversion(days: number): Observable<ConversionInsights> {
    return this.http.get<ConversionInsights>(`${this.base}/conversion`, { params: { days: String(days) } });
  }
}
