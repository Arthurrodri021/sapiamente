import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AdminProvasService } from './admin-provas.service';
import { environment } from '../../../environments/environment';

const BASE = `${environment.apiUrl}/admin/provas`;

describe('AdminProvasService', () => {
  let service: AdminProvasService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AdminProvasService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('upload faz POST multipart com file + images', () => {
    const file = new File(['{}'], 'enem.json', { type: 'application/json' });
    const img = new File(['x'], 'Q1.png', { type: 'image/png' });

    service.upload(file, [img]).subscribe();

    const req = httpMock.expectOne(BASE);
    expect(req.request.method).toBe('POST');
    expect(req.request.body instanceof FormData).toBe(true);
    const form = req.request.body as FormData;
    expect(form.getAll('file').length).toBe(1);
    expect(form.getAll('images').length).toBe(1);
    req.flush({ uploadId: 'u1', provaId: 'p1', questoesDetectadas: 0, imagensDetectadas: 1, status: 'DRAFT', avisos: [] });
  });

  it('addImages faz POST multipart em /{prova}/images', () => {
    const img = new File(['x'], 'Q3.png', { type: 'image/png' });

    service.addImages('p1', [img]).subscribe();

    const req = httpMock.expectOne(`${BASE}/p1/images`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body instanceof FormData).toBe(true);
    expect((req.request.body as FormData).getAll('images').length).toBe(1);
    req.flush({ stored: 1, warnings: [] });
  });

  it('list faz GET sem status', () => {
    service.list().subscribe();
    const req = httpMock.expectOne(BASE);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.has('status')).toBe(false);
    req.flush([]);
  });

  it('list passa o filtro de status', () => {
    service.list('PUBLISHED').subscribe();
    const req = httpMock.expectOne(r => r.url === BASE && r.params.get('status') === 'PUBLISHED');
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });

  it('listExams faz GET em /exams com q e status', () => {
    service.listExams('enem', 'PUBLISHED').subscribe();
    const req = httpMock.expectOne(r =>
      r.url === `${BASE}/exams` && r.params.get('q') === 'enem' && r.params.get('status') === 'PUBLISHED');
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });

  it('updateStatus faz PATCH no provaId', () => {
    service.updateStatus('p1', 'PUBLISHED').subscribe();
    const req = httpMock.expectOne(`${BASE}/p1/status`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ status: 'PUBLISHED' });
    req.flush(null);
  });

  it('getDetail faz GET no provaId', () => {
    service.getDetail('p1').subscribe();
    const req = httpMock.expectOne(`${BASE}/p1`);
    expect(req.request.method).toBe('GET');
    req.flush({ provaId: 'p1', questions: [] });
  });

  it('updateQuestion faz PUT com o payload', () => {
    const payload = { statement: 's', difficulty: 'HARD', subject: 'Mat', questionType: 'single',
      answers: [{ label: 'A', text: 'a', correct: true, comment: null }],
      tags: ['mecanica'], internalNote: 'obs', metadata: [{ key: 'competencia', value: 'C5' }] };
    service.updateQuestion('p1', 'q1', payload).subscribe();
    const req = httpMock.expectOne(`${BASE}/p1/questions/q1`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual(payload);
    req.flush({ id: 'q1', answers: [] });
  });

  it('addQuestion faz POST em /{prova}/questions', () => {
    service.addQuestion('p1').subscribe();
    const req = httpMock.expectOne(`${BASE}/p1/questions`);
    expect(req.request.method).toBe('POST');
    req.flush({ id: 'q9', answers: [] });
  });

  it('deleteQuestion faz DELETE na questão', () => {
    service.deleteQuestion('p1', 'q1').subscribe();
    const req = httpMock.expectOne(`${BASE}/p1/questions/q1`);
    expect(req.request.method).toBe('DELETE');
    req.flush(null);
  });

  it('updateMetadata faz PUT em /{prova}', () => {
    const payload = { name: 'N', examType: 'ENEM', year: 2024, examDay: 1, durationMinutes: 300, tags: ['x'], hasLanguageSelection: false };
    service.updateMetadata('p1', payload).subscribe();
    const req = httpMock.expectOne(`${BASE}/p1`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual(payload);
    req.flush(null);
  });

  it('deleteProva faz DELETE na prova', () => {
    service.deleteProva('p1').subscribe();
    const req = httpMock.expectOne(`${BASE}/p1`);
    expect(req.request.method).toBe('DELETE');
    req.flush(null);
  });
});
