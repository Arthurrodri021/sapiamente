import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AdminTriService } from './admin-tri.service';
import { environment } from '../../../environments/environment';

describe('AdminTriService', () => {
  let service: AdminTriService;
  let httpMock: HttpTestingController;
  const base = `${environment.apiUrl}/admin/tri`;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AdminTriService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('summary faz GET /admin/tri/summary', () => {
    service.summary().subscribe();
    const req = httpMock.expectOne(`${base}/summary`);
    expect(req.request.method).toBe('GET');
    req.flush({ calibrated: 90, annulled: 2, notCalibrated: 5 });
  });

  it('import envia multipart com file, dScale e source', () => {
    const file = new File(['CO_ITEM;TX_GABARITO\n1;A'], 'itens.csv', { type: 'text/csv' });
    service.import(file, 1.0, 'ENEM 2023').subscribe();

    const req = httpMock.expectOne(`${base}/import`);
    expect(req.request.method).toBe('POST');
    const body = req.request.body as FormData;
    expect(body.get('file')).toBeTruthy();
    expect(body.get('dScale')).toBe('1');
    expect(body.get('source')).toBe('ENEM 2023');
    req.flush({ totalRows: 1, matched: 1, unmatched: 0, calibrated: 1, annulled: 0, invalid: 0, sampleUnmatched: [] });
  });
});
