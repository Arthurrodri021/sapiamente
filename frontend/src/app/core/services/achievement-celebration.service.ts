import { Injectable, signal } from '@angular/core';

export interface CelebrationItem {
  code: string;
  name: string;
  xpReward: number;
  icon: string;
}

/**
 * Fila global de conquistas recém-desbloqueadas para a animação de celebração.
 * Qualquer tela (roleta, simulado) enfileira; o AchievementCelebrationComponent
 * (montado na raiz do app) exibe em carrossel.
 */
@Injectable({ providedIn: 'root' })
export class AchievementCelebrationService {
  readonly queue = signal<CelebrationItem[]>([]);

  enqueue(items: CelebrationItem[] | undefined | null): void {
    if (!items || items.length === 0) return;
    this.queue.update(q => [...q, ...items]);
  }

  clear(): void {
    this.queue.set([]);
  }
}
