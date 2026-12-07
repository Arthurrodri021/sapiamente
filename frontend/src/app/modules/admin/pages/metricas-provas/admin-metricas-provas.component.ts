import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NgApexchartsModule } from 'ng-apexcharts';
import { AdminMetricsService } from '../../admin-metrics.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { ExamAccessPoint, ExamMetrics, ProvaStatus } from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

/**
 * Métricas de provas: lista cada prova com acessos (tentativas iniciadas), usuários
 * distintos, concluídas e % média; ao selecionar uma prova, mostra o gráfico de acessos
 * por dia com seletor de período (7/30/90 dias).
 */
@Component({
  selector: 'app-admin-metricas-provas',
  standalone: true,
  imports: [CommonModule, NgApexchartsModule, AdminSpinnerComponent],
  templateUrl: './admin-metricas-provas.component.html',
})
export class AdminMetricasProvasComponent implements OnInit {
  private api = inject(AdminMetricsService);
  private notify = inject(NotificationService);

  protected metrics = signal<ExamMetrics[]>([]);
  protected loading = signal(true);

  protected selected = signal<ExamMetrics | null>(null);
  protected access = signal<ExamAccessPoint[]>([]);
  protected loadingChart = signal(false);
  protected period = signal(30);

  protected readonly periods = [7, 30, 90];

  ngOnInit(): void {
    this.loading.set(true);
    this.api.listExamMetrics().subscribe({
      next: list => { this.metrics.set(list); this.loading.set(false); },
      error: () => { this.notify.error('Não foi possível carregar as métricas.'); this.loading.set(false); },
    });
  }

  protected select(e: ExamMetrics): void {
    this.selected.set(e);
    this.loadAccess();
  }

  protected setPeriod(days: number): void {
    if (this.period() === days) return;
    this.period.set(days);
    if (this.selected()) this.loadAccess();
  }

  private loadAccess(): void {
    const e = this.selected();
    if (!e) return;
    this.loadingChart.set(true);
    this.api.examAccess(e.provaId, this.period()).subscribe({
      next: pts => { this.access.set(pts); this.loadingChart.set(false); },
      error: () => { this.notify.error('Não foi possível carregar os acessos.'); this.loadingChart.set(false); },
    });
  }

  protected statusLabel(s: ProvaStatus): string {
    const map: Record<string, string> = {
      PUBLISHED: 'Publicada', DRAFT: 'Rascunho', SCHEDULED: 'Agendada',
      REVIEW_REQUIRED: 'Revisão', ERROR: 'Erro',
    };
    return map[s] ?? s;
  }

  /** Total de acessos no período exibido no gráfico. */
  protected accessTotal = computed(() => this.access().reduce((s, p) => s + p.count, 0));

  // ── Gráfico (ApexCharts) ────────────────────────────────────────────────────
  protected chartSeries = computed(() => [{
    name: 'Acessos',
    data: this.access().map(p => p.count),
  }]);

  protected chartXAxis = computed(() => ({
    categories: this.access().map(p => this.shortDate(p.date)),
    labels: { rotate: -30, hideOverlappingLabels: true, style: { fontSize: '11px', fontFamily: 'Roboto, sans-serif' } },
    axisBorder: { show: false },
    axisTicks: { show: false },
    tickAmount: 10,
  }));

  readonly chartOptions = {
    chart: { type: 'bar' as const, height: 280, toolbar: { show: false }, zoom: { enabled: false } },
    plotOptions: { bar: { borderRadius: 4, columnWidth: '60%' } },
    dataLabels: { enabled: false },
    colors: ['#087B7D'],
    yaxis: {
      min: 0, forceNiceScale: true,
      labels: { formatter: (v: number) => String(Math.round(v)), style: { fontSize: '11px' } },
    },
    grid: { borderColor: '#e0e8e7', strokeDashArray: 4 },
    tooltip: { y: { formatter: (v: number) => `${Math.round(v)} acesso(s)` } },
  };

  private shortDate(iso: string): string {
    const [, m, d] = iso.split('-');
    return d && m ? `${d}/${m}` : iso;
  }
}
