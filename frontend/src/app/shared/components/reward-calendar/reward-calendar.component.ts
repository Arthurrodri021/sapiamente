import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AnimatedEmojiComponent } from '../../../shared/components/animated-emoji/animated-emoji.component';
import { LottieIconComponent } from '../lottie-icon/lottie-icon.component';
import { RewardService } from '../../../core/services/reward.service';
import { UserService } from '../../../core/services/user.service';
import { NotificationService } from '../../../core/services/notification.service';
import {
  RewardAvatarPrize, RewardCalendar, RewardClaim, RewardDay, RewardDayStatus, RewardKind,
} from '../../../core/models/reward.model';
import { avatarAsset } from '../../../modules/perfil/avatar-templates';

/** Um prêmio da coleta, na ordem em que aparece na revelação. */
interface PrizeCard {
  kind: 'coins' | 'voucher' | 'heart' | 'powerup' | 'xp';
  amount: number;
  label: string;
  /** Material Icon do power-up. */
  icon?: string;
}

/** Duração da fase "abrindo o presente" antes de revelar os prêmios. */
const OPENING_MS = 1300;
/** Atraso entre um cartão de prêmio e o próximo (casa com o CSS: --i × 140ms + 150ms). */
const STAGGER_MS = 140;
const COUNT_UP_MS = 900;

/**
 * Modal do calendário de recompensas (PD-4). Abre sozinho no 1º acesso do dia quando há prêmio a
 * coletar; mostra a semana corrida (segunda a domingo, o que cada dia dá — moedas, ícone novo,
 * power-up, coração ou simulado grátis — e se foi coletado, não coletado ou perdido) e o botão
 * Coletar. Ao coletar, toca a animação de prêmio: o presente treme e abre, raios e confete, e cada
 * prêmio (ícone, moedas com contagem, simulado, coração, power-up, XP) entra em sequência — com
 * "Usar agora" quando o prêmio é um ícone.
 */
@Component({
  selector: 'app-reward-calendar',
  standalone: true,
  imports: [CommonModule, LottieIconComponent, AnimatedEmojiComponent],
  templateUrl: './reward-calendar.component.html',
  styleUrl: './reward-calendar.component.scss',
})
export class RewardCalendarComponent implements OnInit, OnDestroy {
  protected readonly rewards = inject(RewardService);
  private readonly userService = inject(UserService);
  private readonly notify = inject(NotificationService);

  protected readonly cal = this.rewards.calendar;
  protected readonly claiming = signal(false);
  protected readonly result = signal<RewardClaim | null>(null);
  /** 'opening' = presente tremendo/abrindo; 'revealed' = prêmios à mostra. */
  protected readonly phase = signal<'opening' | 'revealed'>('revealed');
  /** Moedas exibidas durante a contagem (0 → total). */
  protected readonly coinsShown = signal(0);
  protected readonly applyingAvatar = signal(false);
  protected readonly avatarApplied = signal(false);
  protected readonly avatarAsset = avatarAsset;
  protected readonly weekLabels = ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom'];

  /** Prêmios da coleta (sem o ícone, que tem cartão próprio em destaque). */
  protected readonly prizes = computed<PrizeCard[]>(() => {
    const r = this.result();
    if (!r) return [];
    const out: PrizeCard[] = [];
    if (r.coins > 0) out.push({ kind: 'coins', amount: r.coins, label: 'moedas' });
    if (r.vouchers > 0) {
      out.push({ kind: 'voucher', amount: r.vouchers, label: r.vouchers > 1 ? 'simulados grátis' : 'simulado grátis' });
    }
    if (r.hearts > 0) out.push({ kind: 'heart', amount: r.hearts, label: r.hearts > 1 ? 'corações' : 'coração' });
    if (r.powerUp) {
      out.push({ kind: 'powerup', amount: r.powerUp.quantity, label: r.powerUp.name, icon: r.powerUp.icon || 'bolt' });
    }
    if (r.xp > 0) out.push({ kind: 'xp', amount: r.xp, label: 'XP' });
    return out;
  });

  private timers: ReturnType<typeof setTimeout>[] = [];
  private rafId: number | null = null;

  ngOnInit(): void {
    this.rewards.load();
  }

  ngOnDestroy(): void {
    this.stopAnimation();
  }

  protected dayStatus(c: RewardCalendar, day: number): RewardDayStatus {
    const fromServer = c.week?.find(w => w.day === day)?.status;
    if (fromServer) return fromServer;
    // Backend antigo (sem `week`): só dá para inferir hoje e o futuro.
    if (day === c.todayDay) return c.claimedToday ? 'CLAIMED' : 'AVAILABLE';
    return day > c.todayDay ? 'UPCOMING' : 'NONE';
  }

