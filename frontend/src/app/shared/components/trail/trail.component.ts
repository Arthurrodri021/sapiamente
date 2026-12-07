import {
  AfterViewInit,
  Component,
  ElementRef,
  EventEmitter,
  Input,
  Output,
  ViewChild,
  computed,
  signal,
} from '@angular/core';
import { LottieIconComponent } from '../lottie-icon/lottie-icon.component';

/** Um nível da trilha = uma trilha jogável (PD-3.1). */
export interface TrailLevel {
  label: string;
  emoji: string;
  /** XP total que desbloqueia este nível (0 = sempre liberado). */
  unlockXp: number;
  /** Id da trilha (deep-link para /trilha). */
  trilhaId: string;
}

interface NodeLayout {
  i: number;
  label: string;
  trilhaId: string;
  /** Número sequencial contínuo (grande = 1, 5, 9…; conta grandes + subníveis). */
  num: number;
  x: number;
  y: number;
  state: 'done' | 'current' | 'locked';
}

interface SubDot {
  x: number;
  y: number;
  /** Número sequencial contínuo (subníveis 2,3,4 · 6,7,8 · …). */
  num: number;
  state: 'done' | 'active' | 'empty';
}

interface TrailSegment {
  d: string;
  kind: 'flow' | 'done' | 'locked';
  /** % do vão preenchido (0..100): até a posição ATUAL do usuário, não até o próximo nó grande. */
  fillPct: number;
}

/**
 * Trilha de progresso (Início). Cada nó é uma trilha jogável, desbloqueada por XP; entre dois nós
 * há {@link SUB} subníveis (degraus estilo Duolingo) que preenchem conforme o XP sobe — em tempo
 * real (o XP é um @Input ligado ao perfil vivo). Concluir um subnível/nível dispara um pulso, e o
 * subnível ativo mostra o quanto falta preenchendo aos poucos. Nós são clicáveis (→ /trilha).
 */
@Component({
  selector: 'app-trail',
  standalone: true,
  imports: [LottieIconComponent],
  templateUrl: './trail.component.html',
  styleUrl: './trail.component.scss',
})
export class TrailComponent implements AfterViewInit {
  @ViewChild('wrap', { static: true }) wrap!: ElementRef<HTMLDivElement>;

  private levelsSig = signal<TrailLevel[]>([]);
  private xpSig = signal(0);
  protected readonly pulse = signal(false);

  @Input({ required: true }) set levels(value: TrailLevel[]) {
    this.levelsSig.set(value ?? []);
    queueMicrotask(() => this.scrollToCurrent());
  }
  get levels(): TrailLevel[] {
    return this.levelsSig();
  }

  /** XP total do usuário (ligar ao perfil vivo p/ atualização em tempo real). */
  @Input() set xp(value: number) {
    const prev = this.xpSig();
    const next = value ?? 0;
    this.xpSig.set(next);
    // Avançou de nó (grande ou subnível)? dispara o pulso de celebração.
    if (next > prev && this.posAt(next) > this.posAt(prev)) this.firePulse();
    queueMicrotask(() => this.scrollToCurrent());
  }

  @Input() celebrate = false;

  /** Clique num nó — emite o id da trilha para navegação. */
  @Output() levelClick = new EventEmitter<string>();

  readonly SUB = 3; // subníveis entre dois nós grandes
  readonly STEP = 520; // vão largo entre matérias — mais "trilha", degraus bem espaçados
  readonly PAD_X = 84;
  readonly H = 330;
  readonly NODE = 64;
  // Linhas do zigue-zague — amplitude vertical acompanha o passo p/ a curva não achatar.
  readonly Y_TOP = 108;
  readonly Y_BOT = 232;

  /** Número sequencial contínuo do nó grande i (1, 5, 9, …). */
  private bigNum(i: number): number {
    return i * (this.SUB + 1) + 1;
  }

  get W(): number {
    const n = this.levelsSig().length;
    return Math.max(880, this.PAD_X * 2 + Math.max(0, n - 1) * this.STEP);
  }

  /** Passo de XP entre níveis (= tamanho do nível); base para os subníveis. */
  readonly step = computed(() => {
    const l = this.levelsSig();
    return l.length >= 2 ? Math.max(1, l[1].unlockXp - l[0].unlockXp) : 100;
  });

  /** XP por nó (grande OU subnível): o vão de um nível é dividido em SUB+1 passos iguais. */
  private per(): number {
    return this.step() / (this.SUB + 1);
  }

  /** Maior índice achatado (0-based) — o último nó grande. */
  private maxFlat(): number {
    return Math.max(0, (this.levelsSig().length - 1) * (this.SUB + 1));
  }

  /** Índice achatado (0-based) do nó ATUAL para um dado XP: conta grandes + subníveis. */
  private posAt(xp: number): number {
    if (this.levelsSig().length === 0) return -1;
    return Math.min(this.maxFlat(), Math.max(0, Math.floor(Math.max(0, xp) / this.per())));
  }

  /** Posição atual do usuário na trilha (nó grande OU subnível — subníveis contam como nível). */
  readonly currentPos = computed<number>(() => this.posAt(this.xpSig()));

