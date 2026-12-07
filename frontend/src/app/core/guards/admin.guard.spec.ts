import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot } from '@angular/router';
import { signal } from '@angular/core';
import { adminGuard } from './admin.guard';
import { AuthService } from '../services/auth.service';
import { UserSummary } from '../models/auth.model';

function makeUser(roles: string[]): UserSummary {
  return { id: 'u1', name: 'Admin', email: 'a@b.com', roles, plan: 'FREE' };
}

describe('adminGuard', () => {
  let authMock: { isAuthenticated: ReturnType<typeof vi.fn>; currentUser: ReturnType<typeof signal<UserSummary | null>> };
  let routerMock: { navigate: ReturnType<typeof vi.fn> };

  function runGuard(): boolean {
    return TestBed.runInInjectionContext(() =>
      adminGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)
    ) as boolean;
  }

  beforeEach(() => {
    authMock = { isAuthenticated: vi.fn(), currentUser: signal<UserSummary | null>(null) };
    routerMock = { navigate: vi.fn() };
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: authMock },
        { provide: Router, useValue: routerMock },
      ],
    });
  });

  it('permite acesso quando autenticado e com role ADMIN', () => {
    authMock.isAuthenticated.mockReturnValue(true);
    authMock.currentUser.set(makeUser(['ADMIN', 'STUDENT']));

    expect(runGuard()).toBe(true);
    expect(routerMock.navigate).not.toHaveBeenCalled();
  });

  it('redireciona para /auth/login quando não autenticado', () => {
    authMock.isAuthenticated.mockReturnValue(false);

    expect(runGuard()).toBe(false);
    expect(routerMock.navigate).toHaveBeenCalledWith(['/auth/login']);
  });

  it('redireciona para /dashboard quando autenticado sem role ADMIN', () => {
    authMock.isAuthenticated.mockReturnValue(true);
    authMock.currentUser.set(makeUser(['STUDENT']));

    expect(runGuard()).toBe(false);
    expect(routerMock.navigate).toHaveBeenCalledWith(['/dashboard']);
  });

  it('redireciona para /dashboard quando currentUser é nulo', () => {
    authMock.isAuthenticated.mockReturnValue(true);
    authMock.currentUser.set(null);

    expect(runGuard()).toBe(false);
    expect(routerMock.navigate).toHaveBeenCalledWith(['/dashboard']);
  });
});
