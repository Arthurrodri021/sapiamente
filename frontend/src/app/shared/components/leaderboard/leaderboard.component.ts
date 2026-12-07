import { Component, Input, OnChanges, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { LottieIconComponent } from '../lottie-icon/lottie-icon.component';
import { MedalIconComponent } from '../medal-icon/medal-icon.component';
import { RankingService } from '../../../core/services/ranking.service';
import { PlayerService } from '../../../core/services/player.service';
import { Leaderboard, PlayerCard } from '../../../core/models/ranking.model';
import { environment } from '../../../../environments/environment';

/**
 * Placar reutilizável de um board/ciclo. Mostra troféu (1º–3º) ou número, a foto do usuário e o
 * nome; ao passar o mouse numa linha, busca e exibe o cartão do jogador (nome, rankings, conquistas).
 * Acessível sem participar. Recarrega ao mudar os inputs.
 */
@Component({
  selector: 'app-leaderboard',
  standalone: true,
  imports: [CommonModule, LottieIconComponent, MedalIconComponent],
  templateUrl: './leaderboard.component.html',
  styleUrl: './leaderboard.component.scss',
})
export class LeaderboardComponent implements OnChanges {
  @Input({ required: true }) board!: string;
  @Input() period = 'WEEKLY';
  @Input() scoreLabel = 'pts';

  private rankingService = inject(RankingService);
  private playerService = inject(PlayerService);

  protected readonly loading = signal(false);
  protected readonly data = signal<Leaderboard | null>(null);
  protected readonly hover = signal<{ card: PlayerCard | null; x: number; y: number } | null>(null);

  /** Troféu do pódio: 1º ouro, 2º prata, 3º bronze (assets padrão do sistema). */
  protected trophyFor(rank: number): string {
    return rank === 1 ? 'assets/lottie/trophy.json'
      : rank === 2 ? 'assets/lottie/trophy-silver.json'
        : 'assets/lottie/trophy-bronze.json';
  }

  protected avatarUrl(userId: string): string {
    return `${environment.apiUrl}/public/avatars/${userId}`;
  }

  protected initial(name: string): string {
    return (name?.trim()?.[0] ?? '?').toUpperCase();
  }

  protected onEnter(userId: string, ev: MouseEvent): void {
    this.hover.set({ card: null, x: ev.clientX, y: ev.clientY });
    this.playerService.getCard(userId).subscribe({
      next: card => { const h = this.hover(); if (h) this.hover.set({ ...h, card }); },
      error: () => { /* mantém o loading; sai no leave */ },
    });
  }

  protected onLeave(): void {
    this.hover.set(null);
  }

  ngOnChanges(): void {
    this.load();
  }

  /** Recarrega o placar (ex.: após concluir uma rodada que alterou o ranking). */
  reload(): void {
    this.load();
  }

  private load(): void {
    if (!this.board) return;
    this.loading.set(true);
    this.data.set(null);
    this.rankingService.getLeaderboard(this.board, this.period).subscribe({
      next: d => { this.data.set(d); this.loading.set(false); },
      error: () => { this.loading.set(false); },
    });
  }
}
