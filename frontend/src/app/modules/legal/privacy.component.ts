import { Component, inject, signal } from '@angular/core';
import { CommonModule, Location } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

/**
 * Política de Privacidade — página pública (URL exigida pela Google Play e pela LGPD).
 * Acessível sem login (a Play/AdSense e o revisor precisam abrir sem instalar/logar).
 * O conteúdo espelha exatamente o formulário de Segurança de Dados declarado na Play.
 */
@Component({
  selector: 'app-privacy',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './privacy.component.html',
  styleUrl: './legal-page.scss',
})
export class PrivacyComponent {
  private auth = inject(AuthService);
  private location = inject(Location);
  private router = inject(Router);

  protected readonly loggedIn = signal(this.auth.isAuthenticated());
  protected readonly version = '1.3';
  protected readonly updatedAt = '03/11/2026';

  protected goBack(): void {
    if (window.history.length > 1) {
      this.location.back();
    } else {
      this.router.navigate([this.loggedIn() ? '/dashboard' : '/']);
    }
  }
}
