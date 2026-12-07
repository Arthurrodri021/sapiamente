import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { SimuladosService } from './simulados.service';
import { ExamListResponse } from './simulados.model';
import { environment } from '../../../environments/environment';

const API = environment.apiUrl;

describe('SimuladosService', () => {
  let service: SimuladosService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(SimuladosService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  describe('listExams', () => {
    it('usa paginação padrão page=0 e size=200 (carrega todas p/ filtrar no cliente)', () => {
      let result: ExamListResponse | undefined;
      service.listExams().subscribe(r => (result = r));

      const req = httpMock.expectOne(r => r.url === `${API}/exams`);
      expect(req.request.method).toBe('GET');
      expect(req.request.params.get('page')).toBe('0');
      expect(req.request.params.get('size')).toBe('200');
      req.flush({ items: [], page: 0, size: 200, totalItems: 0, userSectionId: '' });

      expect(result?.totalItems).toBe(0);
    });

    it('aceita page e size customizados', () => {
      service.listExams(2, 5).subscribe();

      const req = httpMock.expectOne(r => r.url === `${API}/exams`);
      expect(req.request.params.get('page')).toBe('2');
      expect(req.request.params.get('size')).toBe('5');
      req.flush({ items: [], page: 2, size: 5, totalItems: 0, userSectionId: '' });
    });
  });

  it('startAttempt faz POST /exams/{id}/attempts', () => {
    service.startAttempt('exam-1').subscribe();

    const req = httpMock.expectOne(`${API}/exams/exam-1/attempts`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({});
    req.flush({ attemptId: 'at-1', examId: 'exam-1', status: 'IN_PROGRESS' });
  });

  it('getQuestion faz GET /attempts/{id}/questions/{n}', () => {
    service.getQuestion('at-1', 7).subscribe();

    const req = httpMock.expectOne(`${API}/attempts/at-1/questions/7`);
    expect(req.request.method).toBe('GET');
    req.flush({ questionId: 'q7', number: 7, statement: 'x', subject: null, difficulty: 'MEDIUM', options: [] });
  });

  describe('submitAnswer', () => {
    it('envia questionId, alternativas e tempo gasto', () => {
      service.submitAnswer('at-1', 'q1', ['B'], 42).subscribe();

      const req = httpMock.expectOne(`${API}/attempts/at-1/answers`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ questionId: 'q1', selectedOptionId: 'B', selectedOptionIds: ['B'], timeSpentSeconds: 42 });
      req.flush({ saved: true });
    });

    it('usa timeSpentSeconds=0 como padrão', () => {
      service.submitAnswer('at-1', 'q1', ['A']).subscribe();

      const req = httpMock.expectOne(`${API}/attempts/at-1/answers`);
      expect(req.request.body).toEqual({ questionId: 'q1', selectedOptionId: 'A', selectedOptionIds: ['A'], timeSpentSeconds: 0 });
      req.flush({ saved: true });
    });

    it('múltipla escolha envia o conjunto de alternativas', () => {
      service.submitAnswer('at-1', 'q1', ['A', 'C'], 10).subscribe();

      const req = httpMock.expectOne(`${API}/attempts/at-1/answers`);
      expect(req.request.body).toEqual({ questionId: 'q1', selectedOptionId: 'A', selectedOptionIds: ['A', 'C'], timeSpentSeconds: 10 });
      req.flush({ saved: true });
    });
  });

  it('finishAttempt faz POST /attempts/{id}/finish', () => {
    let status: string | undefined;
    service.finishAttempt('at-1').subscribe(r => (status = r.status));

    const req = httpMock.expectOne(`${API}/attempts/at-1/finish`);
    expect(req.request.method).toBe('POST');
    req.flush({
      attemptId: 'at-1',
      status: 'FINISHED',
      score: {
        strategy: 'SIMPLE', percentage: 80, correctAnswers: 8, totalQuestions: 10,
        officialScore: false, estimatedScoreMin: null, estimatedScoreMax: null,
        coherence: null, difficultyBreakdown: null,
      },
      subjectPerformance: [],
      avgTimePerQuestionSeconds: 30,
      totalTimeSeconds: 600,
      xpEarned: 50,
    });

    expect(status).toBe('FINISHED');
  });

  describe('listAttempts', () => {
    it('sem status não envia query params', () => {
      service.listAttempts().subscribe();

      const req = httpMock.expectOne(r => r.url === `${API}/attempts`);
      expect(req.request.params.keys().length).toBe(0);
      req.flush([]);
    });

    it('com status envia o query param', () => {
      service.listAttempts('FINISHED').subscribe();

      const req = httpMock.expectOne(r => r.url === `${API}/attempts`);
      expect(req.request.params.get('status')).toBe('FINISHED');
      req.flush([]);
    });
  });

  it('getAttemptAnswers faz GET /attempts/{id}/answers', () => {
    service.getAttemptAnswers('at-1').subscribe();

    const req = httpMock.expectOne(`${API}/attempts/at-1/answers`);
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });

  it('pauseAttempt faz POST /pause (servidor congela o tempo)', () => {
    service.pauseAttempt('at-1').subscribe();

    const req = httpMock.expectOne(`${API}/attempts/at-1/pause`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({});
    req.flush({ saved: true });
  });

  it('resumeAttempt faz POST /resume e retorna o tempo restante', () => {
    let res: unknown;
    service.resumeAttempt('at-1').subscribe(r => (res = r));

    const req = httpMock.expectOne(`${API}/attempts/at-1/resume`);
    expect(req.request.method).toBe('POST');
    req.flush({ attemptId: 'at-1', examTitle: 'ENEM', totalQuestions: 90,
      durationMinutes: 330, timeRemainingSeconds: 19680, status: 'IN_PROGRESS' });

    expect(res).toMatchObject({ timeRemainingSeconds: 19680 });
  });

  describe('reportQuestion', () => {
    it('faz POST /questions/{id}/report com motivo e comentário', () => {
      service.reportQuestion('q1', 'GABARITO', 'gabarito errado').subscribe();

      const req = httpMock.expectOne(`${API}/questions/q1/report`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ reason: 'GABARITO', comment: 'gabarito errado' });
      req.flush({ reported: true });
    });

    it('envia comment null quando omitido', () => {
      service.reportQuestion('q1', 'IMAGEM').subscribe();

      const req = httpMock.expectOne(`${API}/questions/q1/report`);
      expect(req.request.body).toEqual({ reason: 'IMAGEM', comment: null });
      req.flush({ reported: true });
    });
  });
});
