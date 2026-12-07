import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ExamEventsService, StudentExamEvents } from './exam-events.service';
import { environment } from '../../../environments/environment';

const BASE = `${environment.apiUrl}/exam-events`;

const DATA: StudentExamEvents = {
  events: [{ id: 'e1', name: 'ENEM 2026 — 1º dia', examType: 'ENEM', date: '2026-11-08', details: null, daysUntil: 6, selected: true }],
  hasSelection: true,
  popup: 'COUNTDOWN',
};

describe('ExamEventsService', () => {
  let service: ExamEventsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ExamEventsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('load faz GET /exam-events e guarda no signal', () => {
    service.load().subscribe();
    http.expectOne(BASE).flush(DATA);
    expect(service.data()).toEqual(DATA);
  });

  it('saveMine faz PUT /exam-events/mine com os ids', () => {
    service.saveMine(['e1']).subscribe();
    const req = http.expectOne(`${BASE}/mine`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ ids: ['e1'] });
    req.flush(DATA);
    expect(service.data()?.hasSelection).toBe(true);
  });

  it('dismissPopup faz POST /exam-events/popup/dismiss (estado por usuário no servidor)', () => {
    service.dismissPopup().subscribe();
    const req = http.expectOne(`${BASE}/popup/dismiss`);
    expect(req.request.method).toBe('POST');
    req.flush(null);
  });

  it('openEditor sinaliza o pedido de edição', () => {
    const before = service.editorRequested();
    service.openEditor();
    expect(service.editorRequested()).toBe(before + 1);
  });
});
