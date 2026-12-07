import { TrailComponent, TrailLevel } from './trail.component';

/** Níveis com passo de 100 XP (unlockXp = i*100). */
function levels(n: number): TrailLevel[] {
  return Array.from({ length: n }, (_, i) => ({
    label: `Trilha ${i + 1}`,
    emoji: '📘',
    unlockXp: i * 100,
    trilhaId: `t${i}`,
  }));
}

function create(n: number, xp: number): TrailComponent {
  const comp = new TrailComponent();
  comp.levels = levels(n);
  comp.xp = xp;
  return comp;
}

// Modelo: SUB=3 → cada vão de 100 XP tem 4 passos (25 XP/nó). Sequência achatada de nós
// (grandes + subníveis); a posição atual é floor(xp/25). create(5,250) → currentPos=10.
describe('TrailComponent (nós grandes + subníveis por posição achatada)', () => {
  it('nós grandes: done/current/locked pela posição achatada (XP)', () => {
    const comp = create(5, 250); // currentPos=10 (um subnível do vão 2)
    // matéria 3 (índice 2) já foi ULTRAPASSADA → done (o usuário está num subnível adiante)
    expect(comp.layout().map(n => n.state)).toEqual(['done', 'done', 'done', 'locked', 'locked']);
    expect(comp.currentPos()).toBe(10);
  });

  it('layout em zigue-zague com passo de 520px', () => {
    const comp = create(5, 0);
    const layout = comp.layout();
    expect(layout[0].x).toBe(84);
    expect(layout[1].x - layout[0].x).toBe(520);
    expect(layout.map(n => n.y)).toEqual([108, 232, 108, 232, 108]);
  });

  it('numeração contínua: grandes 1,5,9… e subníveis 2,3,4 · 6,7,8', () => {
    const comp = create(3, 0);
    expect(comp.layout().map(n => n.num)).toEqual([1, 5, 9]);
    expect(comp.subDots().map(d => d.num)).toEqual([2, 3, 4, 6, 7, 8]);
  });

  it('segmentos preenchem só até a posição atual (fillPct), não até o próximo nó grande', () => {
    const comp = create(5, 250);
    expect(comp.segments().map(s => s.kind)).toEqual(['done', 'done', 'flow', 'locked']);
    expect(comp.segments().map(s => s.fillPct)).toEqual([100, 100, 50, 0]);
  });

  it('3 subníveis por segmento; estado pela posição achatada', () => {
    const comp = create(5, 250); // currentPos=10
    const dots = comp.subDots();
    expect(dots.length).toBe(12); // 3 por vão × 4 vãos
    // vão 2 = dots[6..8]: concluído, ATUAL, travado
    expect(dots.slice(6, 9).map(d => d.state)).toEqual(['done', 'active', 'empty']);
    expect(dots.slice(0, 6).every(d => d.state === 'done')).toBe(true);
    expect(dots.slice(9, 12).every(d => d.state === 'empty')).toBe(true);
  });

  it('o anel "você está aqui" vai ao nó EXATO — subnível ou grande', () => {
    const comp = create(5, 250);
    expect(comp.currentPos()).toBe(10);
    expect(comp.currentPoint()?.big).toBe(false); // está num subnível
    comp.xp = 300; // exatamente na matéria 4 (unlockXp 300) → nó grande
    expect(comp.currentPos()).toBe(12);
    expect(comp.currentPoint()?.big).toBe(true);
  });

  it('info ao vivo: número do nó atual e XP p/ o próximo nó', () => {
    const comp = create(5, 250);
    const f = comp.info();
    expect(f?.currentNum).toBe(11);  // nó 11 (subnível)
    expect(f?.xpToNext).toBe(25);    // 275 − 250
    expect(f?.atEnd).toBe(false);
  });

  it('mudar o XP move a posição em tempo real (subnível → nó grande)', () => {
    const comp = create(5, 250);
    expect(comp.currentPos()).toBe(10);
    comp.xp = 300;
    expect(comp.layout().map(n => n.state)).toEqual(['done', 'done', 'done', 'current', 'locked']);
    expect(comp.currentPos()).toBe(12);
  });

  it('nodeText usa o número sequencial do nó grande (1, 5, 9…)', () => {
    const comp = create(3, 250);
    expect(comp.nodeText(comp.layout()[0])).toBe('1');
    expect(comp.nodeText(comp.layout()[1])).toBe('5');
    expect(comp.nodeText(comp.layout()[2])).toBe('9');
  });

  it('clique num nó desbloqueado emite o id da trilha; travado não emite', () => {
    const comp = create(5, 250);
    const emitted: string[] = [];
    comp.levelClick.subscribe(id => emitted.push(id));
    comp.onNodeClick(comp.layout()[0]); // done
    comp.onNodeClick(comp.layout()[3]); // locked → ignorado
    expect(emitted).toEqual(['t0']);
  });

  it('faíscas ao redor do nó atual', () => {
    expect(create(3, 250).sparks().length).toBe(2);
  });

  it('último nó desbloqueado é a fronteira e marca fim (nível máximo)', () => {
    const comp = create(2, 500); // unlockXp 0,100; xp muito além
    expect(comp.currentPos()).toBe(4);       // último nó grande (flat 4)
    expect(comp.info()?.atEnd).toBe(true);
    expect(comp.info()?.xpToNext).toBe(0);
  });

  it('lista vazia: sem layout/segmentos/atual, canvas mínimo de 880', () => {
    const comp = create(0, 0);
    expect(comp.layout()).toEqual([]);
    expect(comp.segments()).toEqual([]);
    expect(comp.currentPoint()).toBeNull();
    expect(comp.sparks()).toEqual([]);
    expect(comp.W).toBe(880);
  });

  it('canvas cresce com muitos níveis (rolagem horizontal)', () => {
    const comp = create(10, 0);
    expect(comp.layout().length).toBe(10);
    expect(comp.layout()[9].x).toBe(84 + 9 * 520);
    expect(comp.W).toBe(84 * 2 + 9 * 520);
  });
});
