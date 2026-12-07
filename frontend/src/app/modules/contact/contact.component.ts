import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule, Location } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ContactService } from './contact.service';
import { NotificationService } from '../../core/services/notification.service';
import { AuthService } from '../../core/services/auth.service';
import { UserService } from '../../core/services/user.service';

/**
 * Fale Conosco — página pública. Qualquer pessoa pode enviar uma mensagem escolhendo o tema.
 * Se o usuário estiver logado, nome/e-mail são pré-preenchidos.
 */
@Component({
  selector: 'app-contact',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './contact.component.html',
  styleUrl: './contact.component.scss',
})
export class ContactComponent implements OnInit {
  private fb = inject(FormBuilder);
  private service = inject(ContactService);
  private notify = inject(NotificationService);
  private auth = inject(AuthService);
  private userService = inject(UserService);
  private location = inject(Location);
  private router = inject(Router);

  protected readonly topics = signal<string[]>([]);
  protected readonly loading = signal(false);
  protected readonly sent = signal(false);
  /** Se o usuário está logado: mostra "Voltar" (para a página anterior, mantendo a sessão). */
  protected readonly loggedIn = signal(false);

  protected form: FormGroup = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(255)]],
    topic: ['', [Validators.required]],
    message: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(4000)]],
  });

  ngOnInit(): void {
    this.loggedIn.set(this.auth.isAuthenticated());
    this.service.topics().subscribe({
      next: t => this.topics.set(t),
      error: () => this.topics.set([]),
    });

    // Pré-preenche com os dados do usuário logado (se houver).
    const profile = this.userService.currentProfile();
    const user = this.auth.currentUser();
    const name = profile?.name ?? user?.name ?? '';
    const email = profile?.email ?? user?.email ?? '';
    if (name && name !== email) this.form.patchValue({ name });
    if (email) this.form.patchValue({ email });
  }

  protected submit(): void {
    if (this.loading()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.service.submit(this.form.getRawValue()).subscribe({
      next: () => {
        this.sent.set(true);
        this.loading.set(false);
        this.notify.success('Mensagem enviada! Responderemos no seu e-mail.');
      },
      error: err => {
        this.loading.set(false);
        if (err?.status === 429) {
          this.notify.error('Você enviou muitas mensagens. Aguarde um instante e tente novamente.');
        } else {
          this.notify.error(err?.error?.message ?? 'Não foi possível enviar sua mensagem.');
        }
      },
    });
  }

  /** Permite enviar outra mensagem após o sucesso. */
  protected sendAnother(): void {
    this.sent.set(false);
    this.form.patchValue({ topic: '', message: '' });
    this.form.markAsUntouched();
  }

  /**
   * Volta para a página anterior mantendo a sessão. Usa o histórico do navegador quando há
   * navegação prévia dentro do app; caso contrário cai no Perfil (origem do link logado).
   */
  protected goBack(): void {
    if (window.history.length > 1) {
      this.location.back();
    } else {
      this.router.navigate(['/perfil']);
    }
  }
}
