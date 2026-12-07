import { Component, computed, effect, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AchievementCelebrationService } from '../../../core/services/achievement-celebration.service';
import { LottieIconComponent } from '../lottie-icon/lottie-icon.component';
import { MedalIconComponent } from '../medal-icon/medal-icon.component';

/**
 * Celebração de conquistas: overlay central que exibe cada conquista desbloqueada
 * por ~2,5s. Com várias de uma vez, vira carrossel (avança sozinho, com dots e
 * botão de fechar por card). Montado na raiz do app; alimentado pela fila do
 * AchievementCelebrationService.
 */
@Component({
  selector: 'app-achievement-celebration',
  standalone: true,
  imports: [CommonModule, LottieIconComponent, MedalIconComponent],
  templateUrl: './achievement-celebration.component.html',
  styleUrl: './achievement-celebration.component.scss',
})
export class AchievementCelebrationComponent {
  private svc = inject(AchievementCelebrationService);

  protected readonly items = this.svc.queue;
  protected index = signal(0);

  protected current = computed(() => this.items()[this.index()] ?? null);
  protected visible = computed(() => this.items().length > 0 && this.index() < this.items().length);

  private readonly DURATION_MS = 2500;
  private timer: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    // Cada conquista fica visível por DURATION_MS e então avança; ao passar da
    // última, limpa a fila. Reage a mudanças de índice e de fila.
    effect(() => {
      const total = this.items().length;
      const idx = this.index();
      this.clearTimer();
      if (total === 0) return;
      if (idx >= total) { this.closeAll(); return; }
      this.timer = setTimeout(() => this.advance(), this.DURATION_MS);
    });
  }

  /** Avança para a próxima conquista (ou fecha tudo se for a última). */
  protected advance(): void {
    this.index.update(i => i + 1);
  }

  protected closeAll(): void {
    this.clearTimer();
    this.svc.clear();
    this.index.set(0);
  }

  private clearTimer(): void {
    if (this.timer) { clearTimeout(this.timer); this.timer = null; }
  }
}
