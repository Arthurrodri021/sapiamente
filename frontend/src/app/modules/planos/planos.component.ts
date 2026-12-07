import { Component, OnInit, OnDestroy, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Location, DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { PlansService, CoinPackage } from '../../core/services/plans.service';
import { AuthService } from '../../core/services/auth.service';
import { AnalyticsService } from '../../core/services/analytics.service';
import { UserService } from '../../core/services/user.service';
import { Plan, SubscriptionStatus, CouponPreview } from '../../core/models/plan.model';
import { NotificationService } from '../../core/services/notification.service';
import { AnimatedEmojiComponent } from '../../shared/components/animated-emoji/animated-emoji.component';
import { LottieIconComponent } from '../../shared/components/lottie-icon/lottie-icon.component';
import { RoletaService } from '../roleta/roleta.service';
import { MascotLoaderComponent } from '../../shared/components/mascot-loader/mascot-loader.component';

/** Intervalo e limite do polling pós-checkout (aguarda o webhook ativar a assinatura). */
const POLL_INTERVAL_MS = 4000;
const POLL_MAX_ATTEMPTS = 8;

@Component({
  selector: 'app-planos',
  standalone: true,
  imports: [DatePipe, DecimalPipe, LottieIconComponent, AnimatedEmojiComponent, FormsModule, MascotLoaderComponent],
  templateUrl: './planos.component.html',
  styleUrl: './planos.component.scss',
})
export class PlanosComponent implements OnInit, OnDestroy {
  private destroyRef = inject(DestroyRef);
  private notify = inject(NotificationService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private userService = inject(UserService);
  private roletaService = inject(RoletaService);
  private analytics = inject(AnalyticsService);

  plans: Plan[] = [];
  loading = signal(true);
  checkingOut: string | null = null;

  subscription = signal<SubscriptionStatus | null>(null);
  cancelling = signal(false);
  confirmingCancel = signal(false);
  awaitingActivation = signal(false);

  currentPlan = 'free';
  private profilePlanLoaded = false;

  /** Pacotes de moedas reais (GET /api/coin-packages). */
  coinPacks = signal<CoinPackage[]>([]);
  buyingCoins: string | null = null;

  // ── Cupom de desconto ────────────────────────────────────────────────────────
  couponInput = signal('');
  appliedCoupon = signal<CouponPreview | null>(null);
  couponError = signal('');
  validatingCoupon = signal(false);

  private pollTimer: ReturnType<typeof setTimeout> | null = null;

  // ── Sem corações (vindo da Roleta com ?reason=hearts) ────────────────────────
  /** Mostra o aviso "Assine o Premium ou aguarde" com contador até a recarga. */
  outOfHearts = signal(false);
  heartsSecondsLeft = signal(0);
  private heartsTimer: ReturnType<typeof setInterval> | null = null;

  /** Contador regressivo formatado HH:MM:SS até a recarga dos corações. */
  get heartsCountdown(): string {
    const total = Math.max(0, this.heartsSecondsLeft());
    const h = Math.floor(total / 3600);
    const m = Math.floor((total % 3600) / 60);
    const s = total % 60;
    const pad = (n: number) => n.toString().padStart(2, '0');
    return `${pad(h)}:${pad(m)}:${pad(s)}`;
  }

  constructor(
    private plansService: PlansService,
    private auth: AuthService,
    private location: Location,
  ) {}

  goBack(): void {
    this.location.back();
  }

  ngOnInit(): void {
    this.trackVisit();
    // O plano do JWT/auth é fixo ('FREE'); a fonte de verdade é o perfil resolvido no
    // backend (assinatura ativa + expiração). Recarrega a cada entrada na tela.
    this.currentPlan = this.userService.currentProfile()?.plan ?? 'free';
    // Login tardio: perfil/assinatura/loja só para logado (visitante vê só a tabela de planos).
    if (this.auth.isAuthenticated()) {
      this.userService.loadProfile().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: profile => {
          this.profilePlanLoaded = true;
          this.currentPlan = (profile.plan ?? 'free').toLowerCase();
        },
        error: () => { /* mantém o plano da assinatura/cache */ },
      });
    }

    this.plansService.listPlans().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (data) => {
        this.plans = data;
        this.loading.set(false);
      },
      error: () => {
        this.notify.error('Não foi possível carregar os planos.');
        this.loading.set(false);
      },
    });

    if (this.auth.isAuthenticated()) {
      this.refreshSubscription();
      this.loadCoinPacks();
    }

    // Retorno do checkout do Asaas (callback successUrl → /planos?checkout=success[&coins=1])
    const qp = this.route.snapshot.queryParamMap;
    if (qp.get('checkout') === 'success') {
      const isCoins = qp.get('coins') === '1';
      this.analytics.track('checkout_returned', { kind: isCoins ? 'coins' : 'plan', status: 'success' });
      this.router.navigate([], { queryParams: {}, replaceUrl: true });
      if (isCoins) {
        const baseRaw = localStorage.getItem('coinsBaseline');
        const baseline = baseRaw != null ? Number(baseRaw) : null;
        localStorage.removeItem('coinsBaseline');
        this.notify.success('Pagamento recebido! Creditando suas moedas…');
        this.pollCoinsCredit(0, baseline);
      } else {
        this.notify.success('Pagamento recebido! Ativando sua assinatura…');
        this.awaitingActivation.set(true);
        this.pollUntilActive(0);
      }
    }

    // Veio da Roleta sem corações → aviso Premium + contador até a recarga.
    if (this.route.snapshot.queryParamMap.get('reason') === 'hearts') {
      this.initHeartsCountdown();
    }
  }

  /**
   * Medição: de onde o aluno chegou aos planos ({@code ?from=} nos CTAs de upgrade; os links antigos
   * {@code ?reason=coins|hearts} também valem). O retorno do pagamento não conta como visita.
   */
  private trackVisit(): void {
    const qp = this.route.snapshot.queryParamMap;
    if (qp.get('checkout')) return;
    const reason = qp.get('reason');
    const from = qp.get('from') ?? (reason === 'coins' ? 'no_coins' : reason === 'hearts' ? 'no_hearts' : 'direto');
    this.analytics.track('plans_viewed', { from });
  }

  ngOnDestroy(): void {
    if (this.pollTimer) clearTimeout(this.pollTimer);
    if (this.heartsTimer) clearInterval(this.heartsTimer);
  }

  // ── Corações ─────────────────────────────────────────────────────────────────

  private initHeartsCountdown(): void {
    this.outOfHearts.set(true);
    this.roletaService.getHearts().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: hs => {
        // Premium (ou já recarregado): não faz sentido o aviso — limpa.
        if (hs.premium || !hs.blocked) {
          this.outOfHearts.set(false);
          return;
        }
        this.heartsSecondsLeft.set(hs.secondsToReset);
        this.startHeartsTick();
      },
      error: () => this.outOfHearts.set(false),
    });
  }

  private startHeartsTick(): void {
    if (this.heartsTimer) clearInterval(this.heartsTimer);
    this.heartsTimer = setInterval(() => {
      const left = this.heartsSecondsLeft() - 1;
      if (left <= 0) {
        this.heartsSecondsLeft.set(0);
        if (this.heartsTimer) { clearInterval(this.heartsTimer); this.heartsTimer = null; }
        this.notify.success('Seus corações foram recarregados! Volte para a Trilha. ❤️');
      } else {
        this.heartsSecondsLeft.set(left);
      }
    }, 1000);
  }

  /** Recarga concluída (contador zerou): habilita o retorno à Roleta. */
  get heartsRecharged(): boolean {
    return this.outOfHearts() && this.heartsSecondsLeft() <= 0;
  }

  goToRoleta(): void {
    this.router.navigate(['/trilha']);
  }

  // ── Loja de moedas ───────────────────────────────────────────────────────────

  private loadCoinPacks(): void {
    this.plansService.listCoinPackages().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: packs => this.coinPacks.set(packs),
      error: () => { /* loja indisponível — seção fica vazia */ },
    });
  }

  buyCoins(pack: CoinPackage): void {
    if (this.buyingCoins) return;
    // Login tardio: comprar moedas exige conta — leva ao login voltando para os Planos.
    if (!this.auth.requireLogin('/planos')) return;
    this.buyingCoins = pack.code;
    this.plansService.buyCoins(pack.code).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: res => {
        this.buyingCoins = null;
        if (res.status === 'CREDITED') {
          this.notify.success(`+${res.coinsCredited} moedas adicionadas! 🪙`);
          this.userService.loadProfile().subscribe();   // atualiza saldo no header
        } else if (res.checkoutUrl) {
          // Guarda o saldo atual p/ detectar o crédito no retorno (webhook credita as moedas).
          const coins = this.userService.currentProfile()?.coins;
          if (coins != null) localStorage.setItem('coinsBaseline', String(coins));
          this.analytics.track('checkout_started', { kind: 'coins', pack: pack.code });
          this.analytics.flush(true);                    // a página vai sair para o gateway
          window.location.href = res.checkoutUrl;        // gateway real: redireciona ao checkout
        }
      },
      error: () => {
        this.buyingCoins = null;
        this.notify.error('Não foi possível concluir a compra de moedas.');
      },
    });
  }

  // ── Assinatura ──────────────────────────────────────────────────────────────

  private refreshSubscription(): void {
    this.plansService.getSubscriptionStatus().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: sub => {
        this.subscription.set(sub);
        if (!this.profilePlanLoaded && (sub.status === 'ACTIVE' || sub.status === 'PAST_DUE')) {
          this.currentPlan = sub.planId;
        }
      },
      error: () => { /* sem status — segue com o plano do login */ },
    });
  }

  /** Aguarda o webhook ativar a assinatura após o retorno do checkout. */
  private pollUntilActive(attempt: number): void {
    this.plansService.getSubscriptionStatus().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: sub => {
        if (sub.status === 'ACTIVE') {
          this.subscription.set(sub);
          this.currentPlan = sub.planId;
          this.awaitingActivation.set(false);
          this.notify.success('Assinatura Premium ativa. Bons estudos! 🎉');
          // Atualiza o perfil global (plano/anúncios em todo o app)
          this.userService.loadProfile().subscribe();
          return;
        }
        if (attempt + 1 >= POLL_MAX_ATTEMPTS) {
          this.awaitingActivation.set(false);
          this.notify.info('Pagamento em processamento. A ativação pode levar alguns minutos.');
          return;
        }
        this.pollTimer = setTimeout(() => this.pollUntilActive(attempt + 1), POLL_INTERVAL_MS);
      },
      error: () => this.awaitingActivation.set(false),
    });
  }

  /** Aguarda o webhook creditar as moedas após o retorno do checkout (atualiza o saldo no header). */
  private pollCoinsCredit(attempt: number, baseline: number | null): void {
    this.userService.loadProfile().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        const coins = this.userService.currentProfile()?.coins ?? null;
        if (baseline !== null && coins !== null && coins > baseline) {
          this.notify.success('Moedas creditadas! 🪙');
          return;
        }
        if (baseline === null && coins !== null) baseline = coins; // fallback: baseline do 1º fetch
        if (attempt + 1 >= POLL_MAX_ATTEMPTS) {
          this.notify.info('Pagamento em processamento. As moedas serão creditadas em instantes.');
          return;
        }
        this.pollTimer = setTimeout(() => this.pollCoinsCredit(attempt + 1, baseline), POLL_INTERVAL_MS);
      },
      error: () => { /* silencioso — o saldo aparece ao recarregar */ },
    });
  }

  get hasActiveSubscription(): boolean {
    const s = this.subscription();
    return !!s && (s.status === 'ACTIVE' || s.status === 'PAST_DUE');
  }

  get subscriptionPlanName(): string {
    const id = this.subscription()?.planId;
    return this.plans.find(p => p.id === id)?.name ?? 'Premium';
  }

  get subscriptionStatusLabel(): string {
    switch (this.subscription()?.status) {
      case 'ACTIVE': return 'Ativa';
      case 'PAST_DUE': return 'Pagamento pendente';
      case 'CANCELLED': return 'Cancelada';
      default: return '';
    }
  }

  startCancel(): void {
    this.confirmingCancel.set(true);
  }

  abortCancel(): void {
    this.confirmingCancel.set(false);
  }

  confirmCancel(): void {
    const sub = this.subscription();
    if (!sub?.subscriptionId || this.cancelling()) return;
    this.cancelling.set(true);

    this.plansService.cancelSubscription(sub.subscriptionId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.cancelling.set(false);
          this.confirmingCancel.set(false);
          this.notify.success('Assinatura cancelada. Você mantém o acesso até o fim do período pago.');
          this.refreshSubscription();
          this.userService.loadProfile().subscribe();
          this.currentPlan = 'free';
        },
        error: (err) => {
          this.cancelling.set(false);
          this.notify.error(err.error?.message ?? 'Não foi possível cancelar. Tente novamente.');
        },
      });
  }

  // ── Checkout ────────────────────────────────────────────────────────────────

  // Allowlist de hosts de checkout — evita open redirect caso a URL retornada seja adulterada.
  private static readonly ALLOWED_CHECKOUT_HOSTS = [
    'asaas.com',
    'mercadopago.com',
    'mercadopago.com.br',
    'stripe.com',
    'mock-gateway.example',
  ];

  private isAllowedCheckoutUrl(raw: string): boolean {
    let url: URL;
    try {
      url = new URL(raw);
    } catch {
      return false;
    }
    if (url.protocol !== 'https:') return false;
    const host = url.hostname.toLowerCase();
    return PlanosComponent.ALLOWED_CHECKOUT_HOSTS.some(
      (h) => host === h || host.endsWith('.' + h),
    );
  }

  checkout(plan: Plan): void {
    if (this.isCurrent(plan) || this.checkingOut) return;
    // Login tardio: assinar exige conta — leva ao login voltando para os Planos.
    if (!this.auth.requireLogin('/planos')) return;
    this.checkingOut = plan.id;

    this.plansService.createCheckout({
      planId: plan.id,
      provider: 'ASAAS',
      couponCode: this.appliedCoupon()?.code,
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          if (!this.isAllowedCheckoutUrl(res.checkoutUrl)) {
            this.notify.error('URL de pagamento inválida. Tente novamente.');
            this.checkingOut = null;
            return;
          }
          this.analytics.track('checkout_started', { kind: 'plan', plan: plan.id, coupon: !!this.appliedCoupon() });
          this.analytics.flush(true);                    // a página vai sair para o gateway
          window.location.href = res.checkoutUrl;
        },
        error: (err) => {
          this.notify.error(err.error?.message ?? 'Não foi possível iniciar o pagamento. Tente novamente.');
          this.checkingOut = null;
        },
      });
  }

  // ── Cupom de desconto ─────────────────────────────────────────────────────────

  applyCoupon(): void {
    const code = this.couponInput().trim().toUpperCase();
    if (!code || this.validatingCoupon()) return;
    this.validatingCoupon.set(true);
    this.couponError.set('');

    this.plansService.validateCoupon(code)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (preview) => {
          if (preview.type !== 'DISCOUNT') {
            this.redeemBenefit(preview.code);
            return;
          }
          this.validatingCoupon.set(false);
          if (this.hasActiveSubscription) {
            this.couponError.set('Este cupom é de desconto e vale ao assinar um plano.');
            return;
          }
          this.appliedCoupon.set(preview);
          this.couponInput.set(preview.code);
          this.notify.success(`Cupom ${preview.code} aplicado: ${preview.discountPct}% de desconto.`);
        },
        error: (err) => {
          this.appliedCoupon.set(null);
          this.couponError.set(err.error?.message ?? 'Cupom inválido.');
          this.validatingCoupon.set(false);
        },
      });
  }

  /** Cupom de benefício direto (moedas/Premium/corações/simulado grátis): resgata na hora. */
  private redeemBenefit(code: string): void {
    this.plansService.redeemCoupon(code)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.validatingCoupon.set(false);
          this.couponInput.set('');
          this.notify.success(`🎟️ Cupom ${res.code}: ${res.message}`);
          this.userService.loadProfile().subscribe(profile => {   // saldo/plano atualizam no header
            if (res.type === 'PREMIUM_DAYS') {
              this.profilePlanLoaded = true;
              this.currentPlan = (profile.plan ?? 'free').toLowerCase();
              this.refreshSubscription();
            }
          });
        },
        error: (err) => {
          this.couponError.set(err.error?.message ?? 'Não foi possível resgatar o cupom.');
          this.validatingCoupon.set(false);
        },
      });
  }

  removeCoupon(): void {
    this.appliedCoupon.set(null);
    this.couponInput.set('');
    this.couponError.set('');
  }

  /** True quando há cupom aplicado e o plano é pago (desconto não vale para o gratuito). */
  hasDiscount(plan: Plan): boolean {
    return !!this.appliedCoupon() && this.isPremium(plan) && plan.price > 0;
  }

  /** Preço mensal com o desconto do cupom aplicado (mesma base do formatPrice). */
  discountedPrice(plan: Plan): string {
    const pct = this.appliedCoupon()?.discountPct ?? 0;
    const total = plan.price * (1 - pct / 100);
    const monthly = plan.billingCycle === 'ANNUAL' ? total / 12 : total;
    return `R$ ${monthly.toFixed(2).replace('.', ',')}/mês`;
  }

  isCurrent(plan: Plan): boolean {
    return plan.id === this.currentPlan;
  }

  isPremium(plan: Plan): boolean {
    return plan.id !== 'free';
  }

  formatPrice(plan: Plan): string {
    if (plan.price === 0) return 'Grátis';
    const monthly = plan.billingCycle === 'ANNUAL'
      ? (plan.price / 12).toFixed(2).replace('.', ',')
      : plan.price.toFixed(2).replace('.', ',');
    return `R$ ${monthly}/mês`;
  }

  annualTotal(plan: Plan): string {
    return `R$ ${plan.price.toFixed(2).replace('.', ',')} por ano`;
  }
}
