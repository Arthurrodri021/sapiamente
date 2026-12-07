import { Component, inject, signal } from '@angular/core';
import { CommonModule, Location } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

/**
 * Termos de Uso — página pública (a Política de Privacidade vive em /privacidade e é linkada daqui). Acessível deslogado (rodapé/landing/auth)
 * e logado (Perfil, rodapé do app, modal de aceite). Mostra "Voltar" mantendo a sessão quando logado.
 */
@Component({
  selector: 'app-terms',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './terms.component.html',
  styleUrl: './terms.component.scss',
})
export class TermsComponent {
  private auth = inject(AuthService);
  private location = inject(Location);
  private router = inject(Router);

  protected readonly loggedIn = signal(this.auth.isAuthenticated());
  /**
   * Versão vigente exibida no topo do documento. Mantenha igual a {@code TermsPolicy.CURRENT_VERSION}
   * no backend — subir lá força todos os usuários a aceitar de novo.
   */
  protected readonly version = '1.0';
  protected readonly updatedAt = '02/11/2026';

  /**
   * Sumário: rola até a seção sem mexer na URL. Um href="#id" resolveria contra o base href ("/")
   * e navegaria para a landing.
   */
  protected scrollTo(id: string): void {
    document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  protected goBack(): void {
    if (window.history.length > 1) {
      this.location.back();
    } else {
      this.router.navigate([this.loggedIn() ? '/dashboard' : '/']);
    }
  }
}
