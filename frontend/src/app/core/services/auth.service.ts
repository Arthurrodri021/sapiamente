import { Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, finalize, shareReplay, tap } from 'rxjs';
import { AuthResponse, LoginRequest, RegisterRequest, UserSummary } from '../models/auth.model';
import { environment } from '../../../environments/environment';
import { SignupOriginService } from './signup-origin.service';

@Injectable({ providedIn: 'root' })
export class AuthService {

  private readonly ACCESS_TOKEN_KEY = 'access_token';
  private readonly REFRESH_TOKEN_KEY = 'refresh_token';

  currentUser = signal<UserSummary | null>(null);

  constructor(private http: HttpClient, private router: Router, private signupOrigin: SignupOriginService) {
    const token = this.getAccessToken();
    if (token) {
      this.currentUser.set(this.parseUserFromToken(token));
    }
  }

  login(payload: LoginRequest, turnstileToken?: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${environment.apiUrl}/auth/login`, payload, this.turnstileOpts(turnstileToken)).pipe(
      tap(res => this.storeTokens(res))
    );
  }

  register(payload: RegisterRequest, turnstileToken?: string): Observable<{ userId: string; name: string; email: string }> {
    return this.http.post<{ userId: string; name: string; email: string }>(
      `${environment.apiUrl}/auth/register`, { ...payload, origin: this.signupOrigin.get() }, this.turnstileOpts(turnstileToken)
    ).pipe(tap(() => this.signupOrigin.clear()));
  }

  /** Refresh em andamento compartilhado (single-flight). */
  private refresh$?: Observable<AuthResponse>;

  /**
   * Renova os tokens. É *single-flight*: chamadas concorrentes (ex.: vários 401 ao mesmo
   * tempo durante o simulado, ou o refresh proativo da sessão) compartilham UMA única
   * requisição. Isso evita a corrida com a detecção de reuso de refresh token no backend,
   * que antes derrubava usuários ativos (logout espúrio).
   */
  refreshToken(): Observable<AuthResponse> {
    if (this.refresh$) return this.refresh$;
    const token = this.getRefreshToken();
    this.refresh$ = this.http.post<AuthResponse>(`${environment.apiUrl}/auth/refresh`, { refreshToken: token }).pipe(
      tap(res => this.storeTokens(res)),
      shareReplay({ bufferSize: 1, refCount: false }),
      finalize(() => { this.refresh$ = undefined; }),
    );
    return this.refresh$;
  }

  forgotPassword(email: string, turnstileToken?: string): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${environment.apiUrl}/auth/forgot-password`, { email }, this.turnstileOpts(turnstileToken));
  }

  resetPassword(token: string, newPassword: string, turnstileToken?: string): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${environment.apiUrl}/auth/reset-password`, { token, newPassword }, this.turnstileOpts(turnstileToken));
  }

  /** Opções HTTP com o header do Turnstile, só quando há token (senão o backend faz no-op). */
  private turnstileOpts(token?: string): { headers?: Record<string, string> } {
    return token ? { headers: { 'cf-turnstile-response': token } } : {};
  }

  confirmEmail(token: string): Observable<AuthResponse> {
    return this.http.get<AuthResponse>(`${environment.apiUrl}/auth/confirm-email`, { params: { token } }).pipe(
      tap(res => this.storeTokens(res))
    );
  }

  storeSession(auth: AuthResponse): void {
    this.storeTokens(auth);
  }

  loginWithGoogle(idToken: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${environment.apiUrl}/auth/google`, { idToken, origin: this.signupOrigin.get() }).pipe(
      tap(res => this.storeTokens(res))
    );
  }

  resendConfirmation(email: string): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${environment.apiUrl}/auth/resend-confirmation`, { email });
  }

  logout(): void {
    // Revoga o refresh no servidor (best-effort). Antes o "Sair" só limpava o navegador e o
    // refresh token continuava válido por até 24 h para quem o tivesse copiado.
    const refreshToken = this.getRefreshToken();
    if (refreshToken) {
      this.http.post(`${environment.apiUrl}/auth/logout`, { refreshToken }).subscribe({ error: () => {} });
    }
    localStorage.removeItem(this.ACCESS_TOKEN_KEY);
    localStorage.removeItem(this.REFRESH_TOKEN_KEY);
    this.currentUser.set(null);
    this.router.navigate(['/auth/login']);
  }

  isAuthenticated(): boolean {
    const token = this.getAccessToken();
    if (!token) return false;
    return !this.isTokenExpired(token);
  }

  /**
   * Login tardio: garante que há sessão para uma ação que exige conta. Se já estiver logado,
   * retorna true (a ação segue). Senão redireciona ao login guardando `returnUrl` (para voltar
   * à página após autenticar) e retorna false — o chamador deve abortar a ação.
   */
  requireLogin(returnUrl: string): boolean {
    if (this.isAuthenticated()) return true;
    this.router.navigate(['/auth/login'], { queryParams: { returnUrl } });
    return false;
  }

  getAccessToken(): string | null {
    return localStorage.getItem(this.ACCESS_TOKEN_KEY);
  }

  /** Momento de expiração do access token em ms (epoch), ou null se ausente/ilegível. */
  getAccessTokenExpMs(): number | null {
    const token = this.getAccessToken();
    if (!token) return null;
    try {
      const payload = JSON.parse(atob(token.split('.')[1]));
      return typeof payload.exp === 'number' ? payload.exp * 1000 : null;
    } catch {
      return null;
    }
  }

  private getRefreshToken(): string | null {
    return localStorage.getItem(this.REFRESH_TOKEN_KEY);
  }

  /**
   * Troca o par de tokens sem mexer no usuário atual — usado após a troca de senha, que revoga
   * todas as sessões no servidor e devolve um par novo só para esta.
   */
  replaceTokens(accessToken: string, refreshToken: string): void {
    localStorage.setItem(this.ACCESS_TOKEN_KEY, accessToken);
    localStorage.setItem(this.REFRESH_TOKEN_KEY, refreshToken);
  }

  private storeTokens(auth: AuthResponse): void {
    localStorage.setItem(this.ACCESS_TOKEN_KEY, auth.accessToken);
    localStorage.setItem(this.REFRESH_TOKEN_KEY, auth.refreshToken);
    this.currentUser.set(auth.user);
  }

  private isTokenExpired(token: string): boolean {
    try {
      const payload = JSON.parse(atob(token.split('.')[1]));
      return payload.exp * 1000 < Date.now();
    } catch {
      return true;
    }
  }

  private parseUserFromToken(token: string): UserSummary | null {
    try {
      const payload = JSON.parse(atob(token.split('.')[1]));
      // O subject (sub) do JWT é o e-mail do usuário (UserDetails.username no backend).
      // O token não carrega nome real nem UUID, então após um refresh usamos o e-mail
      // como identificação até o perfil completo ser recarregado da API.
      const email: string | undefined = payload.sub;
      if (!email) return null;
      // As roles vêm na claim `roles` do token (ex.: ['ADMIN','STUDENT']); STUDENT como
      // fallback para tokens antigos emitidos antes dessa claim existir.
      const roles: string[] = Array.isArray(payload.roles) && payload.roles.length
        ? payload.roles
        : ['STUDENT'];
      return {
        id: email,
        name: email,
        email,
        roles,
        plan: 'FREE',
      };
    } catch {
      return null;
    }
  }
}
