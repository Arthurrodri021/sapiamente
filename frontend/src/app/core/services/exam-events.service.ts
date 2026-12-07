import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';

/** Uma prova futura para o aluno (GET /api/exam-events). */
export interface StudentExamEvent {
  id: string;
  name: string;
  examType: string;
  /** ISO yyyy-MM-dd. */
  date: string;
  details: string | null;
  daysUntil: number;
  selected: boolean;
}

export interface StudentExamEvents {
  events: StudentExamEvent[];
  hasSelection: boolean;
  /**
   * O que mostrar HOJE ao entrar no app — decidido no servidor POR USUÁRIO (não no navegador, que
   * pode ser compartilhado por várias contas): contagem regressiva, pedir para escolher ou nada.
   */
  popup: 'COUNTDOWN' | 'CHOOSE' | null;
}

/**
 * Datas das provas que o aluno vai prestar: lista as provas futuras, salva a escolha e controla o
 * popup de contagem regressiva (montado no MainLayout; o Perfil reabre em modo de edição).
 */
@Injectable({ providedIn: 'root' })
export class ExamEventsService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/exam-events`;

  readonly data = signal<StudentExamEvents | null>(null);
  /** Pedido explícito para abrir o popup (ex.: "Editar minhas provas" no Perfil). */
  readonly editorRequested = signal(0);

  load(): Observable<StudentExamEvents> {
    return this.http.get<StudentExamEvents>(this.base).pipe(tap(d => this.data.set(d)));
  }

  /** Fechou o popup: o servidor não mostra de novo hoje (sem provas escolhidas, adia 7 dias). */
  dismissPopup(): Observable<void> {
    return this.http.post<void>(`${this.base}/popup/dismiss`, {});
  }

  saveMine(ids: string[]): Observable<StudentExamEvents> {
    return this.http.put<StudentExamEvents>(`${this.base}/mine`, { ids }).pipe(tap(d => this.data.set(d)));
  }

  /** Abre o popup já no modo "escolher provas". */
  openEditor(): void {
    this.editorRequested.update(n => n + 1);
  }
}
