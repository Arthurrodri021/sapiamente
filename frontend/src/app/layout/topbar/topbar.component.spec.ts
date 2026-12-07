import { TestBed } from '@angular/core/testing';
import { ApplicationRef, signal, WritableSignal } from '@angular/core';
import { of } from 'rxjs';
import { TopbarComponent } from './topbar.component';
import { AuthService } from '../../core/services/auth.service';
import { UserService } from '../../core/services/user.service';
import { UserProfile } from '../../core/models/user.model';
import { UserSummary } from '../../core/models/auth.model';

function makeProfile(overrides: Partial<UserProfile> = {}): UserProfile {
  return {
    id: 'u1',
    name: 'Ana Silva',
    email: 'ana@example.com',
    roles: ['STUDENT'],
    plan: 'free',
    level: 3,
    xp: 500,
    streakDays: 2,
    emailVerified: true,
    coins: 80,
    lives: 4,
    livesMax: 5,
    xpToNextLevel: 40,
    levelThreshold: 100,
    ...overrides,
  };
}

/** Flusha os effects pendentes (zoneless): TestBed.tick() quando disponível. */
function flushEffects(): void {
  const tb = TestBed as unknown as { tick?: () => void };
  if (typeof tb.tick === 'function') {
    tb.tick();
  } else {
    TestBed.inject(ApplicationRef).tick();
  }
}

describe('TopbarComponent (lógica de classe)', () => {
  let profileSig: WritableSignal<UserProfile | null>;
  let currentUserSig: WritableSignal<UserSummary | null>;
  let userMock: { currentProfile: WritableSignal<UserProfile | null>; loadProfile: ReturnType<typeof vi.fn> };
  let authMock: {
    isAuthenticated: ReturnType<typeof vi.fn>;
    currentUser: WritableSignal<UserSummary | null>;
    logout: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    // rAF síncrono: entrega um timestamp já além da duração da animação (900ms),
    // fazendo a animação saltar direto para o estado final.
    vi.stubGlobal('requestAnimationFrame', (cb: FrameRequestCallback) => {
      cb(performance.now() + 2000);
      return 1;
    });
    vi.stubGlobal('cancelAnimationFrame', vi.fn());

    profileSig = signal<UserProfile | null>(null);
    currentUserSig = signal<UserSummary | null>(null);
    userMock = { currentProfile: profileSig, loadProfile: vi.fn(() => of(makeProfile())) };
    authMock = { isAuthenticated: vi.fn(() => true), currentUser: currentUserSig, logout: vi.fn() };

    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: authMock },
        { provide: UserService, useValue: userMock },
      ],
    });
  });

  afterEach(() => vi.unstubAllGlobals());

  function createComponent(): TopbarComponent {
    const comp = TestBed.runInInjectionContext(() => new TopbarComponent());
    flushEffects(); // roda o effect inicial (perfil nulo)
    return comp;
  }

  describe('getters sem perfil carregado', () => {
    it('usa valores padrão seguros', () => {
      const comp = createComponent();
      expect(comp.level).toBe(1);
      expect(comp.levelName).toBe('Bronze');
      expect(comp.nextLevelName).toBe('Prata');
      // Sem perfil, a curva de fallback assume nível 1 (degrau de 800 XP)
      expect(comp.xpMax).toBe(800);
      expect(comp.lives).toBe(0);
      expect(comp.livesMax).toBe(5);
      expect(comp.userName).toBe('Estudante');
      expect(comp.userInitial).toBe('E');
    });

    it('usa o nome do currentUser do AuthService como fallback', () => {
      currentUserSig.set({ id: 'u1', name: 'beto', email: 'b@b.com', roles: ['STUDENT'], plan: 'FREE' });
      const comp = createComponent();
      expect(comp.userName).toBe('beto');
      expect(comp.userInitial).toBe('B');
    });
  });

  describe('getters com perfil', () => {
    it('mapeia nível para nome e calcula o próximo nível', () => {
      const comp = createComponent();
      profileSig.set(makeProfile({ level: 3 }));
      expect(comp.levelName).toBe('Ouro');
      expect(comp.nextLevelName).toBe('Platina');
    });

    it('satura no nível Lendário', () => {
      const comp = createComponent();
      profileSig.set(makeProfile({ level: 6 }));
      expect(comp.levelName).toBe('Lendário');
      expect(comp.nextLevelName).toBe('Lendário');

      profileSig.set(makeProfile({ level: 99 }));
      expect(comp.levelName).toBe('Lendário');
    });

    it('expõe xpMax, lives e livesMax do perfil', () => {
      const comp = createComponent();
      profileSig.set(makeProfile({ levelThreshold: 250, lives: 2, livesMax: 7 }));
      expect(comp.xpMax).toBe(250);
      expect(comp.lives).toBe(2);
      expect(comp.livesMax).toBe(7);
    });
  });

  describe('ngOnInit', () => {
    it('carrega o perfil quando autenticado e sem perfil em memória', () => {
      const comp = createComponent();
      comp.ngOnInit();
      expect(userMock.loadProfile).toHaveBeenCalledTimes(1);
    });

    it('não recarrega quando o perfil já está em memória', () => {
      profileSig.set(makeProfile());
      const comp = createComponent();
      comp.ngOnInit();
      expect(userMock.loadProfile).not.toHaveBeenCalled();
    });

    it('não carrega quando não autenticado', () => {
      authMock.isAuthenticated.mockReturnValue(false);
      const comp = createComponent();
      comp.ngOnInit();
      expect(userMock.loadProfile).not.toHaveBeenCalled();
    });
  });

  describe('animação de XP/moedas (rAF mockado)', () => {
    it('anima até os valores finais quando o perfil chega', () => {
      const comp = createComponent();
      expect(comp.displayTotalXp()).toBe(0);

      profileSig.set(makeProfile({ xp: 500, coins: 80, levelThreshold: 100, xpToNextLevel: 40 }));
      flushEffects(); // dispara o effect que inicia a animação

      expect(comp.displayTotalXp()).toBe(500);
      expect(comp.displayXpInLevel()).toBe(60);     // 100 - 40
      expect(comp.displayPercent()).toBeCloseTo(60); // 60/100
      expect(comp.displayCoins()).toBe(80);
    });

    it('atualiza barra sem animar quando XP e moedas não mudaram', () => {
      const comp = createComponent();
      profileSig.set(makeProfile({ xp: 500, coins: 80, levelThreshold: 100, xpToNextLevel: 40 }));
      flushEffects();

      // mesmo XP/moedas, mas degrau de nível diferente → atalho sem rAF
      profileSig.set(makeProfile({ xp: 500, coins: 80, levelThreshold: 200, xpToNextLevel: 50 }));
      flushEffects();

      expect(comp.displayTotalXp()).toBe(500);
      expect(comp.displayXpInLevel()).toBe(150);     // 200 - 50
      expect(comp.displayPercent()).toBeCloseTo(75); // 150/200
    });

    it('no nível máximo (threshold 0) a barra vai a 100%', () => {
      const comp = createComponent();
      profileSig.set(makeProfile({ xp: 999, coins: 10, levelThreshold: 0, xpToNextLevel: 0 }));
      flushEffects();

      expect(comp.displayPercent()).toBeCloseTo(100);
      expect(comp.displayXpInLevel()).toBe(0);
    });
  });

  it('logout delega para o AuthService', () => {
    const comp = createComponent();
    comp.logout();
    expect(authMock.logout).toHaveBeenCalledTimes(1);
  });
});
