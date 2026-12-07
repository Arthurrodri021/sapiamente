import { Component, ViewChild, inject, signal } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { GoogleAuthService } from '../../../core/services/google-auth.service';
import { NotificationService } from '../../../core/services/notification.service';
import { TurnstileComponent } from '../../../shared/components/turnstile/turnstile.component';
import { environment } from '../../../../environments/environment';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, TurnstileComponent],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss',
})
export class LoginComponent {
  private notify = inject(NotificationService);

  form: FormGroup;
  loading = signal(false);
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
    private router: Router,
    private route: ActivatedRoute
  ) {
    this.form = this.fb.group({
      email:    ['', [Validators.required, Validators.email]],
      password: ['', [Validators.required, Validators.minLength(8)]],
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

    this.auth.login(this.form.value, this.turnstileToken()).subscribe({
      next: () => this.router.navigateByUrl(this.safeReturnUrl()),
      error: (err) => {
        const msg = err.status === 403
          ? (err.error?.message ?? 'Confirme seu e-mail antes de fazer login.')
          : 'E-mail ou senha incorretos.';
        this.notify.error(msg);
        this.turnstileToken.set('');
        this.turnstileCmp?.reset();
        this.loading.set(false);
      },
    });
  }

  loginWithGoogle(): void {
    this.googleAuth.redirectToGoogle();
  }

  /** Só aceita um returnUrl interno (começa com "/", não "//") — evita open redirect. */
  private safeReturnUrl(): string {
    const raw = this.route.snapshot.queryParamMap.get('returnUrl');
    if (raw && raw.startsWith('/') && !raw.startsWith('//')) {
      return raw;
    }
    return '/dashboard';
  }
}
