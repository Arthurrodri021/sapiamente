import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { AdminDashboardService, DashboardResponse } from '../../admin-dashboard.service';
import { AdmAreaChartComponent } from '../../charts/charts';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

interface DashAlert { level: 'err' | 'warn' | 'ok'; title: string; detail: string; }
interface DashService { label: string; state: 'ok' | 'warn' | 'off'; }

/**
 * Visão geral do admin — dados reais.
 *
 * Foco em saúde do sistema: faixa de status, KPIs de observabilidade (Micrometer),
 * série req/min (Prometheus) e alertas DERIVADOS dos mesmos dados; abaixo, a faixa de
 * negócio/conteúdo (banco). Os blocos técnicos detalhados vivem em /admin/sistema.
 * Mesma fonte de antes: GET /api/admin/dashboard.
 */
@Component({
  selector: 'app-admin-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink, AdmAreaChartComponent, AdminSpinnerComponent],
  templateUrl: './admin-dashboard.component.html',
})
export class AdminDashboardComponent implements OnInit {
  private service = inject(AdminDashboardService);

  /** Limite do KPI "Taxa de erro" (já era o limiar do destaque de alerta). */
  protected readonly errorThresholdPct = 2;

  protected data = signal<DashboardResponse | null>(null);
  protected loading = signal(false);
  protected error = signal(false);
  protected updatedAt = signal<Date | null>(null);

  protected uptimeLabel = computed(() => {
    const total = Math.floor(this.data()?.system.uptimeSeconds ?? 0);
    const d = Math.floor(total / 86400);
    const h = Math.floor((total % 86400) / 3600);
    const m = Math.floor((total % 3600) / 60);
    if (d > 0) return `${d}d ${h}h`;
    if (h > 0) return `${h}h ${m}m`;
    return `${m}m`;
  });

  protected memPct = computed(() => {
    const s = this.data()?.system;
    if (!s || s.jvmMemMaxMb <= 0) return 0;
    return Math.round(s.jvmMemUsedMb / s.jvmMemMaxMb * 100);
  });

  /** Série de req/min (Prometheus) como array de valores para o AdmAreaChart. */
  protected reqSeriesPoints = computed(() =>
    (this.data()?.system.reqPerMinSeries ?? []).map(p => p.value));

  /** Serviços com estado conhecido pelos dados atuais (nada inventado). */
  protected services = computed<DashService[]>(() => {
    const s = this.data()?.system;
    if (!s) return [];
    return [
      { label: 'API', state: s.status5xx > 0 ? 'warn' : 'ok' },
      { label: 'Banco', state: s.dbPoolMax === null ? 'off' : 'ok' },
      { label: 'Prometheus', state: s.timeSeriesAvailable ? 'ok' : 'off' },
      { label: 'Loki', state: s.liveLogsAvailable ? 'ok' : 'off' },
    ];
  });

  /** Alertas derivados das métricas existentes. */
  protected alerts = computed<DashAlert[]>(() => {
    const d = this.data();
    if (!d) return [];
    const s = d.system;
    const out: DashAlert[] = [];
    if (s.errorRatePct > this.errorThresholdPct) {
      out.push({ level: 'err', title: `Taxa de erro em ${s.errorRatePct.toFixed(2)}%`,
        detail: `${s.errorRequests} respostas 4xx/5xx desde o boot (limite ${this.errorThresholdPct}%).` });
    }
    if (s.status5xx > 0) {
      out.push({ level: 'warn', title: `${s.status5xx} respostas 5xx`, detail: 'Erros de servidor registrados desde o boot.' });
    }
    if (this.memPct() >= 85) {
      out.push({ level: 'warn', title: `Memória JVM em ${this.memPct()}%`,
        detail: `${s.jvmMemUsedMb} de ${s.jvmMemMaxMb} MB em uso.` });
    }
    if (s.dbPoolMax !== null && s.dbPoolActive !== null && s.dbPoolActive >= s.dbPoolMax) {
      out.push({ level: 'warn', title: 'Pool do banco saturado', detail: `${s.dbPoolActive}/${s.dbPoolMax} conexões ativas.` });
    }
    if (d.operational.pendingReports > 0) {
      out.push({ level: 'warn', title: `${d.operational.pendingReports} denúncias pendentes`,
        detail: 'Questões reportadas aguardando moderação.' });
    }
    return out;
  });

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    this.loading.set(this.data() === null);
    this.error.set(false);
    this.service.get().subscribe({
      next: d => { this.data.set(d); this.loading.set(false); this.updatedAt.set(new Date()); },
      error: () => { this.error.set(true); this.loading.set(false); },
    });
  }
}
