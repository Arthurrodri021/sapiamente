import { HttpInterceptorFn, HttpErrorResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { SessionService } from '../services/session.service';

export const jwtInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const session = inject(SessionService);

  const isAuthRoute = req.url.includes('/auth/');
  const token = !isAuthRoute ? auth.getAccessToken() : null;
  const authReq = token
    ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : req;

  return next(authReq).pipe(
    catchError((error: HttpErrorResponse) => {
      // Login tardio: só tenta renovar/deslogar se HAVIA token (usuário logado). Visitante anônimo
      // que esbarra num endpoint protegido recebe o 401 cru — sem logout/redirect — e o componente
      // trata o modo anônimo sozinho.
      if (error.status === 401 && token && !req.url.includes('/auth/')) {
        // refreshToken() é single-flight: 401 concorrentes compartilham UMA renovação.
        return auth.refreshToken().pipe(
          switchMap(res => {
            const retryReq = req.clone({
              setHeaders: { Authorization: `Bearer ${res.accessToken}` },
            });
            return next(retryReq);
          }),
          catchError(refreshError => {
            // Durante o simulado NÃO desloga: o aluno só perde a sessão em Finalizar/Pausar.
            if (!session.isExamMode()) auth.logout();
            return throwError(() => refreshError);
          })
        );
      }
      return throwError(() => error);
    })
  );
};
