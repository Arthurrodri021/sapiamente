import { Injectable, computed, signal } from '@angular/core';
import { Observable, delay, of } from 'rxjs';
import {
  AdminPlan, AdminUser, AdminUserPlan, Cupom, DashboardMetrics, EconomyConfig,
  FeatureFlags, LogLine, LogLevel, CoinPack, PlanChangeAudit, ReportedQuestion,
} from './admin.models';

/**
 * Fonte de dados da Área do Administrador.
 *
 * ⚠️ MOCK — o backend /api/admin/** ainda não existe. Todo o estado vive em
 * signals nesta service (persiste só durante a sessão). Cada método público
 * tem o endpoint definitivo anotado (handoff-admin.md §5); quando o backend
 * estiver pronto, troque o corpo por chamadas HttpClient mantendo a assinatura.
 */
@Injectable({ providedIn: 'root' })
export class AdminDataService {

  /** Latência simulada para a UI exercitar estados de carregamento. */
  private readonly LATENCY_MS = 300;

  // ─── Planos & pacotes de moedas ─────────────────────────────────────────────
  readonly plans = signal<AdminPlan[]>([
    {
      id: 'free', name: 'Gratuito', price: 0, period: '', active: true,
      feats: ['Simulados básicos', 'Trilha com anúncios', 'Histórico limitado'],
    },
    {
      id: 'pro', name: 'Pro Mensal', price: 19.9, period: '/mês', active: true,
      feats: ['Sem anúncios', 'Histórico completo', 'Dashboard avançado', 'Modo treino'],
    },
    {
      id: 'anual', name: 'Pro Anual', price: 190.8, period: '/ano', active: true,
      feats: ['Tudo do Pro Mensal', '2 meses grátis', 'Suporte prioritário'],
    },
  ]);

  readonly coinPacks = signal<CoinPack[]>([
    { id: 'p1', name: 'Punhado',  coins: 100,  price: 4.9 },
    { id: 'p2', name: 'Bolsa',    coins: 550,  price: 19.9 },
    { id: 'p3', name: 'Baú',      coins: 1200, price: 39.9 },
    { id: 'p4', name: 'Tesouro',  coins: 3000, price: 89.9 },
  ]);

  // ─── Usuários ───────────────────────────────────────────────────────────────
  readonly users = signal<AdminUser[]>([
    { id: 'u1', name: 'Ana Souza',      email: 'ana.souza@gmail.com',    plan: 'pro',   status: 'ativo',     pay: '2026-06-02', value: 'R$ 19,90' },
    { id: 'u2', name: 'Bruno Lima',     email: 'bruno.lima@gmail.com',   plan: 'free',  status: 'ativo',     pay: '—',          value: '—' },
    { id: 'u3', name: 'Carla Mendes',   email: 'carla.m@hotmail.com',    plan: 'anual', status: 'ativo',     pay: '2026-01-15', value: 'R$ 190,80' },
    { id: 'u4', name: 'Diego Ferreira', email: 'diego.f@gmail.com',      plan: 'pro',   status: 'pendente',  pay: '2026-05-28', value: 'R$ 19,90' },
    { id: 'u5', name: 'Elisa Castro',   email: 'elisa.castro@yahoo.com', plan: 'free',  status: 'inativo',   pay: '—',          value: '—' },
    { id: 'u6', name: 'Felipe Rocha',   email: 'felipe.rocha@gmail.com', plan: 'pro',   status: 'cancelado', pay: '2026-03-10', value: 'R$ 19,90' },
    { id: 'u7', name: 'Gabriela Nunes', email: 'gabi.nunes@gmail.com',   plan: 'anual', status: 'ativo',     pay: '2025-11-20', value: 'R$ 190,80' },
    { id: 'u8', name: 'Henrique Alves', email: 'h.alves@outlook.com',    plan: 'free',  status: 'ativo',     pay: '—',          value: '—' },
    { id: 'u9', name: 'Isabela Pinto',  email: 'isa.pinto@gmail.com',    plan: 'pro',   status: 'ativo',     pay: '2026-06-08', value: 'R$ 19,90' },
    { id: 'u10', name: 'João Cardoso',  email: 'joao.cardoso@gmail.com', plan: 'free',  status: 'pendente',  pay: '—',          value: '—' },
  ]);

  /** Trilha de auditoria de alterações manuais de plano (quem, quando, de→para, motivo). */
  readonly planAudit = signal<PlanChangeAudit[]>([]);

