import { firstValueFrom } from 'rxjs';
import { AdminDataService } from './admin-data.service';
import { filterUsers } from './pages/usuarios/admin-usuarios.component';
import { AdminUser, UserFilters } from './admin.models';

function makeUser(overrides: Partial<AdminUser> = {}): AdminUser {
  return {
    id: 'u1', name: 'Ana Souza', email: 'ana@x.com',
    plan: 'pro', status: 'ativo', pay: '2026-06-02', value: 'R$ 19,90',
    ...overrides,
  };
}

function makeFilters(overrides: Partial<UserFilters> = {}): UserFilters {
  return { q: '', status: 'todos', plan: 'todos', payFrom: '', payTo: '', ...overrides };
}

describe('AdminDataService', () => {
  let service: AdminDataService;

  beforeEach(() => {
    service = new AdminDataService();
  });

  // ── Planos & pacotes ──────────────────────────────────────────────────────

  it('updatePlan altera preço e mantém os demais campos', async () => {
    const updated = await firstValueFrom(service.updatePlan('pro', { price: 24.9 }));

    expect(updated.price).toBe(24.9);
    expect(updated.name).toBe('Pro Mensal');
    expect(service.plans().find(p => p.id === 'pro')?.price).toBe(24.9);
  });

  it('updatePlan ativa/desativa o plano', async () => {
    await firstValueFrom(service.updatePlan('anual', { active: false }));
    expect(service.plans().find(p => p.id === 'anual')?.active).toBe(false);
  });

  it('updateCoinPack altera apenas o pacote alvo', async () => {
    const before = service.coinPacks().find(p => p.id === 'p2')!.price;
    await firstValueFrom(service.updateCoinPack('p1', 7.9));

    expect(service.coinPacks().find(p => p.id === 'p1')?.price).toBe(7.9);
    expect(service.coinPacks().find(p => p.id === 'p2')?.price).toBe(before);
  });

  // ── Usuários: alteração de plano + auditoria ──────────────────────────────

  it('changeUserPlan troca o plano e registra auditoria completa', async () => {
    const updated = await firstValueFrom(
      service.changeUserPlan('u2', 'pro', 'Cortesia de suporte', 'admin@answer.com'));

    expect(updated.plan).toBe('pro');
    expect(service.users().find(u => u.id === 'u2')?.plan).toBe('pro');

    const audit = service.planAudit()[0];
    expect(audit.userId).toBe('u2');
    expect(audit.from).toBe('free');
    expect(audit.to).toBe('pro');
    expect(audit.reason).toBe('Cortesia de suporte');
    expect(audit.changedBy).toBe('admin@answer.com');
    expect(audit.changedAt).toBeTruthy();
  });

  it('changeUserPlan acumula registros de auditoria (mais recente primeiro)', async () => {
    await firstValueFrom(service.changeUserPlan('u2', 'pro', 'Primeiro motivo', 'admin'));
    await firstValueFrom(service.changeUserPlan('u2', 'anual', 'Segundo motivo', 'admin'));

    expect(service.planAudit().length).toBe(2);
    expect(service.planAudit()[0].reason).toBe('Segundo motivo');
    expect(service.planAudit()[0].from).toBe('pro');
  });

  // ── Reportadas ────────────────────────────────────────────────────────────

  it('resolveReport remove a questão e o badge pendente diminui', async () => {
    const before = service.pendingReports();
    await firstValueFrom(service.resolveReport('r1', 'remover'));

    expect(service.pendingReports()).toBe(before - 1);
    expect(service.reported().some(r => r.id === 'r1')).toBe(false);
  });

  // ── Cupons ────────────────────────────────────────────────────────────────

  it('createCupom normaliza o código para maiúsculas e zera usos', async () => {
    const created = await firstValueFrom(service.createCupom({
      code: '  promo20 ', type: 'DISCOUNT', value: 20, discountPct: 20, maxUses: 50, validUntil: '2026-12-31',
    }));

    expect(created.code).toBe('PROMO20');
    expect(created.used).toBe(0);
    expect(service.cupons()[0].code).toBe('PROMO20');
  });

  it('deleteCupom remove pelo código', async () => {
    await firstValueFrom(service.deleteCupom('BEMVINDO10'));
    expect(service.cupons().some(c => c.code === 'BEMVINDO10')).toBe(false);
  });

  // ── Config ────────────────────────────────────────────────────────────────

  it('saveEconomy persiste os novos valores', async () => {
    await firstValueFrom(service.saveEconomy({
      xpPerCorrect: 15, coinsPerQuestion: 5, maxLives: 6,
      lifeRegenMin: 10, refillCostCoins: 80, streakBonus: 8,
    }));

    expect(service.economy().xpPerCorrect).toBe(15);
    expect(service.economy().maxLives).toBe(6);
  });

  it('saveFlags persiste o modo manutenção', async () => {
    await firstValueFrom(service.saveFlags({ ...service.flags(), manutencao: true }));
    expect(service.flags().manutencao).toBe(true);
  });

  // ── Métricas (mock) ───────────────────────────────────────────────────────

  it('getMetrics retorna séries coerentes para os gráficos', async () => {
    const m = await firstValueFrom(service.getMetrics());

    expect(m.reqSeries.length).toBe(60);
    expect(m.reqSeries.every(v => v >= 0)).toBe(true);
    expect(m.status.ok2xx + m.status.err4xx + m.status.err5xx).toBeCloseTo(100, 0);
    expect(m.topEndpoints.length).toBeGreaterThan(0);
  });

  it('nextLogLine gera linha com timestamp e nível válidos', () => {
    const line = service.nextLogLine();

    expect(line.ts).toMatch(/^\d{2}:\d{2}:\d{2}$/);
    expect(['INFO', 'WARN', 'ERROR', 'DEBUG']).toContain(line.level);
    expect(line.msg.length).toBeGreaterThan(0);
  });
});