  /** Tipo do prêmio do dia (backends antigos não mandam `kind`: infere pelos flags). */
  protected dayKind(d: RewardDay): RewardKind {
    return d.kind ?? (d.voucherDay ? 'VOUCHER' : d.heartDay ? 'HEART' : 'COINS');
  }

  /** Texto curto do prêmio do dia na tira (a época do ícone sazonal vai numa 2ª linha). */
  protected dayAmount(d: RewardDay): string {
    switch (this.dayKind(d)) {
      case 'AVATAR': return 'Ícone';
      case 'POWERUP': return 'Power-up';
      case 'HEART': return 'Coração';
      case 'VOUCHER': return 'Simulado';
      default: return `+${d.coins}`;
    }
  }

  /** Classe visual do dia na tira. */
  protected dayState(c: RewardCalendar, day: number): 'done' | 'today' | 'locked' | 'unclaimed' | 'missed' {
    switch (this.dayStatus(c, day)) {
      case 'CLAIMED': return 'done';
      case 'AVAILABLE': return 'today';
      case 'NOT_CLAIMED': return 'unclaimed';
      case 'MISSED': return 'missed';
      default: return 'locked';
    }
  }

  /** O ícone do prêmio só anima nos dias coletados ou em aberto hoje. */
  protected dayLive(c: RewardCalendar, day: number): boolean {
    const st = this.dayState(c, day);
    return st === 'done' || st === 'today';
  }

  /** Índice de entrada (stagger) de um cartão: o ícone em destaque vem antes dos demais. */
  protected popIndex(i: number): number {
    return (this.result()?.avatar ? 2 : 1) + i;
  }

  protected claim(): void {
    if (this.claiming()) return;
    this.claiming.set(true);
    this.rewards.claim().subscribe({
      next: r => {
        this.claiming.set(false);
        if (!r.claimed) { this.close(); return; }
        this.result.set(r);
        this.playReveal(r);
        const c = this.cal();
        if (c) {
          this.rewards.setCalendar({
            ...c, claimedToday: true, claimableToday: false,
            currentDay: r.day, todayDay: r.day,
            week: c.week?.map(w => w.day === r.day ? { ...w, status: 'CLAIMED' as const } : w),
            voucherBalance: r.voucherBalance, totalDays: r.totalDays,
          });
        }
        // Recarrega o perfil → o header (moedas/XP) atualiza na hora.
        this.userService.loadProfile().subscribe({ error: () => {} });
      },
      error: () => { this.claiming.set(false); },
    });
  }

  /** Presente tremendo → abre → prêmios entram em sequência; as moedas contam de 0 ao total. */
  private playReveal(r: RewardClaim): void {
    this.stopAnimation();
    this.coinsShown.set(0);
    this.phase.set('opening');
    this.timers.push(setTimeout(() => {
      this.phase.set('revealed');
      if (r.coins > 0) {
        const coinsIndex = this.popIndex(0); // moedas são o 1º cartão quando existem
        this.timers.push(setTimeout(() => this.countUp(r.coins), coinsIndex * STAGGER_MS + 300));
      }
    }, OPENING_MS));
  }

  private countUp(total: number): void {
    const start = performance.now();
    const step = (now: number) => {
      const t = Math.min(1, (now - start) / COUNT_UP_MS);
      const eased = 1 - Math.pow(1 - t, 3);
      this.coinsShown.set(Math.round(total * eased));
      this.rafId = t < 1 ? requestAnimationFrame(step) : null;
    };
    this.rafId = requestAnimationFrame(step);
  }

  private stopAnimation(): void {
    this.timers.forEach(clearTimeout);
    this.timers = [];
    if (this.rafId !== null) { cancelAnimationFrame(this.rafId); this.rafId = null; }
  }

  /** "Usar agora": aplica o ícone recém-ganho como foto de perfil. */
  protected useAvatar(a: RewardAvatarPrize): void {
    if (this.applyingAvatar() || this.avatarApplied()) return;
    this.applyingAvatar.set(true);
    this.userService.uploadTemplateAvatar(avatarAsset(a.id), a.id).subscribe({
      next: () => {
        this.applyingAvatar.set(false);
        this.avatarApplied.set(true);
        this.notify.success(`${a.label} agora é sua foto de perfil!`);
      },
      error: err => {
        this.applyingAvatar.set(false);
        this.notify.error(err?.error?.message ?? 'Não foi possível aplicar o ícone.');
      },
    });
  }

  protected close(): void {
    this.stopAnimation();
    this.phase.set('revealed');
    this.avatarApplied.set(false);
    this.result.set(null);
    this.rewards.closeModal();
  }
}
