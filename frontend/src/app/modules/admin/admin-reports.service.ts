import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ReportedQuestion, ReportedQuestionDetail, ResolvedReport } from './admin.models';

/** Resposta do backend (GET /api/admin/reported-questions). */
interface ReportedQuestionApi {
  questionId: string;
  reports: number;
  statement: string;
  subject: string;
  topReason: string;
}

/** Resposta do backend (GET /api/admin/reported-questions/{id}). */
interface ReportedQuestionDetailApi {
  questionId: string;
  examId: string | null;
  statement: string;
  subject: string;
  language: string;
  questionType: string;
  totalReports: number;
  reasonBreakdown: { reason: string; label: string; count: number }[];
  reports: { reporter: string; reason: string; label: string; comment: string | null; createdAt: string }[];
  options: { label: string; text: string; correct: boolean; comment: string | null }[];
}

/** Resposta do backend (GET /api/admin/reported-questions/history). */
interface ResolvedReportApi {
  questionId: string;
  statement: string;
  subject: string;
  reports: number;
  topReason: string;
  action: 'REVISADO' | 'REMOVIDO';
  resolvedBy: string | null;
  resolvedAt: string;
}

/**
 * Cliente HTTP da Área do Administrador — Questões reportadas (/api/admin/reported-questions).
 * Exige role ADMIN. Mantém `count` (signal) para o badge da sidebar.
 */
@Injectable({ providedIn: 'root' })
export class AdminReportsService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/reported-questions`;

  /** Total de questões na fila de moderação (badge da sidebar). */
  readonly count = signal(0);

  /** GET fila de moderação (mais reportadas primeiro) e atualiza o badge. */
  list(): Observable<ReportedQuestion[]> {
    return this.http.get<ReportedQuestionApi[]>(this.base).pipe(
      map(rows => rows.map(r => ({
        id: r.questionId,
        reports: r.reports,
        statement: r.statement,
        subject: r.subject,
        topReason: r.topReason,
      }))),
      tap(rows => this.count.set(rows.length)),
    );
  }

  /** GET detalhe de uma questão reportada (denúncias, motivos e a questão p/ preview/edição). */
  detail(questionId: string): Observable<ReportedQuestionDetail> {
    return this.http.get<ReportedQuestionDetailApi>(`${this.base}/${encodeURIComponent(questionId)}`).pipe(
      map(d => ({
        id: d.questionId,
        examId: d.examId,
        statement: d.statement,
        subject: d.subject,
        language: d.language,
        questionType: d.questionType,
        totalReports: d.totalReports,
        reasonBreakdown: d.reasonBreakdown,
        reports: d.reports,
        options: d.options,
      })),
    );
  }

  /** GET histórico de moderação (denúncias já resolvidas). */
  history(): Observable<ResolvedReport[]> {
    return this.http.get<ResolvedReportApi[]>(`${this.base}/history`).pipe(
      map(rows => rows.map(r => ({
        id: r.questionId,
        statement: r.statement,
        subject: r.subject,
        reports: r.reports,
        topReason: r.topReason,
        action: r.action,
        resolvedBy: r.resolvedBy,
        resolvedAt: r.resolvedAt,
      }))),
    );
  }

  /** POST resolve a questão reportada: 'revisar' (dispensa) ou 'remover' (exclui). */
  resolve(questionId: string, action: 'revisar' | 'remover'): Observable<void> {
    return this.http.post<void>(`${this.base}/${encodeURIComponent(questionId)}/resolve`, { action });
  }

  /** Recarrega só o contador do badge (sem assinar o resultado no chamador). */
  refreshCount(): void {
    this.list().subscribe({ error: () => {} });
  }
}
