import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { RoletaService } from './roleta.service';
import { SessionState } from './roleta.model';
import { environment } from '../../../environments/environment';

const BASE = `${environment.apiUrl}/roleta`;

function makeSession(overrides: Partial<SessionState> = {}): SessionState {
  return {
    sessionId: 's1',
    trilhaId: 'matematica',
    status: 'ACTIVE',
    diff: 1,
    consecutivos: 0,
    sessionXp: 0,
    sessionCoins: 0,
    livesRemaining: 5,
    totalAnswered: 0,
    totalCorrect: 0,
    livesGate: false,
    maxLives: 5,
    usedQuestionIds: [],
    heartsBlocked: false,
    heartsResetAt: null,
    secondsToReset: 0,
    ...overrides,
  };
}

describe('RoletaService', () => {
  let service: RoletaService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(RoletaService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('getConfig faz GET /config', () => {
    let result: unknown;
    service.getConfig().subscribe(r => (result = r));

    const req = httpMock.expectOne(`${BASE}/config`);
    expect(req.request.method).toBe('GET');
    req.flush({ livesGate: false, maxLives: 5, adFreq: 5, adaptTrigger: 3, regenSec: 600 });

    expect(result).toMatchObject({ maxLives: 5 });
  });

  it('buyHearts faz POST /hearts/buy com o pacote no body', () => {
    service.buyHearts('pack').subscribe();
    const req = httpMock.expectOne(`${BASE}/hearts/buy`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ pack: 'pack' });
    req.flush({ lives: 5, max: 5, blocked: false, resetAt: null, secondsToReset: 0, premium: false });
  });

  it('getTrilhas faz GET /trilhas', () => {
    service.getTrilhas().subscribe();
    const req = httpMock.expectOne(`${BASE}/trilhas`);
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });

  it('getQuestions codifica o trilhaId na URL', () => {
    service.getQuestions('mat e fis').subscribe();
    const req = httpMock.expectOne(`${BASE}/trilhas/mat%20e%20fis/questoes`);
    expect(req.request.method).toBe('GET');
    req.flush({ trilhaId: 'mat e fis', questions: [] });
  });

  it('getQuestions envia excludeIds como query param quando informado (reabastecimento sem repetir)', () => {
    service.getQuestions('matematica', ['q1', 'q2']).subscribe();
    const req = httpMock.expectOne(r => r.url === `${BASE}/trilhas/matematica/questoes`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('excludeIds')).toBe('q1,q2');
    req.flush({ trilhaId: 'matematica', questions: [] });
  });

  it('startSession faz POST /sessions com o trilhaId no body', () => {
    service.startSession('matematica').subscribe();
    const req = httpMock.expectOne(`${BASE}/sessions`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ trilhaId: 'matematica' });
    req.flush(makeSession());
  });

  it('startSession com restart=true pede um novo ciclo da trilha', () => {
    service.startSession('matematica', true).subscribe();
    const req = httpMock.expectOne(`${BASE}/sessions`);
    expect(req.request.body).toEqual({ trilhaId: 'matematica', restart: true });
    req.flush(makeSession());
  });

  it('submitAnswer envia questionId e selectedOptionId', () => {
    service.submitAnswer('s1', 'q9', 'B').subscribe();
    const req = httpMock.expectOne(`${BASE}/sessions/s1/answers`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ questionId: 'q9', selectedOptionId: 'B' });
    req.flush({ correct: true });
  });

  it('finishSession faz POST /finish com body vazio', () => {
    service.finishSession('s1').subscribe();
    const req = httpMock.expectOne(`${BASE}/sessions/s1/finish`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({});
    req.flush({ sessionId: 's1', status: 'FINISHED' });
  });

  it('abandonSession faz POST /abandon com body vazio', () => {
    service.abandonSession('s1').subscribe();
    const req = httpMock.expectOne(`${BASE}/sessions/s1/abandon`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({});
    req.flush({ sessionId: 's1', status: 'ABANDONED', abandoned: true });
  });

  describe('getActiveSession', () => {
    it('retorna a sessão ativa quando existe', () => {
      let result: SessionState | null | undefined;
      service.getActiveSession('matematica').subscribe(r => (result = r));

      const req = httpMock.expectOne(`${BASE}/sessions/active?trilhaId=matematica`);
      expect(req.request.method).toBe('GET');
      req.flush(makeSession());

      expect(result?.sessionId).toBe('s1');
    });

    it('retorna null em caso de erro (sem propagar a exceção)', () => {
      let result: SessionState | null | undefined = makeSession();
      service.getActiveSession('matematica').subscribe(r => (result = r));

      httpMock.expectOne(`${BASE}/sessions/active?trilhaId=matematica`)
        .flush({ message: 'not found' }, { status: 404, statusText: 'Not Found' });

      expect(result).toBeNull();
    });

    it('codifica o trilhaId no query param', () => {
      service.getActiveSession('mat e fis').subscribe();
      const req = httpMock.expectOne(`${BASE}/sessions/active?trilhaId=mat%20e%20fis`);
      req.flush(makeSession({ trilhaId: 'mat e fis' }));
    });
  });
});