  // ─── Questões reportadas ────────────────────────────────────────────────────
  readonly reported = signal<ReportedQuestion[]>([
    { id: 'r1', reports: 14, subject: 'Matemática', topReason: 'Gabarito incorreto',
      statement: 'Uma função f(x) = 2x² - 8x + 6 possui vértice no ponto…' },
    { id: 'r2', reports: 9,  subject: 'Física',     topReason: 'Enunciado incompleto',
      statement: 'Um bloco de massa 5 kg desliza sobre um plano inclinado sem atrito…' },
    { id: 'r3', reports: 5,  subject: 'Química',    topReason: 'Imagem não carrega',
      statement: 'Observe a estrutura molecular representada na figura e identifique…' },
    { id: 'r4', reports: 3,  subject: 'História',   topReason: 'Alternativas duplicadas',
      statement: 'Sobre o período da República Velha no Brasil, é correto afirmar que…' },
  ]);

  /** Badge da sidebar: total de questões pendentes de moderação. */
  readonly pendingReports = computed(() => this.reported().length);

  // ─── Cupons ─────────────────────────────────────────────────────────────────
  readonly cupons = signal<Cupom[]>([
    { code: 'BEMVINDO10', type: 'DISCOUNT', value: 10, discountPct: 10, maxUses: 500, used: 213, validUntil: '2026-12-31' },
    { code: 'ENEM2026', type: 'DISCOUNT', value: 25, discountPct: 25, maxUses: 200, used: 200, validUntil: '2026-10-30' },
    { code: 'VOLTA15', type: 'DISCOUNT', value: 15, discountPct: 15, maxUses: 100, used: 12,  validUntil: '2026-04-01' },
  ]);

  // ─── Configurações ──────────────────────────────────────────────────────────
  readonly economy = signal<EconomyConfig>({
    xpPerCorrect: 10,
    coinsPerQuestion: 4,
    maxLives: 5,
    lifeRegenMin: 5,
    refillCostCoins: 60,
    streakBonus: 5,
  });

  readonly flags = signal<FeatureFlags>({
    roleta: true,
    novoMotorSimulado: false,
    loja: true,
    manutencao: false,
  });

  // Uploads de prova: migrados para o backend real (AdminProvasService).

  // ════════════════════════════════════════════════════════════════════════════
  //  Planos & preços
  // ════════════════════════════════════════════════════════════════════════════

  /** TODO(api): PATCH /api/admin/planos/:id  { price, active, feats } */
  updatePlan(id: string, changes: Partial<Pick<AdminPlan, 'price' | 'active' | 'feats'>>): Observable<AdminPlan> {
    let updated!: AdminPlan;
    this.plans.update(list => list.map(p => {
      if (p.id !== id) return p;
      updated = { ...p, ...changes };
      return updated;
    }));
    return of(updated).pipe(delay(this.LATENCY_MS));
  }

