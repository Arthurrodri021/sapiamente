import { signal, WritableSignal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormBuilder } from '@angular/forms';
import { NEVER, of, throwError } from 'rxjs';
import { PerfilComponent } from './perfil.component';
import { UserService } from '../../core/services/user.service';
import { AuthService } from '../../core/services/auth.service';
import { NotificationService } from '../../core/services/notification.service';
import { DashboardService } from '../dashboard/dashboard.service';
import { AvatarCollection, DEFAULT_PREFERENCES, UserProfile } from '../../core/models/user.model';
import { DashboardData, PerformancePoint } from '../dashboard/dashboard.model';
import { RoletaService } from '../roleta/roleta.service';
import { PushNotificationService } from '../../core/services/push-notification.service';

const DAY_MS = 86_400_000;

function makeProfile(overrides: Partial<UserProfile> = {}): UserProfile {
  return {
    id: 'u1',
    name: 'Ana Silva',
    email: 'ana@example.com',
    roles: ['STUDENT'],
    plan: 'free',
    level: 2,
    xp: 350,
    streakDays: 4,
    emailVerified: true,
    coins: 120,
    lives: 3,
    livesMax: 5,
    xpToNextLevel: 30,
    levelThreshold: 100,
    ...overrides,
  };
}

function makeDash(): DashboardData {
  return {
    user: {
      name: 'Ana', plan: 'FREE', level: 2, xp: 350, streakDays: 4,
      coins: 120, lives: 3, livesMax: 5, xpToNextLevel: 30, levelThreshold: 100,
    },
    summary: { completedAttempts: 1, averageAccuracy: 60, averageTimePerQuestionSeconds: 90 },
    weakSubjects: [],
    strongSubject: '',
    recentAttempts: [],
    achievements: [
      { code: 'a1', name: 'Primeira prova', icon: '🏅', xpReward: 10, unlocked: true,
        description: 'Concluiu a primeira prova', unlockedAt: '2026-06-15T12:00:00Z' },
      { code: 'a2', name: 'Maratona', icon: '🏆', xpReward: 50, unlocked: false,
        description: 'Faça 5 simulados', unlockedAt: null },
    ],
    trail: [],
    performanceHistory: [],
    performanceTrend: 'STABLE',
    sectionId: '',
  };
}

/** Cria um ponto de desempenho com idade em dias (relativa a agora). */
function pointAgedDays(ageDays: number, percentage = 60): PerformancePoint {
  return {
    attemptId: `at-${ageDays}-${percentage}`,
    examTitle: 'Simulado',
    percentage,
    finishedAt: new Date(Date.now() - ageDays * DAY_MS).toISOString(),
  };
}

const AVATAR_COLLECTION: AvatarCollection = {
  items: [
    { id: 'sapo', label: 'Sapo', category: 'STARTER', season: null, seasonLabel: null, inSeason: false,
      unlocked: true, unlockedAt: null, howToUnlock: null },
    { id: 'coruja', label: 'Coruja', category: 'STARTER', season: null, seasonLabel: null, inSeason: false,
      unlocked: true, unlockedAt: null, howToUnlock: null },
    { id: 'panda', label: 'Panda', category: 'ANIMAL', season: null, seasonLabel: null, inSeason: false,
      unlocked: false, unlockedAt: null, howToUnlock: 'Ganhe no prêmio diário de quarta-feira' },
    { id: 'rena-natal', label: 'Rena', category: 'SEASONAL', season: 'NATAL', seasonLabel: 'Natal', inSeason: false,
      unlocked: false, unlockedAt: null, howToUnlock: 'Natal · volta em dezembro' },
  ],
  unlockedCount: 2, totalCount: 4, currentSeason: null, currentSeasonLabel: null,
};

