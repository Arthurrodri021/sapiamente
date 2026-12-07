import { TestBed, ComponentFixture } from '@angular/core/testing';
import { MedalIconComponent } from './medal-icon.component';
import { MEDAL_LOTTIE_CODES } from './medal-codes';

const lottieMocks = vi.hoisted(() => {
  const animStub = { destroy: vi.fn(), play: vi.fn(), goToAndStop: vi.fn(), addEventListener: vi.fn() };
  return { animStub, loadAnimation: vi.fn(() => animStub) };
});

vi.mock('lottie-web/build/player/lottie_light', () => ({
  default: { loadAnimation: lottieMocks.loadAnimation },
}));

async function flushAsync(): Promise<void> {
  await new Promise(resolve => setTimeout(resolve, 0));
}

describe('MedalIconComponent', () => {
  beforeEach(() => lottieMocks.loadAnimation.mockClear());

  async function create(inputs: Record<string, unknown>): Promise<ComponentFixture<MedalIconComponent>> {
    const fixture = TestBed.createComponent(MedalIconComponent);
    for (const [key, value] of Object.entries(inputs)) fixture.componentRef.setInput(key, value);
    fixture.detectChanges();
    await flushAsync();
    return fixture;
  }

  it('cobre as 25 conquistas do seed com animação própria', () => {
    expect(MEDAL_LOTTIE_CODES.size).toBe(25);
    expect(MEDAL_LOTTIE_CODES.has('decolagem')).toBe(true);
  });

  it('usa a animação Lottie da medalha pelo código', async () => {
    const fixture = await create({ code: 'decolagem', icon: '🚀', size: 40 });

    expect(fixture.nativeElement.querySelector('app-lottie-icon')).toBeTruthy();
    expect(fixture.nativeElement.textContent).not.toContain('🚀');
    expect(lottieMocks.loadAnimation).toHaveBeenCalledWith(
      expect.objectContaining({ path: 'assets/lottie/medals/decolagem.json', autoplay: true }));
  });

  it('medalha bloqueada fica congelada e em cinza', async () => {
    const fixture = await create({ code: 'genio', icon: '🧠', locked: true });

    expect(lottieMocks.loadAnimation).toHaveBeenCalledWith(expect.objectContaining({ autoplay: false }));
    expect(fixture.nativeElement.querySelector('.lottie-host.gray')).toBeTruthy();
  });

  it('conquista sem animação cai no emoji do backend', async () => {
    const fixture = await create({ code: 'conquista_nova', icon: '🦄', size: 30, locked: true });

    expect(fixture.nativeElement.querySelector('app-lottie-icon')).toBeNull();
    const emoji: HTMLElement = fixture.nativeElement.querySelector('.medal-icon-emoji');
    expect(emoji.textContent).toContain('🦄');
    expect(emoji.classList).toContain('gray');
    expect(lottieMocks.loadAnimation).not.toHaveBeenCalled();
  });

  it('sem código (ex.: cartão antigo do placar) usa o emoji', async () => {
    const fixture = await create({ code: undefined, icon: '🏅' });

    expect(fixture.nativeElement.querySelector('.medal-icon-emoji')?.textContent).toContain('🏅');
  });
});