  /** TODO(api): PATCH /api/admin/pacotes-moedas/:id  { price } */
  updateCoinPack(id: string, price: number): Observable<CoinPack> {
    let updated!: CoinPack;
    this.coinPacks.update(list => list.map(p => {
      if (p.id !== id) return p;
      updated = { ...p, price };
      return updated;
    }));
    return of(updated).pipe(delay(this.LATENCY_MS));
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Usuários
  // ════════════════════════════════════════════════════════════════════════════

  /**
   * Alteração manual de plano — NÃO dispara cobrança; registra auditoria.
   * TODO(api): PATCH /api/admin/usuarios/:id/plano  { plano, motivo }
   */
  changeUserPlan(userId: string, newPlan: AdminUserPlan, reason: string, changedBy: string): Observable<AdminUser> {
    let updated!: AdminUser;
    this.users.update(list => list.map(u => {
      if (u.id !== userId) return u;
      this.planAudit.update(log => [{
        userId, userName: u.name, from: u.plan, to: newPlan,
        reason, changedBy, changedAt: new Date().toISOString(),
      }, ...log]);
      updated = { ...u, plan: newPlan };
      return updated;
    }));
    return of(updated).pipe(delay(this.LATENCY_MS));
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Conteúdo (questões reportadas)
  // ════════════════════════════════════════════════════════════════════════════

  /** TODO(api): POST /api/admin/reportes/:id/resolver  { acao: 'revisar' | 'remover' } */
  resolveReport(id: string, _acao: 'revisar' | 'remover'): Observable<void> {
    this.reported.update(list => list.filter(r => r.id !== id));
    return of(void 0).pipe(delay(this.LATENCY_MS));
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Cupons
  // ════════════════════════════════════════════════════════════════════════════

  /** TODO(api): POST /api/admin/cupons */
  createCupom(cupom: Omit<Cupom, 'used'>): Observable<Cupom> {
    const created: Cupom = { ...cupom, code: cupom.code.trim().toUpperCase(), used: 0 };
    this.cupons.update(list => [created, ...list]);
    return of(created).pipe(delay(this.LATENCY_MS));
  }

  /** TODO(api): DELETE /api/admin/cupons/:code */
  deleteCupom(code: string): Observable<void> {
    this.cupons.update(list => list.filter(c => c.code !== code));
    return of(void 0).pipe(delay(this.LATENCY_MS));
  }

  // ════════════════════════════════════════════════════════════════════════════
  //  Configurações
  // ════════════════════════════════════════════════════════════════════════════

  /** TODO(api): PATCH /api/admin/config  { economia } */
  saveEconomy(economy: EconomyConfig): Observable<EconomyConfig> {
    this.economy.set({ ...economy });
    return of(economy).pipe(delay(this.LATENCY_MS));
  }

  /** TODO(api): PATCH /api/admin/config  { flags } */
  saveFlags(flags: FeatureFlags): Observable<FeatureFlags> {
    this.flags.set({ ...flags });
    return of(flags).pipe(delay(this.LATENCY_MS));
  }

  /** TODO(api): POST /api/admin/broadcast  { mensagem } */
  sendBroadcast(_message: string): Observable<void> {
    return of(void 0).pipe(delay(this.LATENCY_MS));
  }

  // Upload de provas: ver AdminProvasService (POST/GET/PATCH /api/admin/provas reais).

  // ════════════════════════════════════════════════════════════════════════════
  //  Observabilidade (mock — §4 do handoff)
  //  TODO(api): GET /api/admin/metrics?query=<promql>&range=  (proxy Prometheus)
  //  TODO(api): GET /api/admin/logs?query=<logql>&tail=true   (proxy Loki, SSE/WS)
  // ════════════════════════════════════════════════════════════════════════════

  getMetrics(): Observable<DashboardMetrics> {
    const reqSeries = this.wave(60, 320, 90);
    const errSeries = this.wave(24, 1.6, 1.2);
    const p95Series = this.wave(24, 240, 80);
    const dauSeries = this.wave(24, 1900, 350);
    return of({
      reqPerMin: Math.round(reqSeries[reqSeries.length - 1]),
      errorRatePct: +errSeries[errSeries.length - 1].toFixed(2),
      latencyP95Ms: Math.round(p95Series[p95Series.length - 1]),
      dau: Math.round(dauSeries[dauSeries.length - 1]),
      reqSeries, errSeries, p95Series, dauSeries,
      status: { ok2xx: 96.4, err4xx: 2.9, err5xx: 0.7 },
      topEndpoints: [
        { label: '/api/roleta', value: 4820 },
        { label: '/api/attempts', value: 3940 },
        { label: '/api/dashboard', value: 2730 },
        { label: '/api/auth', value: 1410 },
        { label: '/api/exams', value: 980 },
      ],
    }).pipe(delay(this.LATENCY_MS));
  }

  /** Linha de log fake para o stream "ao vivo" (LokiStream do protótipo). */
  nextLogLine(): LogLine {
    const samples: [LogLevel, string][] = [
      ['INFO',  'GET /api/dashboard/me 200 34ms user=u8421'],
      ['INFO',  'POST /api/roleta/sessions 201 51ms trilha=fisica'],
      ['INFO',  'POST /api/attempts/9f3/answers 200 28ms'],
      ['DEBUG', 'HikariPool-1 active=2 idle=3 waiting=0'],
      ['INFO',  'GET /api/exams?page=0 200 41ms'],
      ['WARN',  'Rate limit próximo do teto ip=187.45.x.x rota=/api/auth/login'],
      ['INFO',  'POST /api/auth/refresh 200 19ms'],
      ['ERROR', 'GET /api/attempts/77b 500 NullPointerException AttemptService.java:142'],
      ['INFO',  'Flyway: schema validado em 12ms'],
      ['WARN',  'Latência alta p95=612ms rota=/api/roleta/answer'],
      ['DEBUG', 'JWT validado sub=u1093 exp=+3540s'],
      ['INFO',  'POST /api/billing/webhook/asaas 200 evento=PAYMENT_CONFIRMED'],
    ];
    const [level, msg] = samples[Math.floor(Math.random() * samples.length)];
    return { ts: new Date().toTimeString().slice(0, 8), level, msg };
  }

  /** Série senoidal com ruído — visual de métrica plausível. */
  private wave(n: number, base: number, amp: number): number[] {
    const out: number[] = [];
    const phase = Math.random() * Math.PI * 2;
    for (let i = 0; i < n; i++) {
      const v = base
        + Math.sin(phase + i / 4.5) * amp * 0.6
        + Math.sin(phase * 2 + i / 1.8) * amp * 0.25
        + (Math.random() - 0.5) * amp * 0.3;
      out.push(Math.max(0, +v.toFixed(2)));
    }
    return out;
  }
}
