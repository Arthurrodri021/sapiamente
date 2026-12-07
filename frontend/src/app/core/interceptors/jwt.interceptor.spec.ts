import { TestBed } from '@angular/core/testing';
import { HttpClient, HttpErrorResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { jwtInterceptor } from './jwt.interceptor';
import { AuthService } from '../services/auth.service';

describe('jwtInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let authMock: {
    getAccessToken: ReturnType<typeof vi.fn>;
    refreshToken: ReturnType<typeof vi.fn>;
    logout: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    authMock = {
      getAccessToken: vi.fn(() => 'token-abc'),
      refreshToken: vi.fn(),
      logout: vi.fn(),
    };
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([jwtInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: authMock },
        { provide: Router, useValue: { navigate: vi.fn() } },
      ],
    });
    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('adiciona o header Authorization: Bearer <token> em rotas protegidas', () => {
    http.get('/api/dashboard/me').subscribe();

    const req = httpMock.expectOne('/api/dashboard/me');
    expect(req.request.headers.get('Authorization')).toBe('Bearer token-abc');
    req.flush({});
  });

  it('NÃO adiciona o header em rotas de /auth/', () => {
    http.post('/api/auth/login', {}).subscribe();

    const req = httpMock.expectOne('/api/auth/login');
    expect(req.request.headers.has('Authorization')).toBe(false);
    expect(authMock.getAccessToken).not.toHaveBeenCalled();
    req.flush({});
  });

  it('não adiciona header quando não há token armazenado', () => {
    authMock.getAccessToken.mockReturnValue(null);
    http.get('/api/exams').subscribe();

    const req = httpMock.expectOne('/api/exams');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('em 401, dispara refresh e reenvia a requisição original com o novo token', () => {
    authMock.refreshToken.mockReturnValue(of({ accessToken: 'novo-token' }));
    let result: unknown;

    http.get('/api/dashboard/me').subscribe(r => (result = r));

    const first = httpMock.expectOne('/api/dashboard/me');
    expect(first.request.headers.get('Authorization')).toBe('Bearer token-abc');
    first.flush({ message: 'expired' }, { status: 401, statusText: 'Unauthorized' });

    const retry = httpMock.expectOne('/api/dashboard/me');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer novo-token');
    retry.flush({ ok: true });

    expect(authMock.refreshToken).toHaveBeenCalledTimes(1);
    expect(result).toEqual({ ok: true });
    expect(authMock.logout).not.toHaveBeenCalled();
  });

  it('quando o refresh falha, faz logout e propaga o erro', () => {
    const refreshError = new Error('refresh inválido');
    authMock.refreshToken.mockReturnValue(throwError(() => refreshError));
    let captured: unknown;

    http.get('/api/dashboard/me').subscribe({ error: e => (captured = e) });

    httpMock.expectOne('/api/dashboard/me')
      .flush({}, { status: 401, statusText: 'Unauthorized' });

    expect(authMock.logout).toHaveBeenCalledTimes(1);
    expect(captured).toBe(refreshError);
  });

  it('401 em rota de /auth/ NÃO dispara refresh (erro propagado direto)', () => {
    let captured: HttpErrorResponse | undefined;

    http.post('/api/auth/login', {}).subscribe({ error: e => (captured = e) });

    httpMock.expectOne('/api/auth/login')
      .flush({}, { status: 401, statusText: 'Unauthorized' });

    expect(authMock.refreshToken).not.toHaveBeenCalled();
    expect(authMock.logout).not.toHaveBeenCalled();
    expect(captured?.status).toBe(401);
  });

  it('erros que não são 401 são propagados sem refresh', () => {
    let captured: HttpErrorResponse | undefined;

    http.get('/api/exams').subscribe({ error: e => (captured = e) });

    httpMock.expectOne('/api/exams')
      .flush({}, { status: 500, statusText: 'Server Error' });

    expect(authMock.refreshToken).not.toHaveBeenCalled();
    expect(captured?.status).toBe(500);
  });
});
