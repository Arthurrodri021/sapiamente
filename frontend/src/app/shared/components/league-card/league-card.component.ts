import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LeagueService } from '../../../core/services/league.service';
import { League, LeagueEntry, leagueTierAsset } from '../../../core/models/league.model';
import { LottieIconComponent } from '../lottie-icon/lottie-icon.component';
import { environment } from '../../../../environments/environment';

/**
 * Card "Sua posição na Liga" do Início: divisão, posição na sala, zona (sobe/desce), quanto falta
 * para a zona de promoção, os 3 primeiros da divisão e quando a semana fecha — com atalho para o
 * Ranking. Dá visibilidade ao ranking (antes só no fim da página de Desafios).
 */
@Component({
  selector: 'app-league-card',
  standalone: true,
  imports: [RouterLink, LottieIconComponent],
  templateUrl: './league-card.component.html',
  styleUrl: './league-card.component.scss',
})
export class LeagueCardComponent implements OnInit {
  private readonly leagueService = inject(LeagueService);

  protected readonly league = signal<League | null>(null);
  protected readonly failed = signal(false);
  /** Medalha animada da divisão (mesma da página da Liga). */
  protected readonly tierAsset = leagueTierAsset;

  /** Minha linha no placar (traz a zona calculada na minha sala). */
  protected readonly me = computed<LeagueEntry | null>(() => this.league()?.entries.find(e => e.isMe) ?? null);

  /** Os 3 primeiros da minha divisão. */
  protected readonly podium = computed<LeagueEntry[]>(() => {
    const l = this.league();
    if (!l) return [];
    return l.entries
      .filter(e => (e.tierIndex ?? l.tierIndex) === l.tierIndex)
      .sort((a, b) => a.rank - b.rank)
      .slice(0, 3);
  });

  /** XP que falta para alcançar o último lugar da zona de promoção da divisão (0 se já está nela). */
  protected readonly xpToPromotion = computed<number>(() => {
    const l = this.league();
    const me = this.me();
    if (!l || !me || me.zone === 'PROMOTION' || l.promoteCount <= 0) return 0;
    const cut = l.entries.find(e => (e.tierIndex ?? l.tierIndex) === l.tierIndex && e.rank === l.promoteCount);
    return cut ? Math.max(1, cut.xp - l.myXp + 1) : 0;
  });

  /** Dias até a virada da semana da Liga (segunda-feira, fuso de Brasília). */
  protected readonly daysLeft = computed<number>(() => {
    const now = new Date(new Date().toLocaleString('en-US', { timeZone: 'America/Sao_Paulo' }));
    const dow = now.getDay(); // 0 = domingo
    return dow === 0 ? 1 : 8 - dow;
  });

  ngOnInit(): void {
    this.leagueService.getMyLeague().subscribe({
      next: l => this.league.set(l),
      error: () => this.failed.set(true),
    });
  }

  protected avatarUrl(userId: string): string {
    return `${environment.apiUrl}/public/avatars/${userId}`;
  }

  protected initials(name: string): string {
    return name.split(/\s+/).filter(Boolean).slice(0, 2).map(p => p[0]?.toUpperCase() ?? '').join('');
  }
}
