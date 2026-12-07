import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule, DOCUMENT } from '@angular/common';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { NotificationService } from '../../core/services/notification.service';
import { ContactService } from '../contact/contact.service';
import { AdSlotComponent } from '../../shared/components/ad-slot/ad-slot.component';
import { AD_SLOTS } from '../../core/config/ad-slots';
import { BlogService } from '../blog/blog.service';
import { BlogPostSummary } from '../blog/blog.model';
import { BlogCardComponent } from '../blog/blog-card/blog-card.component';
import { AnimatedEmojiComponent } from '../../shared/components/animated-emoji/animated-emoji.component';
import { LandingQuizComponent } from './landing-quiz/landing-quiz.component';
import { LandingTrailComponent } from './landing-trail/landing-trail.component';
import { TopbarComponent } from '../../layout/topbar/topbar.component';

/** Fontes só da página inicial (Lexend + JetBrains Mono) — carregadas aqui para não pesar no app. */
const LANDING_FONTS_ID = 'lp-fonts';
const LANDING_FONTS_HREF =
  'https://fonts.googleapis.com/css2?family=Lexend:wght@300..800&family=JetBrains+Mono:wght@500;700&display=swap';

/**
 * Landing page pública (rota raiz) — tema claro gamificado: minijogo de 3 questões (só no
 * navegador), mapa da trilha, diferencial TRI, blog, faixa final e Fale Conosco.
 * Usuário já autenticado é redirecionado para o app.
 */
@Component({
  selector: 'app-landing',
  standalone: true,
  imports: [
    CommonModule, RouterLink, ReactiveFormsModule, AdSlotComponent, BlogCardComponent,
    AnimatedEmojiComponent, LandingQuizComponent, LandingTrailComponent, TopbarComponent,
  ],
  templateUrl: './landing.component.html',
  styleUrl: './landing.component.scss',
})
export class LandingComponent implements OnInit {
  /** Ids dos blocos do AdSense (vazio = placeholder) — ver core/config/ad-slots.ts. */
  protected readonly adSlots = AD_SLOTS;
  private auth = inject(AuthService);
  private router = inject(Router);
  private fb = inject(FormBuilder);
  private contact = inject(ContactService);
  private notify = inject(NotificationService);
  private blog = inject(BlogService);
  private document = inject(DOCUMENT);

  /** 3 artigos mais recentes para a seção "Do blog" (vazio/erro → a seção não aparece). */
  protected readonly latestPosts = signal<BlogPostSummary[]>([]);

  protected readonly topics = signal<string[]>([]);
  protected readonly sending = signal(false);
  protected readonly sent = signal(false);

  protected form: FormGroup = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(120)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(255)]],
    topic: ['', [Validators.required]],
    message: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(4000)]],
  });

  ngOnInit(): void {
    if (this.auth.isAuthenticated()) {
      this.router.navigate(['/dashboard']);
      return;
    }
    this.loadFonts();
    this.contact.topics().subscribe({
      next: t => this.topics.set(t),
      error: () => this.topics.set([]),
    });
    this.blog.list({ size: 3 }).subscribe({
      next: page => this.latestPosts.set(page.items ?? []),
      error: () => this.latestPosts.set([]),
    });
  }

  private loadFonts(): void {
    if (this.document.getElementById(LANDING_FONTS_ID)) return;
    const link = this.document.createElement('link');
    link.id = LANDING_FONTS_ID;
    link.rel = 'stylesheet';
    link.href = LANDING_FONTS_HREF;
    this.document.head.appendChild(link);
  }

  protected submitContact(): void {
    if (this.sending()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.sending.set(true);
    this.contact.submit(this.form.getRawValue()).subscribe({
      next: () => {
        this.sent.set(true);
        this.sending.set(false);
        this.form.reset();
        this.notify.success('Mensagem enviada! Responderemos no seu e-mail.');
      },
      error: err => {
        this.sending.set(false);
        if (err?.status === 429) {
          this.notify.error('Você enviou muitas mensagens. Aguarde um instante e tente novamente.');
        } else {
          this.notify.error(err?.error?.message ?? 'Não foi possível enviar sua mensagem.');
        }
      },
    });
  }
}
