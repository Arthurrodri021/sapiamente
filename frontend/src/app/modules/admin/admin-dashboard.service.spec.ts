import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AdminDashboardService, DashboardResponse } from './admin-dashboard.service';
import { environment } from '../../../environments/environment';

describe('AdminDashboardService', () => {
  let service: AdminDashboardService;
  let httpMock: HttpTestingController;
  const base = `${environment.apiUrl}/admin/dashboard`;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AdminDashboardService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('get faz GET /admin/dashboard', () => {
    let res: DashboardResponse | undefined;
    service.get().subscribe(r => (res = r));

    const req = httpMock.expectOne(base);
    expect(req.request.method).toBe('GET');
    req.flush({
      operational: {
        totalUsers: 100, newUsers7d: 5, newUsers30d: 12, activeUsersToday: 8,
        totalExams: 10, publishedExams: 7, totalQuestions: 450,
        attemptsToday: 3, attemptsWeek: 20, totalAttempts: 200,
        pendingReports: 2, activeCoupons: 1, activeSubscriptions: 2,
        estimatedMonthlyRevenue: 54.82, planBreakdown: [],
      },
      system: {
        totalRequests: 4, errorRequests: 1, errorRatePct: 25, avgLatencyMs: 18,
        status2xx: 3, status3xx: 0, status4xx: 0, status5xx: 1, topEndpoints: [],
        jvmMemUsedMb: 120, jvmMemMaxMb: 512, uptimeSeconds: 3600,
        dbPoolActive: 1, dbPoolIdle: 4, dbPoolMax: 5,
        reqPerMinSeries: [], recentLogs: [],
        timeSeriesAvailable: false, liveLogsAvailable: false,
      },
    });

    expect(res?.operational.totalUsers).toBe(100);
    expect(res?.system.errorRatePct).toBe(25);
  });
});
