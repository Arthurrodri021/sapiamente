import { Component, OnDestroy, OnInit, effect, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter } from 'rxjs';
import { AuthService } from '../../core/services/auth.service';
import { UserService } from '../../core/services/user.service';
import { RewardService } from '../../core/services/reward.service';
import { AnimatedEmojiComponent } from '../../shared/components/animated-emoji/animated-emoji.component';
import { LottieIconComponent } from '../../shared/components/lottie-icon/lottie-icon.component';
import { levelProgress } from '../../core/utils/level.util';

interface NavItem {
  label: string;
  route: string;
}

const LEVEL_NAMES = [
  '', 'Bronze', 'Prata', 'Ouro', 'Platina', 'Diamante', 'Lendário'
];

const XP_ANIM_MS = 900;

@Component({
  selector: 'app-topbar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, LottieIconComponent, AnimatedEmojiComponent],
  templateUrl: './topbar.component.html',
  styleUrl: './topbar.component.scss',
})
export class TopbarComponent implements OnInit, OnDestroy {
  auth = inject(AuthService);
  userService = inject(UserService);
  rewards = inject(RewardService);

  // Loja/Planos é acessada pelo chip de moedas; Perfil pelo avatar (Handoff §2)
  private readonly loggedNavItems: NavItem[] = [
    { label: 'Início',    route: '/dashboard' },
    { label: 'Trilha',    route: '/trilha'    },
    { label: 'Simulados', route: '/simulados'  },
    { label: 'Desafios',  route: '/desafios'   },
    { label: 'Ranking',   route: '/ranking'    },
    { label: 'Blog',      route: '/blog'       },
    { label: 'Perfil',    route: '/perfil'     },
  ];

  // Login tardio: visitante navega só pelas páginas abertas (Início/Perfil exigem conta).
  private readonly guestNavItems: NavItem[] = [
    { label: 'Trilha',    route: '/trilha'    },
    { label: 'Simulados', route: '/simulados'  },
    { label: 'Desafios',  route: '/desafios'   },
    { label: 'Ranking',   route: '/ranking'    },
    { label: 'Blog',      route: '/blog'       },
    { label: 'Planos',    route: '/planos'     },
  ];

  /** Logado? Controla a nav, os chips de status e o cluster do usuário × botões de entrar. */
  get isLoggedIn(): boolean {
    return this.auth.isAuthenticated();
  }

  get navItems(): NavItem[] {
    return this.isLoggedIn ? this.loggedNavItems : this.guestNavItems;
  }

  /** Logo leva ao Início quando logado; à landing quando visitante. */
  get logoRoute(): string {
    return this.isLoggedIn ? '/dashboard' : '/';
  }

  // Menu mobile (dropdown do botão hamburguer, visível quando a nav em pílula some)
  menuOpen = signal(false);
  // Menu do usuário (dropdown do avatar): Perfil · Fale Conosco · Sair
  userMenuOpen = signal(false);

  // Valores exibidos — animados via rAF sempre que o perfil muda (XP em tempo real)
  displayTotalXp = signal(0);
  displayXpInLevel = signal(0);
  displayPercent = signal(0);
  displayCoins = signal(0);

  private animFrame?: number;

  constructor() {
    // Fecha os menus ao navegar (inclui voltar/avançar do navegador, não só o clique no item).
    inject(Router).events
      .pipe(filter(e => e instanceof NavigationEnd), takeUntilDestroyed())
      .subscribe(() => {
        this.menuOpen.set(false);
        this.userMenuOpen.set(false);
      });

    effect(() => {
      const p = this.userService.currentProfile();
      const total = p?.xp ?? 0;
      const prog = levelProgress(total, p?.levelThreshold, p?.xpToNextLevel);
      this.animateTo(total, prog.xpInLevel, p ? prog.percent : 0, p?.coins ?? 0);
    });
  }

  ngOnInit(): void {
    if (this.auth.isAuthenticated() && !this.userService.currentProfile()) {
      this.userService.loadProfile().subscribe();
    }
  }

  ngOnDestroy(): void {
    if (this.animFrame) cancelAnimationFrame(this.animFrame);
  }

  private animateTo(total: number, inLevel: number, pct: number, coins: number): void {
    if (this.animFrame) cancelAnimationFrame(this.animFrame);

    const sTotal = this.displayTotalXp();
    const sIn = this.displayXpInLevel();
    const sPct = this.displayPercent();
    const sCoins = this.displayCoins();

    if (sTotal === total && sCoins === coins) {
      this.displayXpInLevel.set(inLevel);
      this.displayPercent.set(pct);
      return;
    }

    const start = performance.now();
    const ease = (t: number) => 1 - Math.pow(1 - t, 3);

    const step = (now: number) => {
      const k = Math.min(1, (now - start) / XP_ANIM_MS);
      const e = ease(k);
      this.displayTotalXp.set(Math.round(sTotal + (total - sTotal) * e));
      this.displayXpInLevel.set(Math.round(sIn + (inLevel - sIn) * e));
      this.displayPercent.set(sPct + (pct - sPct) * e);
      this.displayCoins.set(Math.round(sCoins + (coins - sCoins) * e));
      if (k < 1) {
        this.animFrame = requestAnimationFrame(step);
      }
    };
    this.animFrame = requestAnimationFrame(step);
  }

  get profile() {
    return this.userService.currentProfile();
  }

  get avatarUrl(): string | null {
    return this.userService.avatarUrl();
  }

  /** XP necessário para subir do nível atual para o próximo (0 no nível máximo). */
  get xpMax(): number {
    const p = this.profile;
    return levelProgress(p?.xp ?? 0, p?.levelThreshold, p?.xpToNextLevel).levelThreshold;
  }

  get lives(): number {
    return this.profile?.lives ?? 0;
  }

  get livesMax(): number {
    return this.profile?.livesMax ?? 5;
  }

  get level(): number {
    return this.profile?.level ?? 1;
  }

  get levelName(): string {
    return LEVEL_NAMES[Math.min(this.level, LEVEL_NAMES.length - 1)] ?? 'Bronze';
  }

  get nextLevelName(): string {
    const next = Math.min(this.level + 1, LEVEL_NAMES.length - 1);
    return LEVEL_NAMES[next] ?? 'Lendário';
  }

  get userName(): string {
    return this.profile?.name ?? this.auth.currentUser()?.name ?? 'Estudante';
  }

  get userInitial(): string {
    return this.userName.charAt(0).toUpperCase();
  }

  toggleMenu(): void {
    this.userMenuOpen.set(false);
    this.menuOpen.update((v) => !v);
  }

  closeMenu(): void {
    this.menuOpen.set(false);
  }

  toggleUserMenu(): void {
    this.menuOpen.set(false);
    this.userMenuOpen.update((v) => !v);
  }

  closeUserMenu(): void {
    this.userMenuOpen.set(false);
  }

  logout(): void {
    this.closeMenu();
    this.closeUserMenu();
    this.auth.logout();
  }
}
