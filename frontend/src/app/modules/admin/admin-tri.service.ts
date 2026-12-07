import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface TriSummary {
  calibrated: number;
  annulled: number;
  notCalibrated: number;
}

export interface TriImportResult {
  totalRows: number;
  matched: number;
  unmatched: number;
  calibrated: number;
  annulled: number;
  invalid: number;
  sampleUnmatched: string[];
}

export interface EquatingRow {
  area: string;
  slope: number;
  intercept: number;
  r: number | null;
  rmse: number | null;
  nSample: number | null;
}

export interface EquatingImportResult {
  examId: string;
  imported: number;
  areas: EquatingRow[];
  warnings: string[];
}

/** Distribuição de dificuldade de uma área após a reclassificação pela TRI. */
export interface AreaDifficulty {
  area: string;
  total: number;
  easy: number;
  medium: number;
  hard: number;
}

/** Resultado de POST /admin/tri/recalculate-difficulty (terços por área). */
export interface DifficultyRecalcResult {
  calibrated: number;
  changed: number;
  areas: AreaDifficulty[];
}

/** Cliente HTTP do import de parâmetros TRI (microdados INEP) — /api/admin/tri. Exige ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminTriService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/tri`;

  /** Reclassifica a dificuldade das questões calibradas em terços por área (pelo b da TRI). */
  recalculateDifficulty(): Observable<DifficultyRecalcResult> {
    return this.http.post<DifficultyRecalcResult>(`${this.base}/recalculate-difficulty`, {});
  }

  summary(): Observable<TriSummary> {
    return this.http.get<TriSummary>(`${this.base}/summary`);
  }

  import(file: File, dScale: number, source: string): Observable<TriImportResult> {
    const form = new FormData();
    form.append('file', file);
    form.append('dScale', String(dScale));
    if (source) form.append('source', source);
    return this.http.post<TriImportResult>(`${this.base}/import`, form);
  }

  /** Importa os coeficientes de equalização (CSV gerado offline) de uma prova. */
  importEquating(examId: string, file: File): Observable<EquatingImportResult> {
    const form = new FormData();
    form.append('examId', examId);
    form.append('file', file);
    return this.http.post<EquatingImportResult>(`${this.base}/equating`, form);
  }
}
