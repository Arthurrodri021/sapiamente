import { of } from 'rxjs';
import { leaveExamGuard, CanLeave } from './leave-exam.guard';

describe('leaveExamGuard', () => {
  const run = (c: CanLeave | null) =>
    (leaveExamGuard as any)(c, null, null, null);

  it('libera quando a tela não implementa canLeave', () => {
    expect(run(null)).toBe(true);
  });

  it('delega a decisão para a tela', () => {
    expect(run({ canLeave: () => false })).toBe(false);
    const obs = of(true);
    expect(run({ canLeave: () => obs })).toBe(obs);
  });
});
