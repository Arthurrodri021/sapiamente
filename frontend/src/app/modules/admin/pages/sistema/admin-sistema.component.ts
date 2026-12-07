import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AdminDashboardService, DashboardResponse } from '../../admin-dashboard.service';
import { AdmBarChartComponent, AdmDonutChartComponent, DonutSegment } from '../../charts/charts';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

type LogLevel = 'INFO' | 'WARN' | 'ERROR' | 'DEBUG' | '—';

/**
 * Saúde do sistema — blocos técnicos que antes ficavam na Visão geral.
 * Mesma fonte de dados (GET /api/admin/dashboard, Micrometer/Prometheus/Loki);
 * filtro por nível e pausa dos logs são só de exibição, sobre as linhas já recebidas.
 */
@Component({
  selector: 'app-admin-sistema',
  standalone: true,
  imports: [CommonModule, AdmBarChartComponent, AdmDonutChartComponent, AdminSpinnerComponent],
  templateUrl: './admin-sistema.component.html',
})
export class AdminSistemaComponent implements OnInit {
  private service = inject(AdminDashboardService);

  protected data = signal<DashboardResponse | null>(null);
  protected loading = signal(false);
  protected error = signal(false);
  protected updatedAt = signal<Date | null>(null);

  protected donutSegments = computed<DonutSegment[]>(() => {
    const s = this.data()?.system;
    if (!s) return [];
    return [
      { label: '2xx', value: s.status2xx, color: '#a6e22e' },
      { label: '3xx', value: s.status3xx, color: '#2dd4bf' },
      { label: '4xx', value: s.status4xx, color: '#fbbf24' },
      { label: '5xx', value: s.status5xx, color: '#f87171' },
    ].filter(seg => seg.value > 0);
  });

  protected successRate = computed(() => {
    const s = this.data()?.system;
    if (!s || s.totalRequests === 0) return 100;
    return Math.round((s.status2xx + s.status3xx) / s.totalRequests * 100);
  });

  /** Endpoints de uso real (o backend já exclui /actuator/* e UNKNOWN). */
  protected topEndpoints = computed(() =>
    (this.data()?.system.topEndpoints ?? []).map(e => ({ label: e.uri, value: e.count })));

  protected memPct = computed(() => {
    const s = this.data()?.system;
    if (!s || s.jvmMemMaxMb <= 0) return 0;
    return Math.round(s.jvmMemUsedMb / s.jvmMemMaxMb * 100);
  });

  /** Pool em 10 blocos: ativa (teal), ociosa (lime 45%), livre (track). */
  protected poolBlocks = computed<('active' | 'idle' | 'free')[]>(() => {
    const s = this.data()?.system;
    if (!s || s.dbPoolMax === null || s.dbPoolMax <= 0) return [];
    const scale = 10 / s.dbPoolMax;
    const active = Math.min(10, Math.round((s.dbPoolActive ?? 0) * scale));
    const idle = Math.min(10 - active, Math.round((s.dbPoolIdle ?? 0) * scale));
    return Array.from({ length: 10 }, (_, i) => i < active ? 'active' : i < active + idle ? 'idle' : 'free');
  });

  // ── Logs (filtro/pausa client-side) ──
  protected readonly levels: LogLevel[] = ['INFO', 'WARN', 'ERROR'];
  protected levelFilter = signal<LogLevel | 'ALL'>('ALL');
  protected paused = signal(false);
  private frozenLogs = signal<{ time: string; message: string; level: LogLevel }[]>([]);

  private parsedLogs = computed(() =>
    (this.data()?.system.recentLogs ?? []).map(l => ({ ...l, level: this.levelOf(l.message) })));

  protected logs = computed(() => {
    const source = this.paused() ? this.frozenLogs() : this.parsedLogs();
    const f = this.levelFilter();
    return f === 'ALL' ? source : source.filter(l => l.level === f);
  });

  protected levelCount(level: LogLevel): number {
    return (this.paused() ? this.frozenLogs() : this.parsedLogs()).filter(l => l.level === level).length;
  }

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

  protected togglePause(): void {
    if (!this.paused()) this.frozenLogs.set(this.parsedLogs());
    this.paused.update(v => !v);
  }

  private levelOf(message: string): LogLevel {
    const m = /\b(ERROR|WARN(?:ING)?|INFO|DEBUG)\b/.exec(message);
    if (!m) return '—';
    return (m[1].startsWith('WARN') ? 'WARN' : m[1]) as LogLevel;
  }
}