describe('PerfilComponent (lógica de classe)', () => {
  let userMock: {
    getProfile: ReturnType<typeof vi.fn>;
    updateProfile: ReturnType<typeof vi.fn>;
    requestEmailChange: ReturnType<typeof vi.fn>;
    getPreferences: ReturnType<typeof vi.fn>;
    savePreferences: ReturnType<typeof vi.fn>;
    changePassword: ReturnType<typeof vi.fn>;
    uploadAvatar: ReturnType<typeof vi.fn>;
    uploadTemplateAvatar: ReturnType<typeof vi.fn>;
    getAvatarCollection: ReturnType<typeof vi.fn>;
    avatarUrl: ReturnType<typeof vi.fn>;
    deleteAccount: ReturnType<typeof vi.fn>;
  };
  let dashMock: {
    getDashboard: ReturnType<typeof vi.fn>;
    getPerformanceHistory: ReturnType<typeof vi.fn>;
  };
  let roletaMock: { getTrilhas: ReturnType<typeof vi.fn> };
  let authMock: { logout: ReturnType<typeof vi.fn>; replaceTokens: ReturnType<typeof vi.fn> };
  let pushMock: {
    supported: WritableSignal<boolean>;
    permission: WritableSignal<string>;
    subscribed: WritableSignal<boolean>;
    busy: WritableSignal<boolean>;
    init: ReturnType<typeof vi.fn>;
    enable: ReturnType<typeof vi.fn>;
    disable: ReturnType<typeof vi.fn>;
  };
  let notifyMock: {
    success: ReturnType<typeof vi.fn>;
    error: ReturnType<typeof vi.fn>;
    info: ReturnType<typeof vi.fn>;
  };

  function createComponent(): PerfilComponent {
    return TestBed.runInInjectionContext(
      () => new PerfilComponent(userMock as never as UserService, TestBed.inject(FormBuilder))
    );
  }

  beforeEach(() => {
    userMock = {
      getProfile: vi.fn(() => of(makeProfile())),
      updateProfile: vi.fn(() => of(makeProfile({ name: 'Novo Nome' }))),
      requestEmailChange: vi.fn(() => of({ message: 'ok' })),
      getPreferences: vi.fn(() => of({ ...DEFAULT_PREFERENCES })),
      savePreferences: vi.fn((p: unknown) => of(p)),
      changePassword: vi.fn(() => of({ message: 'ok' })),
      uploadAvatar: vi.fn(() => of({ message: 'ok' })),
      uploadTemplateAvatar: vi.fn(() => of({ message: 'ok' })),
      getAvatarCollection: vi.fn(() => of(AVATAR_COLLECTION)),
      avatarUrl: vi.fn(() => null),
      deleteAccount: vi.fn(() => of(undefined)),
    };
    dashMock = {
      getDashboard: vi.fn(() => of(makeDash())),
      getPerformanceHistory: vi.fn(() => of({ points: [], averagePercentage: 0, trend: 'STABLE' })),
    };
    roletaMock = { getTrilhas: vi.fn(() => of([])) };
    authMock = { logout: vi.fn(), replaceTokens: vi.fn() };
    notifyMock = { success: vi.fn(), error: vi.fn(), info: vi.fn() };
    pushMock = {
      supported: signal(true),
      permission: signal('default'),
      subscribed: signal(false),
      busy: signal(false),
      init: vi.fn(() => Promise.resolve()),
      enable: vi.fn(() => Promise.resolve('subscribed')),
      disable: vi.fn(() => Promise.resolve()),
    };
    TestBed.configureTestingModule({
      providers: [
        { provide: PushNotificationService, useValue: pushMock },
        { provide: NotificationService, useValue: notifyMock },
        { provide: DashboardService, useValue: dashMock },
        { provide: RoletaService, useValue: roletaMock },
        { provide: AuthService, useValue: authMock },
      ],
    });
  });

  describe('changePassword', () => {
    it('guarda o par novo de tokens devolvido pelo servidor (as outras sessões foram encerradas)', () => {
      userMock.changePassword.mockReturnValue(of({ message: 'ok', accessToken: 'a2', refreshToken: 'r2' }));
      const comp = createComponent();
      comp.passwordForm.patchValue({ currentPassword: 'Senha-atual1', newPassword: 'Nova-senha1', confirmNewPassword: 'Nova-senha1' });

      comp.changePassword();

      expect(authMock.replaceTokens).toHaveBeenCalledWith('a2', 'r2');
      expect(notifyMock.success).toHaveBeenCalled();
    });

    it('resposta sem tokens (backend antigo) não troca nada', () => {
      const comp = createComponent();
      comp.passwordForm.patchValue({ currentPassword: 'Senha-atual1', newPassword: 'Nova-senha1', confirmNewPassword: 'Nova-senha1' });

      comp.changePassword();

      expect(authMock.replaceTokens).not.toHaveBeenCalled();
    });
  });

  describe('emailMatchValidator (via emailChangeForm)', () => {
    it('marca emailMismatch quando os e-mails diferem', () => {
      const comp = createComponent();
      comp.emailChangeForm.patchValue({
        newEmail: 'a@example.com',
        confirmNewEmail: 'b@example.com',
        currentPassword: 'senha',
      });
      expect(comp.emailChangeForm.errors).toEqual({ emailMismatch: true });
      expect(comp.emailChangeForm.invalid).toBe(true);
    });

    it('não marca erro quando os e-mails são iguais', () => {
      const comp = createComponent();
      comp.emailChangeForm.patchValue({
        newEmail: 'a@example.com',
        confirmNewEmail: 'a@example.com',
        currentPassword: 'senha',
      });
      expect(comp.emailChangeForm.errors).toBeNull();
      expect(comp.emailChangeForm.valid).toBe(true);
    });

    it('não marca mismatch enquanto a confirmação está vazia', () => {
      const comp = createComponent();
      comp.emailChangeForm.patchValue({ newEmail: 'a@example.com', confirmNewEmail: '' });
      expect(comp.emailChangeForm.errors).toBeNull();
    });

    it('exige e-mail com formato válido nos dois campos', () => {
      const comp = createComponent();
      comp.emailChangeForm.patchValue({
        newEmail: 'nao-e-email',
        confirmNewEmail: 'nao-e-email',
        currentPassword: 'senha',
      });
      expect(comp.emailChangeForm.get('newEmail')?.hasError('email')).toBe(true);
      expect(comp.emailChangeForm.invalid).toBe(true);
    });
  });

  describe('enabledPeriods', () => {
    it('habilita apenas períodos que contêm dados exclusivos', () => {
      const comp = createComponent();
      comp.allHistory.set({
        points: [pointAgedDays(2), pointAgedDays(20)],
        averagePercentage: 60,
        trend: 'STABLE',
      });

      const enabled = comp.enabledPeriods();
      expect(enabled[7]).toBe(true);    // ponto de 2 dias
      expect(enabled[15]).toBe(false);  // nada entre 7 e 15 dias
      expect(enabled[30]).toBe(true);   // ponto de 20 dias
      expect(enabled[60]).toBe(false);
      expect(enabled[90]).toBe(false);
    });

    it('desabilita tudo sem histórico', () => {
      const comp = createComponent();
      const enabled = comp.enabledPeriods();
      expect(Object.values(enabled).every(v => v === false)).toBe(true);
    });
  });

  describe('filteredPoints', () => {
    it('filtra pelos dias do período selecionado', () => {
      const comp = createComponent();
      comp.allHistory.set({
        points: [pointAgedDays(2), pointAgedDays(10), pointAgedDays(40)],
        averagePercentage: 60,
        trend: 'STABLE',
      });

      comp.selectedPeriod.set(7);
      expect(comp.filteredPoints().length).toBe(1);

      comp.selectedPeriod.set(15);
      expect(comp.filteredPoints().length).toBe(2);

      comp.selectedPeriod.set(60);
      expect(comp.filteredPoints().length).toBe(3);
    });
  });

  describe('filteredTrend', () => {
    it('retorna STABLE com menos de 4 pontos', () => {
      const comp = createComponent();
      comp.allHistory.set({
        points: [pointAgedDays(1, 10), pointAgedDays(2, 90), pointAgedDays(3, 90)],
        averagePercentage: 60,
        trend: 'IMPROVING',
      });
      comp.selectedPeriod.set(7);
      expect(comp.filteredTrend()).toBe('STABLE');
    });

    it('detecta IMPROVING quando a segunda metade sobe mais de 5 pontos', () => {
      const comp = createComponent();
      comp.allHistory.set({
        points: [pointAgedDays(6, 50), pointAgedDays(5, 50), pointAgedDays(2, 70), pointAgedDays(1, 70)],
        averagePercentage: 60,
        trend: 'STABLE',
      });
      comp.selectedPeriod.set(7);
      expect(comp.filteredTrend()).toBe('IMPROVING');
      expect(comp.trendLabel).toBe('↑ Em melhora');
      expect(comp.trendClass).toBe('trend-up');
    });

    it('detecta DECLINING quando a segunda metade cai mais de 5 pontos', () => {
      const comp = createComponent();
      comp.allHistory.set({
        points: [pointAgedDays(6, 80), pointAgedDays(5, 80), pointAgedDays(2, 50), pointAgedDays(1, 50)],
        averagePercentage: 65,
        trend: 'STABLE',
      });
      comp.selectedPeriod.set(7);
      expect(comp.filteredTrend()).toBe('DECLINING');
      expect(comp.trendClass).toBe('trend-down');
    });

    it('retorna STABLE quando a variação fica dentro de ±5 pontos', () => {
      const comp = createComponent();
      comp.allHistory.set({
        points: [pointAgedDays(6, 60), pointAgedDays(5, 62), pointAgedDays(2, 61), pointAgedDays(1, 63)],
        averagePercentage: 61,
        trend: 'STABLE',
      });
      comp.selectedPeriod.set(7);
      expect(comp.filteredTrend()).toBe('STABLE');
    });
  });

  describe('avgPerformance', () => {
    it('retorna 0 sem pontos', () => {
      const comp = createComponent();
      expect(comp.avgPerformance).toBe(0);
    });

    it('calcula a média arredondada para 1 casa decimal', () => {
      const comp = createComponent();
      comp.allHistory.set({
        points: [pointAgedDays(1, 50), pointAgedDays(2, 61)],
        averagePercentage: 0,
        trend: 'STABLE',
      });
      comp.selectedPeriod.set(7);
      expect(comp.avgPerformance).toBe(55.5);
    });
  });

  describe('formatDate', () => {
    it('retorna travessão para valor nulo', () => {
      const comp = createComponent();
      expect(comp.formatDate(null)).toBe('—');
    });

    it('formata como dd/mm', () => {
      const comp = createComponent();
      expect(comp.formatDate('2026-06-05T12:00:00')).toBe('05/06');
    });
  });

  describe('hero: initials / tierName / XP', () => {
    it('initials usa as duas primeiras palavras do nome', () => {
      const comp = createComponent();
      comp.profile = makeProfile({ name: 'ana silva souza' });
      expect(comp.initials).toBe('AS');
    });

    it('initials com nome único usa só a primeira letra', () => {
      const comp = createComponent();
      comp.profile = makeProfile({ name: 'ana' });
      expect(comp.initials).toBe('A');
    });

    it('initials sem nome cai para "?"', () => {
      const comp = createComponent();
      comp.profile = makeProfile({ name: '' });
      expect(comp.initials).toBe('?');
    });

    it('tierName mapeia o nível e satura no último tier', () => {
      const comp = createComponent();
      comp.profile = makeProfile({ level: 1 });
      expect(comp.tierName).toBe('Bronze');
      comp.profile = makeProfile({ level: 6 });
      expect(comp.tierName).toBe('Lendário');
      comp.profile = makeProfile({ level: 42 });
      expect(comp.tierName).toBe('Lendário');
    });

    it('xpInLevel e xpPercent derivam de levelThreshold e xpToNextLevel', () => {
      const comp = createComponent();
      comp.profile = makeProfile({ levelThreshold: 100, xpToNextLevel: 30 });
      expect(comp.isMaxLevel).toBe(false);
      expect(comp.xpInLevel).toBe(70);
      expect(comp.xpPercent).toBe(70);
    });

    it('nível máximo (threshold 0) retorna 100% de progresso', () => {
      const comp = createComponent();
      comp.profile = makeProfile({ levelThreshold: 0, xpToNextLevel: 0 });
      expect(comp.isMaxLevel).toBe(true);
      expect(comp.xpPercent).toBe(100);
    });

    it('sem perfil carregado, XP zera com segurança', () => {
      const comp = createComponent();
      comp.profile = null;
      expect(comp.xpInLevel).toBe(0);
      expect(comp.xpPercent).toBe(0);
    });
  });

  describe('planLabel / isPremium', () => {
    it('mapeia os códigos de plano para rótulos', () => {
      const comp = createComponent();
      comp.profile = makeProfile({ plan: 'free' });
      expect(comp.planLabel).toBe('Gratuito');
      expect(comp.isPremium).toBe(false);

      comp.profile = makeProfile({ plan: 'premium-monthly' });
      expect(comp.planLabel).toBe('Premium Mensal');
      expect(comp.isPremium).toBe(true);

      comp.profile = makeProfile({ plan: 'premium-annual' });
      expect(comp.planLabel).toBe('Premium Anual');
    });
  });

  describe('ngOnInit', () => {
    it('carrega perfil, preenche o formulário e encerra o loading', () => {
      const comp = createComponent();
      comp.ngOnInit();

      expect(comp.profile?.name).toBe('Ana Silva');
      expect(comp.form.get('name')?.value).toBe('Ana Silva');
      expect(comp.loading()).toBe(false);
      expect(comp.dash()?.achievements.length).toBe(2);
      expect(comp.unlockedAchievements.length).toBe(1);
      expect(comp.totalAchievements).toBe(2);
    });

    it('notifica erro quando o perfil falha e encerra o loading', () => {
      userMock.getProfile.mockReturnValue(throwError(() => new Error('falhou')));
      const comp = createComponent();
      comp.ngOnInit();

      expect(comp.profile).toBeNull();
      expect(comp.loading()).toBe(false);
      expect(notifyMock.error).toHaveBeenCalled();
    });
  });

  describe('setView / histórico de desempenho', () => {
    it('carrega o histórico apenas uma vez e seleciona o primeiro período habilitado', () => {
      dashMock.getPerformanceHistory.mockReturnValue(of({
        points: [pointAgedDays(20)],
        averagePercentage: 60,
        trend: 'STABLE',
      }));
      const comp = createComponent();

      comp.setView('desempenho');
      expect(comp.activeView()).toBe('desempenho');
      expect(comp.historyLoading()).toBe(false);
      expect(comp.allHistory()?.points.length).toBe(1);
      // único ponto tem 20 dias → primeiro período habilitado é 30d
      expect(comp.selectedPeriod()).toBe(30);

      comp.setView('perfil');
      comp.setView('desempenho');
      expect(dashMock.getPerformanceHistory).toHaveBeenCalledTimes(1);
    });

    it('notifica erro quando o histórico falha', () => {
      dashMock.getPerformanceHistory.mockReturnValue(throwError(() => new Error('x')));
      const comp = createComponent();

      comp.setView('desempenho');

      expect(comp.historyLoading()).toBe(false);
      expect(notifyMock.error).toHaveBeenCalled();
    });
  });

  describe('save', () => {
    it('não envia quando o formulário é inválido', () => {
      const comp = createComponent();
      comp.form.patchValue({ name: '' });
      comp.save();
      expect(userMock.updateProfile).not.toHaveBeenCalled();
    });

    it('atualiza o perfil e notifica sucesso', () => {
      const comp = createComponent();
      comp.form.patchValue({ name: 'Novo Nome' });
      comp.save();

      expect(userMock.updateProfile).toHaveBeenCalledWith({ name: 'Novo Nome' });
      expect(comp.profile?.name).toBe('Novo Nome');
      expect(comp.saving).toBe(false);
      expect(notifyMock.success).toHaveBeenCalled();
    });

    it('notifica erro e libera o botão quando falha', () => {
      userMock.updateProfile.mockReturnValue(throwError(() => new Error('x')));
      const comp = createComponent();
      comp.form.patchValue({ name: 'Novo Nome' });
      comp.save();

      expect(comp.saving).toBe(false);
      expect(notifyMock.error).toHaveBeenCalled();
    });
  });

  describe('requestEmailChange', () => {
    function fillValid(comp: PerfilComponent): void {
      comp.emailChangeForm.patchValue({
        newEmail: 'nova@example.com',
        confirmNewEmail: 'nova@example.com',
        currentPassword: 'senha',
      });
    }

    it('não envia com formulário inválido', () => {
      const comp = createComponent();
      comp.requestEmailChange();
      expect(userMock.requestEmailChange).not.toHaveBeenCalled();
    });

    it('envia, fecha o formulário e notifica sucesso', () => {
      const comp = createComponent();
      comp.showEmailChangeForm = true;
      fillValid(comp);

      comp.requestEmailChange();

      expect(userMock.requestEmailChange).toHaveBeenCalledWith({
        newEmail: 'nova@example.com',
        currentPassword: 'senha',
      });
      expect(comp.showEmailChangeForm).toBe(false);
      expect(comp.emailChangeSending).toBe(false);
      expect(notifyMock.success).toHaveBeenCalled();
    });

    it('exibe a mensagem de erro do backend quando disponível', () => {
      userMock.requestEmailChange.mockReturnValue(
        throwError(() => ({ error: { message: 'Senha incorreta' } }))
      );
      const comp = createComponent();
      fillValid(comp);

      comp.requestEmailChange();

      expect(comp.emailChangeSending).toBe(false);
      expect(notifyMock.error).toHaveBeenCalledWith('Senha incorreta');
    });
  });

  describe('avatares de template', () => {
    it('aplica um template, limpa o estado e fecha o seletor', () => {
      const comp = createComponent();
      comp.toggleTemplates(); // abre e carrega a coleção
      const tpl = comp.avatarTemplates()[0];

      comp.applyTemplate(tpl);

      expect(userMock.uploadTemplateAvatar).toHaveBeenCalledWith(tpl.asset, tpl.id);
      expect(comp.applyingTemplate()).toBeNull();
      expect(comp.showTemplates()).toBe(false);
      expect(notifyMock.success).toHaveBeenCalled();
    });

    it('ignora um segundo clique enquanto um template está sendo aplicado', () => {
      const comp = createComponent();
      comp.toggleTemplates(); // abre e carrega a coleção
      userMock.uploadTemplateAvatar.mockReturnValueOnce(NEVER);

      comp.applyTemplate(comp.avatarTemplates()[0]);
      comp.applyTemplate(comp.avatarTemplates()[1]);

      expect(userMock.uploadTemplateAvatar).toHaveBeenCalledTimes(1);
      expect(comp.applyingTemplate()).toBe(comp.avatarTemplates()[0].id);
    });

    it('notifica erro e libera o estado quando o template falha', () => {
      userMock.uploadTemplateAvatar.mockReturnValue(throwError(() => ({ error: { message: 'falhou' } })));
      const comp = createComponent();
      comp.toggleTemplates(); // abre e carrega a coleção

      comp.applyTemplate(comp.avatarTemplates()[0]);

      expect(comp.applyingTemplate()).toBeNull();
      expect(notifyMock.error).toHaveBeenCalledWith('falhou');
    });

    it('toggleTemplates alterna a visibilidade do seletor', () => {
      const comp = createComponent();
      expect(comp.showTemplates()).toBe(false);
      comp.toggleTemplates();
      expect(comp.showTemplates()).toBe(true);
      comp.toggleTemplates();
      expect(comp.showTemplates()).toBe(false);
    });
  
    it('abrir o seletor carrega a coleção e separa liberados, animais e sazonais bloqueados', () => {
      const comp = createComponent();
      comp.toggleTemplates(); // abre e carrega a coleção
      expect(userMock.getAvatarCollection).toHaveBeenCalled();
      expect(comp.unlockedTemplates().map(t => t.id)).toEqual(['sapo', 'coruja']);
      expect(comp.lockedAnimals().map(t => t.id)).toEqual(['panda']);
      expect(comp.lockedSeasonal().map(t => t.id)).toEqual(['rena-natal']);
      expect(comp.unlockedTemplates()[0].asset).toBe('assets/avatars/sapo.svg');
    });

    it('ícone bloqueado não é aplicado: só avisa como ganhar', () => {
      const comp = createComponent();
      comp.toggleTemplates(); // abre e carrega a coleção
      const panda = comp.lockedAnimals()[0];

      comp.applyTemplate(panda);

      expect(userMock.uploadTemplateAvatar).not.toHaveBeenCalled();
      expect(notifyMock.info).toHaveBeenCalledWith(expect.stringContaining('quarta-feira'));
    });
  });

  describe('conta (Configurações §6.3)', () => {
    it('logout delega ao AuthService', () => {
      const comp = createComponent();
      comp.logout();
      expect(authMock.logout).toHaveBeenCalled();
    });

    it('excluir conta chama o backend, notifica e desloga', () => {
      const comp = createComponent();
      comp.startDeleteAccount();
      expect(comp.confirmingDelete()).toBe(true);

      comp.confirmDeleteAccount();
      expect(comp.confirmingDelete()).toBe(false);
      expect(userMock.deleteAccount).toHaveBeenCalled();
      expect(notifyMock.success).toHaveBeenCalled();
      expect(authMock.logout).toHaveBeenCalled();
    });

    it('abortar a exclusão fecha a confirmação sem notificar', () => {
      const comp = createComponent();
      comp.startDeleteAccount();
      comp.abortDeleteAccount();
      expect(comp.confirmingDelete()).toBe(false);
      expect(notifyMock.info).not.toHaveBeenCalled();
    });
  });

  describe('notificações no navegador (Web Push)', () => {
    it('ngOnInit lê o estado do push sem pedir permissão', () => {
      const comp = createComponent();
      comp.ngOnInit();
      expect(pushMock.init).toHaveBeenCalled();
      expect(pushMock.enable).not.toHaveBeenCalled();
    });

    it('togglePref alterna as preferências novas de push', () => {
      const comp = createComponent();
      comp.togglePref('notifyHearts');
      comp.togglePref('notifyDailyChallenge');
      comp.togglePref('notifyExams');
      expect(comp.prefs().notifyHearts).toBe(false);
      expect(comp.prefs().notifyDailyChallenge).toBe(false);
      expect(comp.prefs().notifyExams).toBe(false);
    });

    it('enablePush notifica sucesso ao assinar', async () => {
      const comp = createComponent();
      await comp.enablePush();
      expect(pushMock.enable).toHaveBeenCalled();
      expect(notifyMock.success).toHaveBeenCalled();
    });

    it('enablePush avisa quando o navegador bloqueou', async () => {
      pushMock.enable.mockResolvedValueOnce('denied');
      const comp = createComponent();
      await comp.enablePush();
      expect(notifyMock.error).toHaveBeenCalled();
    });

    it('togglePush liga quando desativado e desliga quando ativado (switch)', () => {
      const comp = createComponent();
      comp.togglePush();
      expect(pushMock.enable).toHaveBeenCalledTimes(1);
      pushMock.subscribed.set(true);
      comp.togglePush();
      expect(pushMock.disable).toHaveBeenCalledTimes(1);
    });

    it('disablePush desativa e notifica', async () => {
      const comp = createComponent();
      await comp.disablePush();
      expect(pushMock.disable).toHaveBeenCalled();
      expect(notifyMock.success).toHaveBeenCalled();
    });
  });

  it('toggleEmailChangeForm reseta o formulário ao fechar', () => {
    const comp = createComponent();
    comp.toggleEmailChangeForm();
    expect(comp.showEmailChangeForm).toBe(true);

    comp.emailChangeForm.patchValue({ newEmail: 'x@x.com' });
    comp.toggleEmailChangeForm();

    expect(comp.showEmailChangeForm).toBe(false);
    expect(comp.emailChangeForm.get('newEmail')?.value).toBeNull();
  });
});
