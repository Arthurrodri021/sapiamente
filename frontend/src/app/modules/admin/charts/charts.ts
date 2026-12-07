import { Component, computed, input } from '@angular/core';
import { CommonModule } from '@angular/common';

/**
 * Gráficos SVG leves do painel admin (placeholders do handoff §4.4):
 * servem de fallback até os painéis Grafana entrarem via iframe/proxy.
 * Sem dependências externas — só path/rect/circle calculados.
 */

// ─── Helpers ──────────────────────────────────────────────────────────────────

/** Converte série em coordenadas no viewBox. */
function toCoords(points: number[], w: number, h: number, pad: number): [number, number][] {
  if (points.length === 0) return [];
  const min = Math.min(...points);
  const max = Math.max(...points);
  const range = max - min || 1;
  const stepX = (w - pad * 2) / Math.max(1, points.length - 1);
  return points.map((p, i) => [
    pad + i * stepX,
    h - pad - ((p - min) / range) * (h - pad * 2),
  ]);
}

/** Path suavizado (quadráticas pelos pontos médios). */
function smoothPath(coords: [number, number][]): string {
  if (coords.length < 2) return '';
  let d = `M ${coords[0][0]} ${coords[0][1]}`;
  for (let i = 1; i < coords.length; i++) {
    const [px, py] = coords[i - 1];
    const [cx, cy] = coords[i];
    const mx = (px + cx) / 2;
    const my = (py + cy) / 2;
    d += ` Q ${px} ${py} ${mx} ${my}`;
  }
  const last = coords[coords.length - 1];
  d += ` L ${last[0]} ${last[1]}`;
  return d;
}

// ─── Area chart ───────────────────────────────────────────────────────────────

@Component({
  selector: 'adm-area-chart',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="adm-area" [class.with-axes]="axes()">
      @if (axes()) {
        <div class="adm-area-y" [style.height.px]="height()">
          <span>{{ yMax() | number:'1.0-1' }}</span>
          <span>{{ yMid() | number:'1.0-1' }}</span>
          <span>{{ yMin() | number:'1.0-1' }}</span>
        </div>
      }
      <svg [attr.viewBox]="'0 0 ' + W + ' ' + H" preserveAspectRatio="none" [style.height.px]="height()">
        <defs>
          <linearGradient [attr.id]="gradId" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" [attr.stop-color]="color()" stop-opacity="0.28" />
            <stop offset="100%" [attr.stop-color]="color()" stop-opacity="0.02" />
          </linearGradient>
        </defs>
        @for (gy of gridYs; track gy) {
          <line [attr.x1]="PAD" [attr.x2]="W - PAD" [attr.y1]="gy" [attr.y2]="gy"
                style="stroke: var(--a-border, rgba(6,35,31,0.07))" stroke-width="1"
                stroke-dasharray="4 5" vector-effect="non-scaling-stroke" />
        }
        <path [attr.d]="areaPath()" [attr.fill]="'url(#' + gradId + ')'" />
        <path [attr.d]="linePath()" fill="none" [attr.stroke]="color()" stroke-width="2"
              stroke-linecap="round" vector-effect="non-scaling-stroke" />
      </svg>
      @if (axes()) {
        <div class="adm-area-x">
          @for (l of xLabels(); track $index) { <span>{{ l }}</span> }
        </div>
      }
    </div>
  `,
  styles: [`
    .adm-area { display: block; }
    .adm-area.with-axes {
      display: grid; grid-template-columns: auto minmax(0, 1fr); column-gap: 10px; row-gap: 6px;
    }
    .adm-area svg { width: 100%; display: block; }
    .adm-area-y {
      display: flex; flex-direction: column; justify-content: space-between;
      font-family: var(--a-mono, monospace); font-size: 11px; color: var(--a-faint, var(--text-dim));
      text-align: right; padding: 2px 0;
    }
    .adm-area-x {
      grid-column: 2; display: flex; justify-content: space-between;
      font-family: var(--a-mono, monospace); font-size: 11px; color: var(--a-faint, var(--text-dim));
    }
  `],
})
export class AdmAreaChartComponent {
  points = input.required<number[]>();
  color = input('#0FB7A6');
  height = input(220);
  /** Mostra eixo Y (máx/meio/mín da série) e rótulos do eixo X. */
  axes = input(false);
  xLabels = input<string[]>(['-60 min', '-45', '-30', '-15', 'agora']);

  protected yMax = computed(() => this.points().length ? Math.max(...this.points()) : 0);
  protected yMin = computed(() => this.points().length ? Math.min(...this.points()) : 0);
  protected yMid = computed(() => (this.yMax() + this.yMin()) / 2);

  protected readonly W = 600;
  protected readonly H = 200;
  protected readonly PAD = 8;
  protected readonly gridYs = [8, 54, 100, 146, 192];
  protected readonly gradId = `adm-area-${Math.floor(Math.random() * 1e9)}`;

  protected linePath = computed(() =>
    smoothPath(toCoords(this.points(), this.W, this.H, this.PAD)));

  protected areaPath = computed(() => {
    const coords = toCoords(this.points(), this.W, this.H, this.PAD);
    if (coords.length < 2) return '';
    const first = coords[0];
    const last = coords[coords.length - 1];
    return `${smoothPath(coords)} L ${last[0]} ${this.H - this.PAD} L ${first[0]} ${this.H - this.PAD} Z`;
  });
}

// ─── Sparkline ────────────────────────────────────────────────────────────────

@Component({
  selector: 'adm-sparkline',
  standalone: true,
  imports: [CommonModule],
  template: `
    <svg [attr.viewBox]="'0 0 ' + W + ' ' + H" preserveAspectRatio="none"
         [style.width.px]="W" [style.height.px]="H" style="display:block">
      <path [attr.d]="path()" fill="none" [attr.stroke]="color()" stroke-width="2"
            stroke-linecap="round" />
      @if (lastPoint(); as lp) {
        <circle [attr.cx]="lp[0]" [attr.cy]="lp[1]" r="3" [attr.fill]="color()" />
      }
    </svg>
  `,
})
export class AdmSparklineComponent {
  points = input.required<number[]>();
  color = input('#0FB7A6');

  protected readonly W = 130;
  protected readonly H = 36;

  private coords = computed(() => toCoords(this.points(), this.W, this.H, 4));
  protected path = computed(() => smoothPath(this.coords()));
  protected lastPoint = computed<[number, number] | null>(() => {
    const c = this.coords();
    return c.length ? c[c.length - 1] : null;
  });
}

// ─── Bar chart (horizontal) ───────────────────────────────────────────────────

@Component({
  selector: 'adm-bar-chart',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="adm-bars">
      @for (bar of bars(); track bar.label) {
        <div class="adm-bar-row">
          <span class="adm-bar-label" [title]="bar.label">
            {{ bar.label }}
            @if (bar.tag) { <em class="adm-bar-tag">{{ bar.tag }}</em> }
          </span>
          <div class="adm-bar-track">
            <div class="adm-bar-fill" [style.width.%]="bar.pct"
                 [style.background]="bar.muted ? 'var(--a-faint, #8A9C95)' : color()"></div>
          </div>
          <b class="adm-bar-value">{{ bar.value | number:'1.0-0' }}</b>
        </div>
      }
    </div>
  `,
  styles: [`
    .adm-bars { display: flex; flex-direction: column; gap: 11px; }
    .adm-bar-row { display: flex; align-items: center; gap: 10px; }
    .adm-bar-label {
      width: 46%; max-width: 300px; flex-shrink: 0;
      font-family: var(--a-mono, monospace); font-size: 12px;
      color: var(--text-mid); white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
    }
    .adm-bar-tag {
      font-family: var(--a-font, var(--font)); font-style: normal; font-size: 10.5px;
      margin-left: 6px; padding: 1px 7px; border-radius: 999px;
      background: var(--surface-2); border: 1px solid var(--line); color: var(--text-dim);
    }
    .adm-bar-track {
      flex: 1; height: 7px; border-radius: 999px; background: var(--a-track, rgba(6,35,31,0.07));
      overflow: hidden;
    }
    .adm-bar-fill { height: 100%; border-radius: 999px; transition: width 0.4s ease; }
    .adm-bar-value {
      width: 60px; text-align: right; font-family: var(--a-mono, var(--display));
      font-size: 12px; font-weight: 500; flex-shrink: 0;
    }
  `],
})
export class AdmBarChartComponent {
  data = input.required<{ label: string; value: number; muted?: boolean; tag?: string }[]>();
  color = input('#0FB7A6');

