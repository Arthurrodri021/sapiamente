import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { LeagueService } from '../../core/services/league.service';
import { League, LeagueEntry, leagueTierAsset } from '../../core/models/league.model';
import { environment } from '../../../environments/environment';
import { LottieIconComponent } from '../../shared/components/lottie-icon/lottie-icon.component';

/**
 * Card "Liga da semana": divisão atual do usuário + placar geral da semana (todos os jogadores,
 * agrupados por divisão; ↑/↓ marca quem sobe/desce na sala de cada um) + banner do último fechamento.
 */
@Component({
  selector: 'app-league',
  standalone: true,
  imports: [CommonModule, LottieIconComponent],
  templateUrl: './league.component.html',
  styleUrl: './league.component.scss',
})
export class LeagueComponent implements OnInit {
  private leagueService = inject(LeagueService);

  protected readonly loading = signal(false);
  protected readonly data = signal<League | null>(null);

  ngOnInit(): void { this.load(); }
  reload(): void { this.load(); }

  private load(): void {
    this.loading.set(true);
    this.leagueService.getMyLeague().subscribe({
      next: d => { this.data.set(d); this.loading.set(false); },
      error: () => { this.loading.set(false); },
    });
  }

  protected avatarUrl(userId: string): string {
    return `${environment.apiUrl}/public/avatars/${userId}`;
  }
  protected initial(name: string): string { return (name?.trim()?.[0] ?? '?').toUpperCase(); }

  /** Medalha animada da divisão (Bronze → Diamante). */
  protected readonly tierAsset = leagueTierAsset;

  protected tiers(total: number): number[] {
    return Array.from({ length: total }, (_, i) => i);
  }

  /** Cabeçalho de divisão — na primeira linha de cada divisão (a lista vem agrupada). */
  protected startsTier(i: number, entries: LeagueEntry[]): boolean {
    return i === 0 || entries[i].tierIndex !== entries[i - 1].tierIndex;
  }
}
