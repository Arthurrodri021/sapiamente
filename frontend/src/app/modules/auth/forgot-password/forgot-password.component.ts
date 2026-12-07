import { Component, ViewChild, inject, signal } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { NotificationService } from '../../../core/services/notification.service';
import { TurnstileComponent } from '../../../shared/components/turnstile/turnstile.component';
import { environment } from '../../../../environments/environment';

@Component({
  selector: 'app-forgot-password',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, TurnstileComponent],
  templateUrl: './forgot-password.component.html',
  styleUrl: './forgot-password.component.scss',
})
export class ForgotPasswordComponent {
  private notify = inject(NotificationService);

  form: FormGroup;
  loading = signal(false);
  sent = false;
  turnstileToken = signal('');
  turnstileRequired = !!environment.turnstileSiteKey;
  @ViewChild(TurnstileComponent) private turnstileCmp?: TurnstileComponent;

  constructor(private fb: FormBuilder, private auth: AuthService) {
    this.form = this.fb.group({
      email: ['', [Validators.required, Validators.email]],
    });
  }

  onTurnstile(token: string): void {
    this.turnstileToken.set(token);
  }

  submit(): void {
    if (this.form.invalid) return;
    if (this.turnstileRequired && !this.turnstileToken()) {
      this.notify.error('Complete a verificação de segurança.');
      return;
    }
    this.loading.set(true);

    this.auth.forgotPassword(this.form.value.email, this.turnstileToken()).subscribe({
      next: () => {
        this.sent = true;
        this.loading.set(false);
      },
      error: () => {
        this.notify.error('Ocorreu um erro. Tente novamente.');
        this.turnstileToken.set('');
        this.turnstileCmp?.reset();
        this.loading.set(false);
      },
    });
  }
}
