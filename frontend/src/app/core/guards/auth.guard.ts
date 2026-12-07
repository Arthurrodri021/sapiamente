import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, CanActivateFn, Router, RouterStateSnapshot } from '@angular/router';
import { AuthService } from '../services/auth.service';

export const authGuard: CanActivateFn = (_route: ActivatedRouteSnapshot, state: RouterStateSnapshot) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (auth.isAuthenticated()) {
    return true;
  }

  // Login tardio: ao tentar entrar numa página que exige conta (dashboard, perfil, etc.),
  // guarda o destino em returnUrl para voltar após o login.
  router.navigate(['/auth/login'], { queryParams: { returnUrl: state.url } });
  return false;
};
