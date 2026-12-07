import { Component, OnInit, ViewChild, inject, signal } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { NotificationService } from '../../../core/services/notification.service';
import { TurnstileComponent } from '../../../shared/components/turnstile/turnstile.component';
import { environment } from '../../../../environments/environment';

@Component({
  selector: 'app-reset-password',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, TurnstileComponent],
  templateUrl: './reset-password.component.html',
  styleUrl: './reset-password.component.scss',
})
export class ResetPasswordComponent implements OnInit {
  private notify = inject(NotificationService);

  form: FormGroup;
  loading = signal(false);
  success = false;
  invalidLink = false;
  private token = '';
  turnstileToken = signal('');
  turnstileRequired = !!environment.turnstileSiteKey;
  @ViewChild(TurnstileComponent) private turnstileCmp?: TurnstileComponent;

  constructor(
    private fb: FormBuilder,
    private auth: AuthService,
    private route: ActivatedRoute,
    private router: Router,
  ) {
    this.form = this.fb.group({
      newPassword: ['', [Validators.required, Validators.minLength(8)]],
      confirmPassword: ['', Validators.required],
    }, { validators: this.passwordMatchValidator });
  }

  ngOnInit(): void {
    this.token = this.route.snapshot.queryParamMap.get('token') ?? '';
    if (!this.token) {
      this.invalidLink = true;
    }
  }

  onTurnstile(token: string): void {
    this.turnstileToken.set(token);
  }

  submit(): void {
    if (this.form.invalid || !this.token) return;
    if (this.turnstileRequired && !this.turnstileToken()) {
      this.notify.error('Complete a verificação de segurança.');
      return;
    }
    this.loading.set(true);

    this.auth.resetPassword(this.token, this.form.value.newPassword, this.turnstileToken()).subscribe({
      next: () => {
        this.success = true;
        this.loading.set(false);
        this.notify.success('Senha redefinida com sucesso! Redirecionando...');
        setTimeout(() => this.router.navigate(['/auth/login']), 3000);
      },
      error: (err) => {
        if (err.status === 400) {
          this.invalidLink = true;
          this.notify.error('Link expirado ou inválido. Solicite uma nova recuperação de senha.');
        } else {
          this.notify.error('Ocorreu um erro. Tente novamente.');
        }
        this.turnstileToken.set('');
        this.turnstileCmp?.reset();
        this.loading.set(false);
      },
    });
  }

  private passwordMatchValidator(group: FormGroup) {
    const pw = group.get('newPassword')?.value;
    const confirm = group.get('confirmPassword')?.value;
    return pw === confirm ? null : { mismatch: true };
  }

  get mismatch(): boolean {
    return this.form.hasError('mismatch') && this.form.get('confirmPassword')?.touched === true;
  }
}
