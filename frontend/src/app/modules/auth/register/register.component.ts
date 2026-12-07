import { Component, ViewChild, inject, signal } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { GoogleAuthService } from '../../../core/services/google-auth.service';
import { NotificationService } from '../../../core/services/notification.service';
import { TurnstileComponent } from '../../../shared/components/turnstile/turnstile.component';
import { environment } from '../../../../environments/environment';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, TurnstileComponent],
  templateUrl: './register.component.html',
  styleUrl: './register.component.scss',
})
export class RegisterComponent {
  private notify = inject(NotificationService);

  form: FormGroup;
  loading = signal(false);
  emailSent = signal(false);
  registeredEmail = signal('');
  turnstileToken = signal('');
  turnstileRequired = !!environment.turnstileSiteKey;
  @ViewChild(TurnstileComponent) private turnstileCmp?: TurnstileComponent;

  onTurnstile(token: string): void {
    this.turnstileToken.set(token);
  }

  constructor(
    private fb: FormBuilder,
    private auth: AuthService,
    private googleAuth: GoogleAuthService,
    private router: Router
  ) {
    this.form = this.fb.group({
      name:          ['', [Validators.required, Validators.minLength(2)]],
      email:         ['', [Validators.required, Validators.email]],
      password:      ['', [Validators.required, Validators.minLength(8)]],
      birthDate:     [null],
      acceptedTerms: [false, [Validators.requiredTrue]],
    });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.turnstileRequired && !this.turnstileToken()) {
      this.notify.error('Complete a verificação de segurança.');
      return;
    }
    this.loading.set(true);

    const email = this.form.value.email as string;

    this.auth.register(this.form.value, this.turnstileToken()).subscribe({
      next: () => {
        this.loading.set(false);
        this.registeredEmail.set(email);
        this.emailSent.set(true);
      },
      error: () => {
        this.notify.error('Erro ao criar conta. Tente novamente.');
        this.turnstileToken.set('');
        this.turnstileCmp?.reset();
        this.loading.set(false);
      },
    });
  }

  backToForm(): void {
    this.emailSent.set(false);
  }

  loginWithGoogle(): void {
    this.googleAuth.redirectToGoogle();
  }
}