  readonly layout = computed<NodeLayout[]>(() => {
    const l = this.levelsSig();
    const cur = this.currentPos();
    return l.map((lv, i) => {
      const flat = i * (this.SUB + 1);
      const state: NodeLayout['state'] = flat < cur ? 'done' : flat === cur ? 'current' : 'locked';
      return {
        i, label: lv.label, trilhaId: lv.trilhaId, num: this.bigNum(i),
        x: this.PAD_X + i * this.STEP, y: i % 2 === 0 ? this.Y_TOP : this.Y_BOT, state,
      };
    });
  });

  readonly segments = computed<TrailSegment[]>(() => {
    const nodes = this.layout();
    const step = this.step();
    const xp = this.xpSig();
    const segs: TrailSegment[] = [];
    for (let i = 0; i < nodes.length - 1; i++) {
      const a = nodes[i];
      const b = nodes[i + 1];
      const mx = (a.x + b.x) / 2;
      const d = `M ${a.x} ${a.y} C ${mx} ${a.y}, ${mx} ${b.y}, ${b.x} ${b.y}`;
      const f = Math.min(1, Math.max(0, (xp - i * step) / step));
      const kind: TrailSegment['kind'] = f >= 1 ? 'done' : f > 0 ? 'flow' : 'locked';
      segs.push({ d, kind, fillPct: Math.round(f * 1000) / 10 });
    }
    return segs;
  });

  /** Subníveis: mini-nós numerados; estado pela posição achatada (done/atual/travado). */
  readonly subDots = computed<SubDot[]>(() => {
    const nodes = this.layout();
    const cur = this.currentPos();
    const dots: SubDot[] = [];
    const segs = this.SUB + 1;
    for (let i = 0; i < nodes.length - 1; i++) {
      const a = nodes[i];
      const b = nodes[i + 1];
      const mx = (a.x + b.x) / 2;
      for (let k = 0; k < this.SUB; k++) {
        const t = (k + 1) / segs;
        const pt = this.bezier(t, a.x, a.y, mx, a.y, mx, b.y, b.x, b.y);
        const flat = i * segs + 1 + k;
        const state: SubDot['state'] = flat < cur ? 'done' : flat === cur ? 'active' : 'empty';
        dots.push({ x: pt.x, y: pt.y, num: this.bigNum(i) + k + 1, state });
      }
    }
    return dots;
  });

  /** Ponto (x,y) do nó ATUAL — grande ou subnível — onde vai o anel "você está aqui". */
  readonly currentPoint = computed<{ x: number; y: number; big: boolean } | null>(() => {
    const cur = this.currentPos();
    const nodes = this.layout();
    if (cur < 0 || nodes.length === 0) return null;
    const segs = this.SUB + 1;
    const gap = Math.floor(cur / segs);
    const within = cur % segs; // 0 = nó grande; 1..SUB = subnível
    if (within === 0 || gap >= nodes.length - 1) {
      const n = nodes[Math.min(gap, nodes.length - 1)];
      return { x: n.x, y: n.y, big: true };
    }
    const a = nodes[gap];
    const b = nodes[gap + 1];
    const mx = (a.x + b.x) / 2;
    const pt = this.bezier(within / segs, a.x, a.y, mx, a.y, mx, b.y, b.x, b.y);
    return { x: pt.x, y: pt.y, big: false };
  });

  /** Info ao vivo: número do nó atual e XP que falta para o PRÓXIMO nó (subnível ou nível). */
  readonly info = computed(() => {
    const cur = this.currentPos();
    if (cur < 0) return null;
    const atEnd = cur >= this.maxFlat();
    return {
      currentNum: cur + 1,
      xpToNext: atEnd ? 0 : Math.max(0, Math.ceil((cur + 1) * this.per() - this.xpSig())),
      atEnd,
    };
  });

  readonly sparks = computed(() => {
    const c = this.currentPoint();
    if (!c) return [] as { x: number; y: number }[];
    return [{ x: c.x - 44, y: c.y - 44 }, { x: c.x + 46, y: c.y - 30 }];
  });

  ngAfterViewInit(): void {
    this.scrollToCurrent();
  }

  onWheel(event: WheelEvent): void {
    const el = this.wrap?.nativeElement;
    if (!el || el.scrollWidth <= el.clientWidth) return;
    event.preventDefault();
    el.scrollLeft += event.deltaY + event.deltaX;
  }

  onNodeClick(node: NodeLayout): void {
    if (node.state === 'locked') return;
    this.levelClick.emit(node.trilhaId);
  }

  nodeText(node: NodeLayout): string {
    return String(node.num);
  }

  private firePulse(): void {
    this.pulse.set(true);
    setTimeout(() => this.pulse.set(false), 1100);
  }

  private bezier(t: number, x0: number, y0: number, x1: number, y1: number, x2: number, y2: number, x3: number, y3: number): { x: number; y: number } {
    const u = 1 - t;
    return {
      x: u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3,
      y: u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3,
    };
  }

  private scrollToCurrent(): void {
    const el = this.wrap?.nativeElement;
    const current = this.currentPoint();
    if (!el || !current) return;
    el.scrollLeft = Math.max(0, current.x - el.clientWidth / 2);
  }
}
