import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { CommonModule } from '@angular/common';
import { LeaderboardComponent } from '../../shared/components/leaderboard/leaderboard.component';
import { LeagueComponent } from '../league/league.component';

interface Board { id: string; label: string; period: string; scoreLabel: string; }

/**
 * Ranking — Liga semanal (aba padrão, onde está a competição de todo mundo) + abas por dinâmica;
 * o placar das dinâmicas é o componente compartilhado `app-leaderboard`, que carrega o
 * board/ciclo selecionado (acessível sem participar).
 */
@Component({
  selector: 'app-ranking',
  standalone: true,
  imports: [CommonModule, LeaderboardComponent, LeagueComponent],
  templateUrl: './ranking.component.html',
  styleUrl: './ranking.component.scss',
})
export class RankingComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);

  protected readonly boards: Board[] = [
    { id: 'DAILY_CHALLENGE', label: 'Desafio Diário', period: 'DAILY',  scoreLabel: 'pts' },
    { id: 'SURVIVAL',        label: 'Morte Súbita',   period: 'WEEKLY', scoreLabel: 'seq.' },
    { id: 'MARATHON',        label: 'Maratona',       period: 'WEEKLY', scoreLabel: 'pts' },
  ];
  protected readonly active = signal<Board>(this.boards[0]);
  /** Liga semanal selecionada (padrão ao abrir o Ranking). */
  protected readonly leagueActive = signal(true);

  /** `?aba=` abre direto numa dinâmica (atalhos da página Desafios); sem ela, abre na Liga. */
  ngOnInit(): void {
    const aba = this.route.snapshot.queryParamMap.get('aba');
    const board = this.boards.find(b => b.id === aba);
    if (board) this.select(board);
  }

  protected selectLeague(): void {
    this.leagueActive.set(true);
  }

  protected select(b: Board): void {
    this.leagueActive.set(false);
    this.active.set(b);
  }
}
