import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

/** KPIs operacionais (dados reais do banco). */
export interface DashboardOperational {
  totalUsers: number;
  newUsers7d: number;
  newUsers30d: number;
  activeUsersToday: number;
  totalExams: number;
  publishedExams: number;
  totalQuestions: number;
  attemptsToday: number;
  attemptsWeek: number;
  totalAttempts: number;
  pendingReports: number;
  activeCoupons: number;
  activeSubscriptions: number;
  estimatedMonthlyRevenue: number;
  planBreakdown: { planId: string; planName: string; subscriptions: number }[];
}

/** Observabilidade real (Micrometer). Séries/DAU/logs ficam indisponíveis (Prometheus/Loki, Fase 9). */
export interface DashboardSystem {
  totalRequests: number;
  errorRequests: number;
  errorRatePct: number;
  avgLatencyMs: number;
  status2xx: number;
  status3xx: number;
  status4xx: number;
  status5xx: number;
  topEndpoints: { uri: string; count: number }[];
  jvmMemUsedMb: number;
  jvmMemMaxMb: number;
  uptimeSeconds: number;
  dbPoolActive: number | null;
  dbPoolIdle: number | null;
  dbPoolMax: number | null;
  reqPerMinSeries: { epochSeconds: number; value: number }[];
  recentLogs: { time: string; message: string }[];
  timeSeriesAvailable: boolean;
  liveLogsAvailable: boolean;
}

export interface DashboardResponse {
  operational: DashboardOperational;
  system: DashboardSystem;
}

/** Cliente HTTP da Visão geral do admin (GET /api/admin/dashboard). Exige role ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminDashboardService {
  private http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/admin/dashboard`;

  get(): Observable<DashboardResponse> {
    return this.http.get<DashboardResponse>(this.base);
  }
}
