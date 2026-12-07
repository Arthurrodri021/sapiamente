import { TestBed } from '@angular/core/testing';
import { ApplicationRef, signal, WritableSignal } from '@angular/core';
import { of } from 'rxjs';
import { SessionService } from './session.service';
import { AuthService } from './auth.service';
import { AuthResponse, UserSummary } from '../models/auth.model';

/** Flusha os effects pendentes (zoneless): TestBed.tick() quando disponível. */
function flushEffects(): void {
  const tb = TestBed as unknown as { tick?: () => void };
  if (typeof tb.tick === 'function') tb.tick();
  else TestBed.inject(ApplicationRef).tick();
}

const USER: UserSummary = { id: 'u1', name: 'Ana', email: 'a@e.com', roles: ['STUDENT'], plan: 'FREE' };
function authResp(): AuthResponse {
  return { accessToken: 'a', refreshToken: 'r', tokenType: 'Bearer', expiresIn: 3600, user: USER };
}

describe('SessionService', () => {
  let currentUser: WritableSignal<UserSummary | null>;
  let auth: {
    currentUser: WritableSignal<UserSummary | null>;
    getAccessToken: ReturnType<typeof vi.fn>;
    getAccessTokenExpMs: ReturnType<typeof vi.fn>;
    refreshToken: ReturnType<typeof vi.fn>;
    logout: ReturnType<typeof vi.fn>;
  };
  let service: SessionService;

  function setup(): void {
    currentUser = signal<UserSummary | null>(null);
    auth = {
      currentUser,
      getAccessToken: vi.fn(() => 'token'),
      // exp sempre ~1h à frente → nunca dispara o refresh proativo nestes testes.
      getAccessTokenExpMs: vi.fn(() => Date.now() + 3600_000),
      refreshToken: vi.fn(() => of(authResp())),
      logout: vi.fn(),
    };
    TestBed.configureTestingModule({ providers: [{ provide: AuthService, useValue: auth }] });
    service = TestBed.inject(SessionService);
    flushEffects(); // effect inicial (usuário nulo → stop)
  }

  afterEach(() => vi.useRealTimers());

  it('beginExam/endExam alternam o modo prova', () => {
    setup();
    expect(service.isExamMode()).toBe(false);
    service.beginExam();
    expect(service.isExamMode()).toBe(true);
    service.endExam();
    expect(service.isExamMode()).toBe(false);
  });

  it('continueSession renova o token e limpa o aviso', () => {
    setup();
    service.continueSession();
    expect(auth.refreshToken).toHaveBeenCalled();
    expect(service.warning()).toBe(false);
  });

  it('avisa perto do limite de inatividade e desloga ao estourar', () => {
    vi.useFakeTimers();
    setup();
    currentUser.set(USER); // dispara o effect → start() (cria o interval de vigilância)
    flushEffects();

    // 20 min sem interação → dentro da janela de aviso (limite 21 min, aviso 1 min antes).
    vi.advanceTimersByTime(20 * 60 * 1000 + 1000);
    expect(service.warning()).toBe(true);
    expect(auth.logout).not.toHaveBeenCalled();

    // Passou dos 21 min → logout por inatividade.
    vi.advanceTimersByTime(1 * 60 * 1000);
    expect(auth.logout).toHaveBeenCalled();
  });

  it('durante o simulado nunca avisa nem desloga por inatividade', () => {
    vi.useFakeTimers();
    setup();
    currentUser.set(USER);
    flushEffects();
    service.beginExam();

    vi.advanceTimersByTime(40 * 60 * 1000); // bem além do limite de inatividade
    expect(service.warning()).toBe(false);
    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('renova o access token silenciosamente quando perto de expirar (ativo)', () => {
    vi.useFakeTimers();
    setup();
    // Token expira em 30 s → dentro do skew de 90 s → deve renovar sozinho.
    auth.getAccessTokenExpMs.mockImplementation(() => Date.now() + 30_000);
    currentUser.set(USER);
    flushEffects();

    vi.advanceTimersByTime(1000); // um tick basta
    expect(auth.refreshToken).toHaveBeenCalled();
  });
});
