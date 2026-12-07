import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AdminReportsService } from './admin-reports.service';
import { environment } from '../../../environments/environment';

describe('AdminReportsService', () => {
  let service: AdminReportsService;
  let httpMock: HttpTestingController;
  const base = `${environment.apiUrl}/admin/reported-questions`;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AdminReportsService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('list mapeia questionId→id e atualiza o contador do badge', () => {
    let rows: { id: string; reports: number }[] | undefined;
    service.list().subscribe(r => (rows = r));

    const req = httpMock.expectOne(base);
    expect(req.request.method).toBe('GET');
    req.flush([
      { questionId: 'q1', reports: 3, statement: 'Enunciado', subject: 'Física', topReason: 'Gabarito incorreto' },
      { questionId: 'q2', reports: 1, statement: 'Outro', subject: 'História', topReason: 'Outro' },
    ]);

    expect(rows?.length).toBe(2);
    expect(rows?.[0].id).toBe('q1');
    expect(service.count()).toBe(2);
  });

  it('resolve faz POST /{id}/resolve com a ação', () => {
    service.resolve('q1', 'remover').subscribe();

    const req = httpMock.expectOne(`${base}/q1/resolve`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ action: 'remover' });
    req.flush(null);
  });

  it('detail mapeia o detalhe (denúncias, motivos e opções)', () => {
    let d: { id: string; examId: string | null; totalReports: number } | undefined;
    service.detail('q1').subscribe(r => (d = r));

    const req = httpMock.expectOne(`${base}/q1`);
    expect(req.request.method).toBe('GET');
    req.flush({
      questionId: 'q1', examId: 'ex1', statement: 'Enunciado', subject: 'Física',
      language: 'pt_br', questionType: 'single', totalReports: 2,
      reasonBreakdown: [{ reason: 'GABARITO', label: 'Gabarito incorreto', count: 2 }],
      reports: [{ reporter: 'Ana', reason: 'GABARITO', label: 'Gabarito incorreto', comment: 'errado', createdAt: '2026-06-27T10:00:00Z' }],
      options: [{ label: 'A', text: 'a', correct: true, comment: null }],
    });

    expect(d?.id).toBe('q1');
    expect(d?.examId).toBe('ex1');
    expect(d?.totalReports).toBe(2);
  });

  it('history faz GET /history e mapeia as resoluções', () => {
    let rows: { id: string; action: string }[] | undefined;
    service.history().subscribe(r => (rows = r));

    const req = httpMock.expectOne(`${base}/history`);
    expect(req.request.method).toBe('GET');
    req.flush([
      { questionId: 'q1', statement: 'E', subject: 'Física', reports: 3,
        topReason: 'Imagem não carrega', action: 'REMOVIDO', resolvedBy: 'a@x.com', resolvedAt: '2026-06-27T10:00:00Z' },
    ]);

    expect(rows?.length).toBe(1);
    expect(rows?.[0].id).toBe('q1');
    expect(rows?.[0].action).toBe('REMOVIDO');
  });
});
