import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { DashboardData, PerformanceHistoryResponse } from './dashboard.model';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class DashboardService {
  constructor(private http: HttpClient) {}

  getDashboard(): Observable<DashboardData> {
    return this.http.get<DashboardData>(`${environment.apiUrl}/dashboard/me`);
  }

  getPerformanceHistory(): Observable<PerformanceHistoryResponse> {
    return this.http.get<PerformanceHistoryResponse>(`${environment.apiUrl}/dashboard/performance-history`);
  }
}
