import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { UserService } from '../../core/services/user.service';
import { AuthService } from '../../core/services/auth.service';
import { NotificationService } from '../../core/services/notification.service';

/**
 * Modal bloqueante de aceite dos Termos de Uso. Aparece no app logado quando o perfil indica que o
 * usuário ainda não aceitou a versão vigente (usuários antigos e login Google). Não pode ser fechado
 * por fora: "Eu aceito" grava o aceite; "Não aceito" desloga.
 */
@Component({
  selector: 'app-terms-consent',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './terms-consent.component.html',
  styleUrl: './terms-consent.component.scss',
})
export class TermsConsentComponent {
  private userService = inject(UserService);
  private auth = inject(AuthService);
  private notify = inject(NotificationService);

  protected readonly saving = signal(false);

  /** Só exibe quando há perfil carregado E o aceite está explicitamente ausente. */
  protected readonly show = computed(() => {
    const p = this.userService.currentProfile();
    return !!p && p.termsAccepted === false;
  });

  protected accept(): void {
    if (this.saving()) return;
    this.saving.set(true);
    this.userService.acceptTerms().subscribe({
      next: () => this.saving.set(false),
      error: () => {
        this.saving.set(false);
        this.notify.error('Não foi possível registrar o aceite. Tente novamente.');
      },
    });
  }

  protected decline(): void {
    this.auth.logout();
  }
}