  protected bars = computed(() => {
    const items = this.data();
    const max = Math.max(...items.map(i => i.value), 1);
    return items.map(i => ({ ...i, pct: (i.value / max) * 100 }));
  });
}

// ─── Donut ────────────────────────────────────────────────────────────────────

export interface DonutSegment { label: string; value: number; color: string; }

@Component({
  selector: 'adm-donut-chart',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="adm-donut">
      <svg viewBox="0 0 120 120" [style.width.px]="size()" [style.height.px]="size()">
        <circle cx="60" cy="60" [attr.r]="R" fill="none" style="stroke: var(--a-track, rgba(6,35,31,0.07))" stroke-width="14" />
        @for (seg of arcs(); track seg.label) {
          <circle cx="60" cy="60" [attr.r]="R" fill="none"
                  [attr.stroke]="seg.color" stroke-width="14" stroke-linecap="butt"
                  [attr.stroke-dasharray]="seg.dash" [attr.stroke-dashoffset]="seg.offset"
                  transform="rotate(-90 60 60)" />
        }
        <text x="60" y="57" text-anchor="middle"
              style="font-family: var(--display); font-size: 17px; font-weight: 600; fill: var(--text);">
          {{ centerValue() }}
        </text>
        <text x="60" y="73" text-anchor="middle"
              style="font-size: 8.5px; fill: var(--text-dim); font-weight: 500;">
          {{ centerLabel() }}
        </text>
      </svg>
      <div class="adm-legend">
        @for (seg of arcs(); track seg.label) {
          <span><i [style.background]="seg.color"></i>{{ seg.label }}
            <b>{{ seg.value | number:'1.0-0' }}</b> · {{ seg.pct | number:'1.0-1' }}%</span>
        }
      </div>
    </div>
  `,
  styles: [`
    .adm-donut { display: flex; flex-direction: column; align-items: center; gap: 4px; }
  `],
})
export class AdmDonutChartComponent {
  segments = input.required<DonutSegment[]>();
  centerValue = input('');
  centerLabel = input('');
  size = input(170);

  protected readonly R = 46;

  protected arcs = computed(() => {
    const circumference = 2 * Math.PI * this.R;
    const total = this.segments().reduce((acc, s) => acc + s.value, 0) || 1;
    let acc = 0;
    return this.segments().map(seg => {
      const frac = seg.value / total;
      const arc = {
        ...seg,
        pct: frac * 100,
        dash: `${frac * circumference} ${circumference}`,
        offset: -acc * circumference,
      };
      acc += frac;
      return arc;
    });
  });
}
