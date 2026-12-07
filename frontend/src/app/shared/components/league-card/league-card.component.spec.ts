import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { LeagueCardComponent } from './league-card.component';
import { LeagueService } from '../../../core/services/league.service';
import { League, LeagueEntry } from '../../../core/models/league.model';

// O card mostra a medalha animada (Lottie) — sem canvas no ambiente de teste, simula o player.
vi.mock('lottie-web/build/player/lottie_light', () => ({
  default: {
    loadAnimation: vi.fn(() => ({ destroy: vi.fn(), play: vi.fn(), goToAndStop: vi.fn(), addEventListener: vi.fn() })),
  },
}));

function entry(rank: number, xp: number, extra: Partial<LeagueEntry> = {}): LeagueEntry {
  return { rank, userId: 'u' + rank, name: 'Aluno ' + rank, hasAvatar: false, xp, isMe: false, zone: 'SAFE', tierIndex: 2, ...extra };
}

function league(entries: LeagueEntry[], myRank: number, myXp: number): League {
  return {
    tier: 'OURO', tierName: 'Ouro', tierEmoji: '🥇', tierIndex: 2, totalTiers: 6, cycle: '2026-W45',
    promoteCount: 3, relegateCount: 3, myRank, myXp, lastResult: null, entries,
  };
}

describe('LeagueCardComponent', () => {
  function create(l: League) {
    TestBed.configureTestingModule({
      imports: [LeagueCardComponent],
      providers: [provideRouter([]), { provide: LeagueService, useValue: { getMyLeague: () => of(l) } }],
    });
    const fixture = TestBed.createComponent(LeagueCardComponent);
    fixture.detectChanges();
    return fixture.componentInstance as unknown as {
      podium: () => LeagueEntry[]; xpToPromotion: () => number; daysLeft: () => number;
    };
  }

  it('mostra o pódio da minha divisão e quanto falta para a zona de promoção', () => {
    const c = create(league([
      entry(1, 500, { zone: 'PROMOTION' }), entry(2, 400, { zone: 'PROMOTION' }), entry(3, 300, { zone: 'PROMOTION' }),
      entry(5, 120, { isMe: true }), entry(1, 900, { tierIndex: 3 }),
    ], 5, 120));

    expect(c.podium().map(e => e.xp)).toEqual([500, 400, 300]);
    expect(c.xpToPromotion()).toBe(181); // passar o 3º (300) → 300 - 120 + 1
    expect(c.daysLeft()).toBeGreaterThanOrEqual(1);
    expect(c.daysLeft()).toBeLessThanOrEqual(7);
  });

  it('usa a medalha animada da divisão (não o emoji)', () => {
    TestBed.configureTestingModule({
      imports: [LeagueCardComponent],
      providers: [provideRouter([]), { provide: LeagueService, useValue: { getMyLeague: () => of(league([], 0, 0)) } }],
    });
    const fixture = TestBed.createComponent(LeagueCardComponent);
    fixture.detectChanges();
    const lottie = fixture.nativeElement.querySelector('app-lottie-icon.lgc-emoji');
    expect(lottie).toBeTruthy();
    expect((fixture.componentInstance as unknown as { tierAsset: (i: number) => string }).tierAsset(4))
      .toBe('assets/lottie/league-rubi.json');
  });

  it('já na zona de promoção não mostra quanto falta', () => {
    const c = create(league([entry(1, 500, { isMe: true, zone: 'PROMOTION' })], 1, 500));
    expect(c.xpToPromotion()).toBe(0);
  });
});
