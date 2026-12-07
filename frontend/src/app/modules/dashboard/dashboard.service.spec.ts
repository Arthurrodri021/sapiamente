import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { DashboardService } from './dashboard.service';
import { DashboardData, PerformanceHistoryResponse } from './dashboard.model';
import { environment } from '../../../environments/environment';

const API = environment.apiUrl;

describe('DashboardService', () => {
  let service: DashboardService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(DashboardService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('getDashboard faz GET /dashboard/me', () => {
    let result: DashboardData | undefined;
    service.getDashboard().subscribe(r => (result = r));

    const req = httpMock.expectOne(`${API}/dashboard/me`);
    expect(req.request.method).toBe('GET');
    req.flush({ weakSubjects: ['Física'] } as Partial<DashboardData>);

    expect(result?.weakSubjects).toEqual(['Física']);
  });

  it('getPerformanceHistory faz GET /dashboard/performance-history', () => {
    let result: PerformanceHistoryResponse | undefined;
    service.getPerformanceHistory().subscribe(r => (result = r));

    const req = httpMock.expectOne(`${API}/dashboard/performance-history`);
    expect(req.request.method).toBe('GET');
    req.flush({ points: [], averagePercentage: 0, trend: 'STABLE' });

    expect(result?.trend).toBe('STABLE');
  });
});
