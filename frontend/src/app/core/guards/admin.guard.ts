import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

/**
 * Guard da Área do Administrador (/admin).
 *
 * Exige autenticação E a role ADMIN. As roles vêm na claim `roles` do JWT
 * (lidas por AuthService.parseUserFromToken), então a checagem sobrevive a um
 * refresh da página. A autorização definitiva é do backend; este guard é a
 * primeira barreira de UX.
 *
 * - Não autenticado  -> /auth/login
 * - Autenticado sem ADMIN -> /dashboard
 */
export const adminGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (!auth.isAuthenticated()) {
    router.navigate(['/auth/login']);
    return false;
  }

  if (auth.currentUser()?.roles.includes('ADMIN')) {
    return true;
  }

  router.navigate(['/dashboard']);
  return false;
};
