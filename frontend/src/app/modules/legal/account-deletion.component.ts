import { Component, inject, signal } from '@angular/core';
import { CommonModule, Location } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

/**
 * Exclusão de Conta — página pública exigida pela Google Play para apps com cadastro.
 * Precisa ser acessível SEM instalar o app e SEM login: explica como pedir a exclusão,
 * o que é apagado, o que é retido e em quanto tempo.
 */
@Component({
  selector: 'app-account-deletion',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './account-deletion.component.html',
  styleUrl: './legal-page.scss',
})
export class AccountDeletionComponent {
  private auth = inject(AuthService);
  private location = inject(Location);
  private router = inject(Router);

  protected readonly loggedIn = signal(this.auth.isAuthenticated());
  protected readonly updatedAt = '03/09/2026';

  protected goBack(): void {
    if (window.history.length > 1) {
      this.location.back();
    } else {
      this.router.navigate([this.loggedIn() ? '/dashboard' : '/']);
    }
  }
}
