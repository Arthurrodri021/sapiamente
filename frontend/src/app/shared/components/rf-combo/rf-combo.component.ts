import {
  Component,
  ElementRef,
  EventEmitter,
  HostListener,
  Input,
  Output,
  inject,
  signal,
} from '@angular/core';

export interface RfComboOption {
  value: string;
  label: string;
  /** Classe do pontinho de cor (easy/med/hard) — vazio = neutro. */
  dotClass?: string;
}

/**
 * Combo box customizada (Handoff Filtros da Roleta §2) — substitui o <select>
 * nativo para o menu seguir o padrão do app. Gatilho em pílula + listbox
 * estilizada; fecha ao clicar fora e no Esc; item ativo com check.
 */
@Component({
  selector: 'app-rf-combo',
  standalone: true,
  template: `
    <div class="rf-combo">
      <button type="button" class="rf-trigger" [class.open]="open()"
              aria-haspopup="listbox" [attr.aria-expanded]="open()"
              [attr.aria-label]="ariaLabel"
              (click)="toggle()">
        @if (selected()?.dotClass !== undefined) {
          <span class="rf-dot" [class]="'rf-dot ' + (selected()?.dotClass || '')"></span>
        }
        <span class="rf-value">{{ selected()?.label ?? '—' }}</span>
        <span class="rf-chev" [class.up]="open()" aria-hidden="true">▾</span>
      </button>

      @if (open()) {
        <ul class="rf-menu" role="listbox">
          @for (opt of options; track opt.value) {
            <li>
              <button type="button" class="rf-opt" role="option"
                      [class.on]="opt.value === value"
                      [attr.aria-selected]="opt.value === value"
                      (click)="select(opt)">
                @if (opt.dotClass !== undefined) {
                  <span class="rf-odot" [class]="'rf-odot ' + (opt.dotClass || '')"></span>
                }
                <span class="rf-opt-label">{{ opt.label }}</span>
                @if (opt.value === value) {
                  <span class="rf-check" aria-hidden="true">✓</span>
                }
              </button>
            </li>
          }
        </ul>
      }
    </div>
  `,
})
export class RfComboComponent {
  private host = inject(ElementRef<HTMLElement>);

  @Input({ required: true }) options: RfComboOption[] = [];
  @Input({ required: true }) value = '';
  @Input() ariaLabel = 'Selecionar';
  @Output() valueChange = new EventEmitter<string>();

  open = signal(false);

  selected = () => this.options.find(o => o.value === this.value) ?? null;

  toggle(): void {
    this.open.update(v => !v);
  }

  select(opt: RfComboOption): void {
    this.open.set(false);
    if (opt.value !== this.value) this.valueChange.emit(opt.value);
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (this.open() && !this.host.nativeElement.contains(event.target as Node)) {
      this.open.set(false);
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.open.set(false);
  }
}
