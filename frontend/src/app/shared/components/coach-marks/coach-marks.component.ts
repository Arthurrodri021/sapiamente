import {
  AfterViewInit, Component, EventEmitter, HostListener, Input, OnDestroy, Output,
  computed, signal,
} from '@angular/core';
import { CommonModule } from '@angular/common';

export interface CoachStep {
  /** Seletor CSS do elemento a destacar. Vazio/ausente → balão centralizado (sem spotlight). */
  target?: string;
  title: string;
  text: string;
}

interface Rect { top: number; left: number; width: number; height: number; }

/**
 * Tutorial guiado por "coach-marks" (spotlight): escurece a tela, recorta o elemento-alvo
 * e mostra um balão com título/texto + navegação (anterior/próximo/pular). Reutilizável.
 */
@Component({
  selector: 'app-coach-marks',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './coach-marks.component.html',
  styleUrl: './coach-marks.component.scss',
})
export class CoachMarksComponent implements AfterViewInit, OnDestroy {
  @Input({ required: true }) steps: CoachStep[] = [];
  @Output() done = new EventEmitter<void>();

  protected readonly index = signal(0);
  protected readonly rect = signal<Rect | null>(null);

  protected readonly step = computed(() => this.steps[this.index()] ?? null);
  protected readonly isLast = computed(() => this.index() >= this.steps.length - 1);

  ngAfterViewInit(): void {
    // Aguarda o layout estabilizar antes de medir o alvo.
    setTimeout(() => this.locate(), 60);
  }

  ngOnDestroy(): void { /* nada a limpar além dos listeners de host */ }

  @HostListener('window:resize')
  @HostListener('window:scroll')
  onViewportChange(): void {
    this.locate();
  }

  protected next(): void {
    if (this.isLast()) { this.finish(); return; }
    this.index.update(i => i + 1);
    this.locate();
  }

  protected prev(): void {
    if (this.index() === 0) return;
    this.index.update(i => i - 1);
    this.locate();
  }

  protected finish(): void {
    this.done.emit();
  }

  /** Posição do balão: abaixo do alvo, ou acima se não couber; centralizado quando sem alvo. */
  protected balloonStyle(): Record<string, string> {
    const r = this.rect();
    if (!r) {
      return { top: '50%', left: '50%', transform: 'translate(-50%, -50%)' };
    }
    const below = r.top + r.height + 14;
    const spaceBelow = window.innerHeight - (r.top + r.height);
    const left = Math.min(Math.max(12, r.left), window.innerWidth - 340);
    if (spaceBelow < 200 && r.top > 220) {
      return { top: (r.top - 14) + 'px', left: left + 'px', transform: 'translateY(-100%)' };
    }
    return { top: below + 'px', left: left + 'px' };
  }

  protected spotlightStyle(): Record<string, string> {
    const r = this.rect();
    if (!r) return { display: 'none' };
    const pad = 8;
    return {
      top: (r.top - pad) + 'px',
      left: (r.left - pad) + 'px',
      width: (r.width + pad * 2) + 'px',
      height: (r.height + pad * 2) + 'px',
    };
  }

  private locate(): void {
    const s = this.step();
    if (!s || !s.target) { this.rect.set(null); return; }
    const el = document.querySelector(s.target) as HTMLElement | null;
    if (!el) { this.rect.set(null); return; }
    el.scrollIntoView({ block: 'center', behavior: 'smooth' });
    // Mede após o scroll iniciar (aproximação suficiente para o spotlight).
    setTimeout(() => {
      const b = el.getBoundingClientRect();
      this.rect.set({ top: b.top, left: b.left, width: b.width, height: b.height });
    }, 120);
  }
}
