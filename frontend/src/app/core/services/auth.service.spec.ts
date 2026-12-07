import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router } from '@angular/router';
import { AuthService } from './auth.service';
import { AuthResponse, UserSummary } from '../models/auth.model';
import { environment } from '../../../environments/environment';

const API = environment.apiUrl;

function makeJwt(payload: Record<string, unknown>): string {
  return `header.${btoa(JSON.stringify(payload))}.signature`;
}

function makeAuthResponse(overrides: Partial<AuthResponse> = {}): AuthResponse {
  const user: UserSummary = {
    id: 'u1',
    name: 'Ana Silva',
    email: 'ana@example.com',
    roles: ['STUDENT'],
    plan: 'FREE',
  };
  return {
    accessToken: 'access-123',
    refreshToken: 'refresh-456',
    tokenType: 'Bearer',
    expiresIn: 3600,
    user,
    ...overrides,
  };
}

describe('AuthService', () => {
  let service: AuthService;
  let httpMock: HttpTestingController;
  let routerMock: { navigate: ReturnType<typeof vi.fn> };

  /** Monta o TestBed — chamar DEPOIS de preparar o localStorage (o construtor lê o token). */
  function setup(): void {
    routerMock = { navigate: vi.fn() };
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Router, useValue: routerMock },
      ],
    });
    service = TestBed.inject(AuthService);
    httpMock = TestBed.inject(HttpTestingController);
  }

  beforeEach(() => localStorage.clear());

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  describe('login', () => {
    it('faz POST /auth/login com as credenciais e armazena os tokens', () => {
      setup();
      const auth = makeAuthResponse();
      let result: AuthResponse | undefined;

      service.login({ email: 'ana@example.com', password: 'senha-segura' }).subscribe(r => (result = r));

      const req = httpMock.expectOne(`${API}/auth/login`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ email: 'ana@example.com', password: 'senha-segura' });
      req.flush(auth);

      expect(result).toEqual(auth);
      expect(localStorage.getItem('access_token')).toBe('access-123');
      expect(localStorage.getItem('refresh_token')).toBe('refresh-456');
      expect(service.currentUser()).toEqual(auth.user);
    });
  });

  describe('register', () => {
    it('faz POST /auth/register sem armazenar tokens', () => {
      setup();
      let result: { userId: string; name: string; email: string } | undefined;

      service.register({ name: 'Ana', email: 'ana@example.com', password: '123456', acceptedTerms: true }).subscribe(r => (result = r));

      const req = httpMock.expectOne(`${API}/auth/register`);
      expect(req.request.method).toBe('POST');
      req.flush({ userId: 'u1', name: 'Ana', email: 'ana@example.com' });

      expect(result?.userId).toBe('u1');
      expect(localStorage.getItem('access_token')).toBeNull();
      expect(localStorage.getItem('refresh_token')).toBeNull();
    });

    it('envia a origem do cadastro (utm) e a limpa após o sucesso', () => {
      setup();
      localStorage.setItem('signup_origin', JSON.stringify({ source: 'tiktok', medium: 'social', campaign: null, referrer: null, at: Date.now() }));

      service.register({ name: 'Ana', email: 'ana@example.com', password: '123456', acceptedTerms: true }).subscribe();

      const req = httpMock.expectOne(`${API}/auth/register`);
      expect(req.request.body.origin).toEqual({ source: 'tiktok', medium: 'social', campaign: null, referrer: null });
      req.flush({ userId: 'u1', name: 'Ana', email: 'ana@example.com' });
      expect(localStorage.getItem('signup_origin')).toBeNull();
    });
  });

  describe('refreshToken', () => {
    it('envia o refresh token armazenado e atualiza os tokens', () => {
      localStorage.setItem('refresh_token', 'old-refresh');
      setup();
      const auth = makeAuthResponse({ accessToken: 'new-access', refreshToken: 'new-refresh' });

      service.refreshToken().subscribe();

      const req = httpMock.expectOne(`${API}/auth/refresh`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ refreshToken: 'old-refresh' });
      req.flush(auth);

      expect(localStorage.getItem('access_token')).toBe('new-access');
      expect(localStorage.getItem('refresh_token')).toBe('new-refresh');
    });

    it('é single-flight: chamadas concorrentes compartilham UMA requisição', () => {
      localStorage.setItem('refresh_token', 'old-refresh');
      setup();
      const auth = makeAuthResponse({ accessToken: 'shared-access' });
      let a: AuthResponse | undefined;
      let b: AuthResponse | undefined;

      // Duas assinaturas concorrentes antes de a resposta chegar.
      service.refreshToken().subscribe(r => (a = r));
      service.refreshToken().subscribe(r => (b = r));

      // Uma única requisição HTTP deve ter sido feita (expectOne falha se houver 2+).
      const req = httpMock.expectOne(`${API}/auth/refresh`);
      req.flush(auth);

      expect(a).toEqual(auth);
      expect(b).toEqual(auth);
    });

    it('faz nova requisição depois que a anterior termina', () => {
      localStorage.setItem('refresh_token', 'r1');
      setup();

      service.refreshToken().subscribe();
      httpMock.expectOne(`${API}/auth/refresh`).flush(makeAuthResponse({ refreshToken: 'r2' }));

      // Nova chamada após a conclusão → nova requisição HTTP (single-flight foi resetado).
      service.refreshToken().subscribe();
      const req2 = httpMock.expectOne(`${API}/auth/refresh`);
      expect(req2.request.body).toEqual({ refreshToken: 'r2' });
      req2.flush(makeAuthResponse());
    });
  });

  describe('getAccessTokenExpMs', () => {
    it('retorna a expiração do token em ms', () => {
      const expSec = Math.floor(Date.now() / 1000) + 3600;
      localStorage.setItem('access_token', makeJwt({ sub: 'ana', exp: expSec }));
      setup();
      expect(service.getAccessTokenExpMs()).toBe(expSec * 1000);
    });

    it('retorna null sem token ou com token inválido', () => {
      setup();
      expect(service.getAccessTokenExpMs()).toBeNull();
      localStorage.setItem('access_token', 'nao-e-jwt');
      expect(service.getAccessTokenExpMs()).toBeNull();
    });
  });

  describe('logout', () => {
    it('limpa tokens, zera currentUser e redireciona para /auth/login', () => {
      localStorage.setItem('access_token', makeJwt({ sub: 'ana@example.com', exp: Date.now() / 1000 + 3600 }));
      localStorage.setItem('refresh_token', 'refresh');
      setup();
      expect(service.currentUser()).not.toBeNull();

      service.logout();

      // Revoga o refresh no servidor antes de limpar o navegador.
      const req = httpMock.expectOne(`${API}/auth/logout`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ refreshToken: 'refresh' });
      req.flush(null, { status: 204, statusText: 'No Content' });

      expect(localStorage.getItem('access_token')).toBeNull();
      expect(localStorage.getItem('refresh_token')).toBeNull();
      expect(service.currentUser()).toBeNull();
      expect(routerMock.navigate).toHaveBeenCalledWith(['/auth/login']);
    });
  });

  describe('logout sem refresh token', () => {
    it('não chama o servidor e ainda assim limpa a sessão', () => {
      setup();
      service.logout();
      httpMock.expectNone(`${API}/auth/logout`);
      expect(routerMock.navigate).toHaveBeenCalledWith(['/auth/login']);
    });
  });

  describe('replaceTokens', () => {
    it('troca o par de tokens sem alterar o usuário atual', () => {
      localStorage.setItem('access_token', makeJwt({ sub: 'ana@example.com', exp: Date.now() / 1000 + 3600 }));
      setup();
      const before = service.currentUser();

      service.replaceTokens('novo-access', 'novo-refresh');

      expect(localStorage.getItem('access_token')).toBe('novo-access');
      expect(localStorage.getItem('refresh_token')).toBe('novo-refresh');
      expect(service.currentUser()).toEqual(before);
    });
  });

  describe('isAuthenticated', () => {
    it('retorna false sem token', () => {
      setup();
      expect(service.isAuthenticated()).toBe(false);
    });

    it('retorna true com token válido (não expirado)', () => {
      setup();
      localStorage.setItem('access_token', makeJwt({ sub: 'ana', exp: Math.floor(Date.now() / 1000) + 3600 }));
      expect(service.isAuthenticated()).toBe(true);
    });

    it('retorna false com token expirado', () => {
      setup();
      localStorage.setItem('access_token', makeJwt({ sub: 'ana', exp: Math.floor(Date.now() / 1000) - 60 }));
      expect(service.isAuthenticated()).toBe(false);
    });

    it('retorna false com token malformado', () => {
      setup();
      localStorage.setItem('access_token', 'nao-e-um-jwt');
      expect(service.isAuthenticated()).toBe(false);
    });
  });

  describe('requireLogin', () => {
    it('retorna true e não navega quando já autenticado', () => {
      localStorage.setItem('access_token', makeJwt({ sub: 'ana', exp: Math.floor(Date.now() / 1000) + 3600 }));
      setup();
      expect(service.requireLogin('/simulados')).toBe(true);
      expect(routerMock.navigate).not.toHaveBeenCalled();
    });

    it('retorna false e redireciona ao login guardando o returnUrl quando não autenticado', () => {
      setup();
      expect(service.requireLogin('/trilha')).toBe(false);
      expect(routerMock.navigate).toHaveBeenCalledWith(
        ['/auth/login'], { queryParams: { returnUrl: '/trilha' } }
      );
    });
  });

  describe('construtor', () => {
    it('restaura o usuário a partir do token armazenado', () => {
      localStorage.setItem('access_token', makeJwt({ sub: 'ana@example.com', exp: Date.now() / 1000 + 3600 }));
      setup();
      const user = service.currentUser();
      expect(user).not.toBeNull();
      expect(user?.id).toBe('ana@example.com');
      expect(user?.roles).toEqual(['STUDENT']);
    });

    it('lê as roles da claim roles do token', () => {
      localStorage.setItem('access_token', makeJwt({
        sub: 'admin@example.com', roles: ['ADMIN', 'STUDENT'], exp: Date.now() / 1000 + 3600,
      }));
      setup();
      expect(service.currentUser()?.roles).toEqual(['ADMIN', 'STUDENT']);
    });

    it('mantém currentUser nulo com token inválido', () => {
      localStorage.setItem('access_token', 'lixo');
      setup();
      expect(service.currentUser()).toBeNull();
    });
  });

  describe('fluxos de e-mail e senha', () => {
    it('forgotPassword envia o e-mail por POST', () => {
      setup();
      service.forgotPassword('ana@example.com').subscribe();
      const req = httpMock.expectOne(`${API}/auth/forgot-password`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ email: 'ana@example.com' });
      req.flush({ message: 'ok' });
    });

    it('resetPassword envia token e nova senha', () => {
      setup();
      service.resetPassword('tok-1', 'nova-senha').subscribe();
      const req = httpMock.expectOne(`${API}/auth/reset-password`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ token: 'tok-1', newPassword: 'nova-senha' });
      req.flush({ message: 'ok' });
    });

    it('confirmEmail faz GET com o token como query param e armazena a sessão', () => {
      setup();
      service.confirmEmail('tok-2').subscribe();
      const req = httpMock.expectOne(r => r.url === `${API}/auth/confirm-email`);
      expect(req.request.method).toBe('GET');
      expect(req.request.params.get('token')).toBe('tok-2');
      req.flush(makeAuthResponse());
      expect(localStorage.getItem('access_token')).toBe('access-123');
    });

    it('resendConfirmation envia o e-mail por POST', () => {
      setup();
      service.resendConfirmation('ana@example.com').subscribe();
      const req = httpMock.expectOne(`${API}/auth/resend-confirmation`);
      expect(req.request.body).toEqual({ email: 'ana@example.com' });
      req.flush({ message: 'ok' });
    });
  });

  describe('Google e sessão direta', () => {
    it('loginWithGoogle envia o idToken e armazena os tokens', () => {
      setup();
      service.loginWithGoogle('google-id-token').subscribe();
      const req = httpMock.expectOne(`${API}/auth/google`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ idToken: 'google-id-token' });
      req.flush(makeAuthResponse());
      expect(localStorage.getItem('access_token')).toBe('access-123');
      expect(service.currentUser()?.email).toBe('ana@example.com');
    });

    it('storeSession armazena tokens e usuário sem chamada HTTP', () => {
      setup();
      service.storeSession(makeAuthResponse());
      expect(localStorage.getItem('access_token')).toBe('access-123');
      expect(localStorage.getItem('refresh_token')).toBe('refresh-456');
      expect(service.currentUser()?.name).toBe('Ana Silva');
    });
  });
});
