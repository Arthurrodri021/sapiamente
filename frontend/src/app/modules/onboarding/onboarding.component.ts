import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { LottieIconComponent } from '../../shared/components/lottie-icon/lottie-icon.component';
import { Router } from '@angular/router';
import { UserService } from '../../core/services/user.service';
import { AuthService } from '../../core/services/auth.service';
import { RoletaArea } from '../../core/models/user.model';

interface AreaOption { id: RoletaArea; label: string; emoji: string; desc: string; }
interface SectionOption { id: string; label: string; }

/**
 * Coleta de perfil pós-cadastro (modal). Aparece uma vez, no 1º acesso ao app, quando o
 * onboarding ainda não foi concluído. Coleta tipo de prova + área preferida para direcionar
 * a Roleta (prioriza/pré-seleciona a área). Pode ser pulada.
 */
@Component({
  selector: 'app-onboarding',
  standalone: true,
  imports: [CommonModule, LottieIconComponent],
  templateUrl: './onboarding.component.html',
  styleUrl: './onboarding.component.scss',
})
export class OnboardingComponent implements OnInit {
  private userService = inject(UserService);
  private auth = inject(AuthService);
  private router = inject(Router);

  protected readonly open = signal(false);
  protected readonly saving = signal(false);

  // Catálogo de seções (PD-3) — default resiliente, sobrescrito pelo GET /api/sections.
  // ENEM e FUVEST são Vestibular (mesma trilha); cada seção isola a sua trilha.
  protected readonly sections = signal<SectionOption[]>([
    { id: 'VESTIBULAR', label: 'Vestibular' },
    { id: 'CONCURSO', label: 'Concurso' },
    { id: 'OAB', label: 'OAB' },
    { id: 'RESIDENCIA', label: 'Residência' },
  ]);
  protected readonly areas: AreaOption[] = [
    { id: 'EXATAS', label: 'Exatas', emoji: '🧮', desc: 'Matemática, Física, Química, Biologia' },
    { id: 'HUMANAS', label: 'Humanas', emoji: '🌍', desc: 'História, Geografia, Filosofia, Sociologia' },
    { id: 'LINGUAGENS', label: 'Linguagens', emoji: '📚', desc: 'Interpretação, literatura, artes e línguas' },
  ];

  protected readonly examType = signal<string>('');
  protected readonly area = signal<RoletaArea>('');

  ngOnInit(): void {
    if (!this.auth.isAuthenticated()) return;
    this.userService.getPreferences().subscribe({
      next: p => { if (!p.onboardingCompleted) this.open.set(true); },
      error: () => { /* silencioso — não bloqueia o app */ },
    });
    this.userService.getSections().subscribe({
      next: s => { if (s?.length) this.sections.set(s); },
      error: () => { /* mantém o catálogo default */ },
    });
  }

  protected save(): void {
    if (this.saving()) return;
    this.saving.set(true);
    this.userService.saveOnboarding({
      preferredArea: this.area(),
      preferredExamType: this.examType(),
    }).subscribe({
      next: () => { this.finishAndGoToRoleta(); },
      error: () => { this.finishAndGoToRoleta(); },
    });
  }

  /** Fecha o modal e leva o usuário direto à Roleta (onde o tutorial guiado inicia). */
  private finishAndGoToRoleta(): void {
    this.saving.set(false);
    this.open.set(false);
    this.router.navigate(['/trilha']);
  }

  /** Pular = conclui o onboarding sem preferências (não reaparece). */
  protected skip(): void {
    this.examType.set('');
    this.area.set('');
    this.save();
  }
}