// ════════════════════════════════════════════════════════════════════════════
//  Filtro de usuários (handoff §3.5)
// ════════════════════════════════════════════════════════════════════════════

describe('filterUsers', () => {
  const users: AdminUser[] = [
    makeUser({ id: 'u1', name: 'Ana Souza',   email: 'ana@x.com',   plan: 'pro',  status: 'ativo',     pay: '2026-06-02' }),
    makeUser({ id: 'u2', name: 'Bruno Lima',  email: 'bruno@x.com', plan: 'free', status: 'ativo',     pay: '—', value: '—' }),
    makeUser({ id: 'u3', name: 'Carla Nunes', email: 'carla@x.com', plan: 'anual', status: 'cancelado', pay: '2026-01-15' }),
  ];

  it('sem filtros retorna todos', () => {
    expect(filterUsers(users, makeFilters()).length).toBe(3);
  });

  it('busca por nome ou e-mail é case-insensitive', () => {
    expect(filterUsers(users, makeFilters({ q: 'ANA' })).map(u => u.id)).toEqual(['u1']);
    expect(filterUsers(users, makeFilters({ q: 'bruno@x' })).map(u => u.id)).toEqual(['u2']);
  });

  it('filtra por status e plano', () => {
    expect(filterUsers(users, makeFilters({ status: 'cancelado' })).map(u => u.id)).toEqual(['u3']);
    expect(filterUsers(users, makeFilters({ plan: 'free' })).map(u => u.id)).toEqual(['u2']);
  });

  it('filtro de data exclui usuários sem pagamento (—)', () => {
    const result = filterUsers(users, makeFilters({ payFrom: '2026-01-01' }));
    expect(result.map(u => u.id)).toEqual(['u1', 'u3']);
  });

  it('intervalo de datas compara strings YYYY-MM-DD (de/até inclusivos)', () => {
    expect(filterUsers(users, makeFilters({ payFrom: '2026-02-01' })).map(u => u.id)).toEqual(['u1']);
    expect(filterUsers(users, makeFilters({ payTo: '2026-01-31' })).map(u => u.id)).toEqual(['u3']);
    expect(filterUsers(users, makeFilters({ payFrom: '2026-01-15', payTo: '2026-06-02' })).length).toBe(2);
  });

  it('combina busca + status + data', () => {
    const result = filterUsers(users, makeFilters({ q: 'a', status: 'ativo', payFrom: '2026-01-01' }));
    expect(result.map(u => u.id)).toEqual(['u1']);
  });
});
