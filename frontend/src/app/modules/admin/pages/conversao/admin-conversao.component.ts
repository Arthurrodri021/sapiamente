import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { AdminInsightsService } from '../../admin-insights.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { ConversionInsights, SegmentInsight } from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

/**
 * Inteligência · Conversão Premium: jornada do cadastro ao pagamento, quem paga × quem não paga,
 * sinais de limite do Free, conversão por segmento e os alunos Free mais ativos.
 * Só com dados que o sistema já guarda — o que exige rastrear telas (ex.: checkout iniciado)
 * aparece como ponto cego.
 */
@Component({
  selector: 'app-admin-conversao',
  standalone: true,
  imports: [DecimalPipe, DatePipe, AdminSpinnerComponent],
  templateUrl: './admin-conversao.component.html',
})
export class AdminConversaoComponent implements OnInit {
  private api = inject(AdminInsightsService);
  private notify = inject(NotificationService);

  protected readonly periods = [
    { days: 30, label: 'Últimos 30 dias' }, { days: 90, label: '90 dias' },
    { days: 365, label: '1 ano' }, { days: 0, label: 'Todos' },
  ];

  protected days = signal(0);
  protected data = signal<ConversionInsights | null>(null);
  protected loading = signal(true);

  ngOnInit(): void {
    this.load();
  }

  protected setDays(d: number): void {
    if (this.days() === d) return;
    this.days.set(d);
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.api.conversion(this.days()).subscribe({
      next: d => { this.data.set(d); this.loading.set(false); },
      error: () => { this.notify.error('Não foi possível carregar a análise de conversão.'); this.loading.set(false); },
    });
  }

  protected segmentGroups(d: ConversionInsights): { title: string; icon: string; rows: SegmentInsight[] }[] {
    return [
      { title: 'Origem do cadastro', icon: 'campaign', rows: d.byOrigin },
      { title: 'Plataforma usada', icon: 'devices', rows: d.byPlatform },
      { title: 'Foco escolhido', icon: 'school', rows: d.bySection },
    ];
  }

  protected pct(v?: number): string {
    return v == null ? '—' : `${String(v).replace('.', ',')}%`;
  }

  protected num(v?: number, unit = ''): string {
    if (v == null) return '—';
    return unit === '%' ? this.pct(v) : String(v).replace('.', ',');
  }

  /** Largura da barra do funil de compra: relativa à maior etapa (a 1ª pode ser menor que a 2ª). */
  protected barPct(users: number, steps: { users: number }[]): number {
    const max = Math.max(1, ...steps.map(s => s.users));
    return Math.round((users / max) * 100);
  }

  /** Destaca a coluna que "ganha" a comparação (quem paga faz mais daquilo?). */
  protected payersAhead(payers?: number, nonPayers?: number): boolean {
    return payers != null && nonPayers != null && payers > nonPayers;
  }
}
