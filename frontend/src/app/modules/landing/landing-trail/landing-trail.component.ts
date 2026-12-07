import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AnimatedEmojiComponent } from '../../../shared/components/animated-emoji/animated-emoji.component';

interface Phase {
  icon: string;
  short: string;
  emoji: string;
  title: string;
  text: string;
}

/** Deslocamento horizontal (px) de cada nó do mapa — multiplicado por 0.6 no mobile (CSS). */
const OFFSETS = [0, 70, 100, 70, 0, -70];

const PHASES: Phase[] = [
  { icon: 'tune', short: 'Escolha o simulado', emoji: '1f3af', title: 'Escolha o simulado',
    text: 'Por matéria, área ou banca. Para concursos, ENEM e vestibulares.' },
  { icon: 'timer', short: 'Responda no tempo', emoji: '23f0', title: 'Responda com tempo de prova',
    text: 'O cronômetro roda como no dia, para você treinar o ritmo.' },
  { icon: 'insights', short: 'Veja sua nota', emoji: '1f929', title: 'Veja o resultado na hora',
    text: 'Acertos e tempo ao terminar. No ENEM, a nota TRI por área e no total, sem calculadora externa.' },
  { icon: 'redeem', short: 'Resgate prêmios', emoji: '1f381', title: 'Ganhe premiações diárias',
    text: 'Entre todo dia e resgate moedas, corações, power-ups e até um simulado grátis no calendário de recompensas.' },
  { icon: 'face', short: 'Monte seu perfil', emoji: '1f60e', title: 'Personalize seu perfil',
    text: 'Escolha seu ícone, ganhe novos no prêmio diário e acompanhe seu nível conforme avança.' },
  { icon: 'emoji_events', short: 'Suba na liga', emoji: '1f3c6', title: 'Suba na liga',
    text: 'O XP das trilhas, simulados e desafios conta para o ranking da semana. Termine no topo e suba de divisão.' },
];

/** Calendário de recompensas real: Seg = dia 1 … Dom = dia 7 (voucher de simulado no domingo). */
const CALENDAR = [
  { day: 'Seg', prize: 'Moedas', state: 'done' },
  { day: 'Ter', prize: 'Moedas', state: 'today' },
  { day: 'Qua', prize: 'Ícone', state: 'locked' },
  { day: 'Qui', prize: 'Power-up', state: 'locked' },
  { day: 'Sex', prize: 'Coração', state: 'locked' },
  { day: 'Sáb', prize: 'Moedas', state: 'locked' },
  { day: 'Dom', prize: 'Simulado grátis', state: 'chest' },
] as const;

const AVATARS = ['sapo', 'coruja', 'gato', 'cachorro', 'capivara'];

/**
 * Mapa "Seu caminho na Sapiamente": 6 fases clicáveis + painel explicando cada parte do produto.
 * Conteúdo ilustrativo e estático (sem API).
 */
@Component({
  selector: 'app-landing-trail',
  standalone: true,
  imports: [RouterLink, AnimatedEmojiComponent],
  templateUrl: './landing-trail.component.html',
  styleUrl: './landing-trail.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LandingTrailComponent {
  protected readonly phases = PHASES;
  protected readonly offsets = OFFSETS;
  protected readonly calendar = CALENDAR;
  protected readonly avatars = AVATARS;
  protected readonly enemAreas = [
    { name: 'Linguagens', score: '712,6' },
    { name: 'Humanas', score: '745,1' },
    { name: 'Natureza', score: '701,9' },
    { name: 'Matemática', score: '753,8' },
  ];
  protected readonly ranking = [
    { pos: 1, name: 'Lia', pts: '1.240' },
    { pos: 2, name: 'Rafa', pts: '1.185' },
    { pos: 3, name: 'Você', pts: '1.090', me: true },
    { pos: 4, name: 'Bia', pts: '975' },
  ];

  protected readonly selected = signal(0);
  protected readonly avatar = signal('sapo');
  protected readonly phase = computed(() => PHASES[this.selected()]);
  protected readonly isLast = computed(() => this.selected() === PHASES.length - 1);

  protected nodeState(i: number): 'done' | 'current' | 'locked' {
    const s = this.selected();
    return i < s ? 'done' : i === s ? 'current' : 'locked';
  }

  /** Pontos entre o nó i e o i+1, a 1/3 e 2/3 do caminho. */
  protected dotOffsets(i: number): number[] {
    const a = OFFSETS[i];
    const b = OFFSETS[i + 1];
    return [a + (b - a) / 3, a + (2 * (b - a)) / 3];
  }

  protected select(i: number): void {
    this.selected.set(i);
  }

  protected prev(): void {
    this.selected.update(i => Math.max(0, i - 1));
  }

  protected next(): void {
    this.selected.update(i => Math.min(PHASES.length - 1, i + 1));
  }
}
