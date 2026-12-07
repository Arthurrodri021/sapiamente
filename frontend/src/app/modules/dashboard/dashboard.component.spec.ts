import { TestBed } from '@angular/core/testing';
import { signal, WritableSignal } from '@angular/core';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { DashboardComponent } from './dashboard.component';
import { DashboardData, TrailNode } from './dashboard.model';
import { NotificationService } from '../../core/services/notification.service';
import { RoletaService } from '../roleta/roleta.service';
import { UserService } from '../../core/services/user.service';
import { TrilhaItem } from '../roleta/roleta.model';
import { UserSummary } from '../../core/models/auth.model';

function makeTrail(states: TrailNode['state'][]): TrailNode[] {
  return states.map((state, i) => ({
    code: `node-${i + 1}`,
    label: `Etapa ${i + 1}`,
    emoji: '📘',
    position: i + 1,
    unlockXp: i * 100,
    state,
  }));
}

function makeData(trail: TrailNode[] = [], overrides: Partial<DashboardData['user']> = {}): DashboardData {
  return {
    user: {
      name: 'Ana Maria', plan: 'FREE', level: 2, xp: 300, streakDays: 3,
      coins: 50, lives: 5, livesMax: 5, xpToNextLevel: 100, levelThreshold: 200,
      longestStreak: 9,
      ...overrides,
    },
    summary: { completedAttempts: 4, averageAccuracy: 70, averageTimePerQuestionSeconds: 80 },
    weakSubjects: [],
    strongSubject: 'Matemática',
    recentAttempts: [],
    achievements: [],
    trail,
    performanceHistory: [],
    performanceTrend: 'STABLE',
    sectionId: '',
  };
}

function makeTrilha(overrides: Partial<TrilhaItem> = {}): TrilhaItem {
  return {
    id: 'matematica',
    name: 'Matemática',
    description: '',
    emoji: '📐',
    questionCount: 20,
    progressPercent: 60,
    requiredLevel: 1,
    locked: false,
    hasActiveSession: true,
    area: 'EXATAS',
    examTypes: ['ENEM'],
    easyCount: 5,
    mediumCount: 10,
    hardCount: 5,
    ...overrides,
  };
}

