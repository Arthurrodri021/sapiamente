import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpEvent, HttpEventType } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import {
  AddImagesResponse, AdminQuestion, ExamListItem, ProvaDetail, ProvaListItem, ProvaStatus,
  ProvaUploadResponse, UpdateProvaMetadataPayload, UpdateQuestionPayload,
} from './admin.models';

/**
 * Evento de progresso de upload.
 * - `progress`: 0–100 (percentual REAL de bytes enviados; null enquanto o total é desconhecido).
 * - `done`: true no evento final; `response` traz o corpo da resposta do backend.
 */
export interface UploadProgress<T> {
  progress: number | null;
  done: boolean;
  response?: T;
}

/** Progresso REAL do processamento no servidor (polling em /progress/{jobId}). */
export interface ImportProgress {
  /** "questions" | "images" | "done" | "pending". */
  phase: string;
  current: number;
  total: number;
  done: boolean;
}

/** Cliente HTTP da Área do Administrador — Provas (/api/admin/provas). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminProvasService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/provas`;

  /**
   * POST multipart: arquivo (.json/.pdf) + imagens opcionais. Emite progresso REAL de envio de bytes.
   * `jobId` (opcional) liga o envio ao progresso de processamento do servidor (ver {@link getProgress}).
   */
  upload(file: File, images: File[] = [], jobId?: string, gabarito?: File | null, replace = false): Observable<UploadProgress<ProvaUploadResponse>> {
    const form = new FormData();
    form.append('file', file);
    for (const img of images) {
      form.append('images', img);
    }
    if (gabarito) form.append('gabarito', gabarito);
    if (replace) form.append('replace', 'true');
    if (jobId) form.append('jobId', jobId);
    return this.http.post<ProvaUploadResponse>(this.base, form, {
      reportProgress: true, observe: 'events',
    }).pipe(map(ev => this.toProgress(ev)));
  }

  /** POST multipart: envia imagens avulsas para uma prova existente (R2). Emite progresso REAL. */
  addImages(provaId: string, images: File[], jobId?: string): Observable<UploadProgress<AddImagesResponse>> {
    const form = new FormData();
    for (const img of images) {
      form.append('images', img);
    }
    if (jobId) form.append('jobId', jobId);
    return this.http.post<AddImagesResponse>(`${this.base}/${provaId}/images`, form, {
      reportProgress: true, observe: 'events',
    }).pipe(map(ev => this.toProgress(ev)));
  }

  /** GET progresso REAL do processamento no servidor para um jobId (polling durante o upload). */
  getProgress(jobId: string): Observable<ImportProgress> {
    return this.http.get<ImportProgress>(`${this.base}/progress/${jobId}`);
  }

  /** Traduz o HttpEvent para o nosso modelo de progresso (percentual de bytes enviados + resposta final). */
  private toProgress<T>(ev: HttpEvent<T>): UploadProgress<T> {
    if (ev.type === HttpEventType.UploadProgress) {
      const pct = ev.total ? Math.round((ev.loaded / ev.total) * 100) : null;
      return { progress: pct, done: false };
    }
    if (ev.type === HttpEventType.Response) {
      return { progress: 100, done: true, response: ev.body ?? undefined };
    }
    return { progress: null, done: false };
  }

  /** GET lista de uploads (mais recentes primeiro), opcionalmente filtrada por status. */
  list(status?: ProvaStatus): Observable<ProvaListItem[]> {
    const params = status ? { status } : undefined;
    return this.http.get<ProvaListItem[]>(this.base, { params });
  }

  /** GET todas as provas do sistema (para edição), com busca (q) e filtro de status opcionais. */
  listExams(q?: string, status?: ProvaStatus): Observable<ExamListItem[]> {
    let params: Record<string, string> = {};
    if (q?.trim()) params['q'] = q.trim();
    if (status) params['status'] = status;
    return this.http.get<ExamListItem[]>(`${this.base}/exams`, { params });
  }

  /** PATCH muda o status da prova: publicar / rascunho / agendar. */
  updateStatus(provaId: string, status: 'DRAFT' | 'PUBLISHED' | 'SCHEDULED'): Observable<void> {
    return this.http.patch<void>(`${this.base}/${provaId}/status`, { status });
  }

  /** GET detalhe da prova para revisão (questões com gabarito). */
  getDetail(provaId: string): Observable<ProvaDetail> {
    return this.http.get<ProvaDetail>(`${this.base}/${provaId}`);
  }

  /**
   * GET o conteúdo da prova no schema de importação (inverso do upload).
   * Retorna o objeto JSON ({exam, questions}) reimportável.
   */
  exportExam(provaId: string): Observable<unknown> {
    return this.http.get<unknown>(`${this.base}/${provaId}/export`);
  }

  /** PUT edita uma questão (enunciado, dificuldade, disciplina, tipo, alternativas). */
  updateQuestion(provaId: string, questionId: string, payload: UpdateQuestionPayload): Observable<AdminQuestion> {
    return this.http.put<AdminQuestion>(`${this.base}/${provaId}/questions/${questionId}`, payload);
  }

  /** POST adiciona uma questão em branco (5 alternativas A–E) à prova. */
  addQuestion(provaId: string): Observable<AdminQuestion> {
    return this.http.post<AdminQuestion>(`${this.base}/${provaId}/questions`, {});
  }

  /** DELETE remove uma questão da prova. */
  deleteQuestion(provaId: string, questionId: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${provaId}/questions/${questionId}`);
  }

  /** PUT edita os metadados da prova (nome, tipo, ano, dia, duração, tags). */
  updateMetadata(provaId: string, payload: UpdateProvaMetadataPayload): Observable<void> {
    return this.http.put<void>(`${this.base}/${provaId}`, payload);
  }

  /** DELETE exclui a prova inteira (questões, alternativas e uploads). */
  deleteProva(provaId: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${provaId}`);
  }
}
