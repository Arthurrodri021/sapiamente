import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot } from '@angular/router';
import { authGuard } from './auth.guard';
import { AuthService } from '../services/auth.service';

describe('authGuard', () => {
  let authMock: { isAuthenticated: ReturnType<typeof vi.fn> };
  let routerMock: { navigate: ReturnType<typeof vi.fn> };

  function runGuard(url = '/dashboard'): boolean {
    return TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot)
    ) as boolean;
  }

  beforeEach(() => {
    authMock = { isAuthenticated: vi.fn() };
    routerMock = { navigate: vi.fn() };
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: authMock },
        { provide: Router, useValue: routerMock },
      ],
    });
  });

  it('permite acesso quando o usuário está autenticado', () => {
    authMock.isAuthenticated.mockReturnValue(true);

    expect(runGuard()).toBe(true);
    expect(routerMock.navigate).not.toHaveBeenCalled();
  });

  it('bloqueia e redireciona para /auth/login guardando o returnUrl quando não autenticado', () => {
    authMock.isAuthenticated.mockReturnValue(false);

    expect(runGuard('/perfil')).toBe(false);
    expect(routerMock.navigate).toHaveBeenCalledWith(
      ['/auth/login'], { queryParams: { returnUrl: '/perfil' } }
    );
  });
});