describe('DashboardComponent (Início — lógica de classe)', () => {
  let notifyMock: { error: ReturnType<typeof vi.fn>; success: ReturnType<typeof vi.fn> };
  let currentUser: WritableSignal<UserSummary | null>;
  let trilhas$: Observable<TrilhaItem[]>;

  function createComponent(dash$: Observable<DashboardData> = of(makeData())): DashboardComponent {
    notifyMock = { error: vi.fn(), success: vi.fn() };
    currentUser = signal<UserSummary | null>(null);
    TestBed.configureTestingModule({
      providers: [
        { provide: NotificationService, useValue: notifyMock },
        { provide: RoletaService, useValue: { getTrilhas: vi.fn(() => trilhas$) } },
        { provide: UserService, useValue: { getSections: vi.fn(() => of([])), setSection: vi.fn(() => of({})) } },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({}) } } },
        { provide: Router, useValue: { navigate: vi.fn() } },
      ],
    });
    const dashServiceMock = { getDashboard: vi.fn(() => dash$) };
    const authMock = { currentUser };
    return TestBed.runInInjectionContext(
      () => new DashboardComponent(dashServiceMock as never, authMock as never)
    );
  }

  beforeEach(() => {
    trilhas$ = of([]);
  });

  describe('ngOnInit', () => {
    it('carrega o dashboard e mapeia a jornada para o componente de trilha', () => {
      const comp = createComponent(of(makeData(makeTrail(['DONE', 'CURRENT', 'LOCKED']))));
      comp.ngOnInit();

      expect(comp.data()?.user.name).toBe('Ana Maria');
      // Jornada = trilhas jogáveis (label/emoji/unlockXp/trilhaId); estado é derivado do XP no componente.
      expect(comp.journey()).toEqual([
        { label: 'Etapa 1', emoji: '📘', unlockXp: 0, trilhaId: 'node-1' },
        { label: 'Etapa 2', emoji: '📘', unlockXp: 100, trilhaId: 'node-2' },
        { label: 'Etapa 3', emoji: '📘', unlockXp: 200, trilhaId: 'node-3' },
      ]);
      expect(comp.trailXp()).toBe(300);
    });

    it('notifica erro quando o dashboard falha', () => {
      const comp = createComponent(throwError(() => new Error('falhou')));
      comp.ngOnInit();
      expect(comp.data()).toBeNull();
      expect(notifyMock.error).toHaveBeenCalledTimes(1);
    });
  });

  describe('continuar trilha (resume via Roleta)', () => {
    it('usa a trilha com sessão ativa e calcula questões restantes', () => {
      trilhas$ = of([
        makeTrilha({ id: 'fisica', name: 'Física', hasActiveSession: false, progressPercent: 0 }),
        makeTrilha({ id: 'matematica', name: 'Matemática', hasActiveSession: true, progressPercent: 60, questionCount: 20 }),
      ]);
      const comp = createComponent();
      comp.ngOnInit();

      expect(comp.resume()).toEqual({ trilhaId: 'matematica', name: 'Matemática', remaining: 8, progress: 60 });
      expect(comp.showEmptyResume).toBe(false);
    });

    it('sem sessão ativa, cai para uma trilha em progresso (0 < % < 100)', () => {
      trilhas$ = of([
        makeTrilha({ id: 'quimica', name: 'Química', hasActiveSession: false, progressPercent: 25, questionCount: 8 }),
      ]);
      const comp = createComponent();
      comp.ngOnInit();

      expect(comp.resume()?.trilhaId).toBe('quimica');
      expect(comp.resume()?.remaining).toBe(6);
    });

    it('trilhas bloqueadas são ignoradas', () => {
      trilhas$ = of([makeTrilha({ locked: true })]);
      const comp = createComponent();
      comp.ngOnInit();
      expect(comp.resume()).toBeNull();
      expect(comp.showEmptyResume).toBe(true);
    });

    it('sem nenhuma trilha em andamento mostra o estado vazio (sem progresso falso)', () => {
      trilhas$ = of([makeTrilha({ hasActiveSession: false, progressPercent: 0 })]);
      const comp = createComponent();
      comp.ngOnInit();
      expect(comp.resume()).toBeNull();
      expect(comp.showEmptyResume).toBe(true);
    });

    it('erro ao buscar trilhas também leva ao estado vazio', () => {
      trilhas$ = throwError(() => new Error('falhou'));
      const comp = createComponent();
      comp.ngOnInit();
      expect(comp.resume()).toBeNull();
      expect(comp.showEmptyResume).toBe(true);
    });
  });

  describe('hero', () => {
    it('firstName extrai o primeiro nome com fallback', () => {
      const comp = createComponent();
      expect(comp.firstName('Ana Maria Silva')).toBe('Ana');
      expect(comp.firstName('')).toBe('Estudante');
    });

    it('greetSub incentiva com o próximo nível e trata o nível máximo', () => {
      const comp = createComponent();
      expect(comp.greetSub(makeData([], { xpToNextLevel: 100, level: 2 })))
        .toBe('Faltam 100 XP para o Nível 3 — bora lá!');
      expect(comp.greetSub(makeData([], { xpToNextLevel: 0 })))
        .toBe('Nível máximo alcançado — mantenha a ofensiva!');
    });

    it('streakRecord nunca é menor que a ofensiva atual', () => {
      const comp = createComponent();
      expect(comp.streakRecord(makeData([], { streakDays: 3, longestStreak: 9 }))).toBe(9);
      expect(comp.streakRecord(makeData([], { streakDays: 12, longestStreak: 9 }))).toBe(12);
      expect(comp.streakRecord(makeData([], { streakDays: 2, longestStreak: undefined }))).toBe(2);
    });
  });

  describe('isFreePlan (usa o plano RESOLVIDO do payload, não o auth hardcoded)', () => {
    // createComponent configura o TestBed (uma vez por teste) — 1 caso por it.
    const load = (plan: string): DashboardComponent => {
      const comp = createComponent(of(makeData([], { plan })));
      comp.ngOnInit();
      return comp;
    };

    it('true sem dashboard carregado', () => {
      expect(createComponent().isFreePlan).toBe(true);
    });
    it('true para plano free', () => {
      expect(load('free').isFreePlan).toBe(true);
    });
    it('false para premium mensal', () => {
      expect(load('premium-monthly').isFreePlan).toBe(false);
    });
    it('false para premium anual', () => {
      expect(load('premium-annual').isFreePlan).toBe(false);
    });
    it('robusto a maiúsculas (FREE)', () => {
      expect(load('FREE').isFreePlan).toBe(true);
    });
  });
});
