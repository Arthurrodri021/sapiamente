import { Component, OnInit, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { NotificationService } from '../../../core/services/notification.service';

@Component({
  selector: 'app-google-callback',
  standalone: true,
  template: `
    <div style="min-height:100vh;display:flex;align-items:center;justify-content:center;
                font-family:'Roboto',sans-serif;color:#006D73;font-size:16px;">
      Autenticando com Google...
    </div>
  `,
})
export class GoogleCallbackComponent implements OnInit {
  private auth = inject(AuthService);
  private router = inject(Router);
  private notify = inject(NotificationService);

  ngOnInit(): void {
    const fragment = window.location.hash.slice(1);
    const params = new URLSearchParams(fragment);
    const idToken = params.get('id_token');

    if (!idToken) {
      this.notify.error('Erro ao autenticar com Google.');
      this.router.navigate(['/auth/login']);
      return;
    }

    // Defesa contra CSRF/replay: o nonce do id_token deve casar com o gerado no início do fluxo.
    const expectedNonce = sessionStorage.getItem('google_nonce');
    sessionStorage.removeItem('google_nonce');
    if (!expectedNonce || !this.nonceMatches(idToken, expectedNonce)) {
      this.notify.error('Falha na validação de segurança do login Google. Tente novamente.');
      this.router.navigate(['/auth/login']);
      return;
    }

    this.auth.loginWithGoogle(idToken).subscribe({
      next: () => this.router.navigate(['/dashboard']),
      error: () => {
        this.notify.error('Erro ao entrar com Google. Tente novamente.');
        this.router.navigate(['/auth/login']);
      },
    });
  }

  /** Decodifica o payload do id_token (sem verificar assinatura — isso é feito no backend)
   *  apenas para comparar o nonce. */
  private nonceMatches(idToken: string, expected: string): boolean {
    try {
      const payload = idToken.split('.')[1];
      const json = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/')));
      return json.nonce === expected;
    } catch {
      return false;
    }
  }
}
