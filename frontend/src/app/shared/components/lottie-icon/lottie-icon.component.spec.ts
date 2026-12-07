import { TestBed, ComponentFixture } from '@angular/core/testing';
import { LottieIconComponent } from './lottie-icon.component';

const lottieMocks = vi.hoisted(() => {
  const animStub = {
    destroy: vi.fn(),
    play: vi.fn(),
    goToAndStop: vi.fn(),
    addEventListener: vi.fn(),
  };
  return { animStub, loadAnimation: vi.fn(() => animStub) };
});

vi.mock('lottie-web/build/player/lottie_light', () => ({
  default: { loadAnimation: lottieMocks.loadAnimation },
}));

/** Aguarda o import dinâmico do player resolver dentro de load(). */
async function flushAsync(): Promise<void> {
  await new Promise(resolve => setTimeout(resolve, 0));
}

describe('LottieIconComponent', () => {
  beforeEach(() => {
    lottieMocks.loadAnimation.mockClear();
    lottieMocks.animStub.destroy.mockClear();
    lottieMocks.animStub.goToAndStop.mockClear();
    lottieMocks.animStub.addEventListener.mockClear();
  });

  async function create(inputs: Partial<{ playing: boolean; loop: boolean; size: number }> = {}):
    Promise<ComponentFixture<LottieIconComponent>> {
    const fixture = TestBed.createComponent(LottieIconComponent);
    fixture.componentRef.setInput('src', 'assets/lottie/coin.json');
    for (const [key, value] of Object.entries(inputs)) {
      fixture.componentRef.setInput(key, value);
    }
    fixture.detectChanges(); // dispara ngAfterViewInit → load()
    await flushAsync();
    return fixture;
  }

  it('carrega a animação com renderer SVG e o path informado', async () => {
    await create();

    expect(lottieMocks.loadAnimation).toHaveBeenCalledTimes(1);
    expect(lottieMocks.loadAnimation).toHaveBeenCalledWith(expect.objectContaining({
      renderer: 'svg',
      path: 'assets/lottie/coin.json',
      loop: true,
      autoplay: true,
    }));
  });

  it('com playing=false não dá autoplay e congela no primeiro frame', async () => {
    await create({ playing: false });

    expect(lottieMocks.loadAnimation).toHaveBeenCalledWith(
      expect.objectContaining({ autoplay: false })
    );
    expect(lottieMocks.animStub.addEventListener)
      .toHaveBeenCalledWith('DOMLoaded', expect.any(Function));
  });

  it('troca de src recarrega a animação destruindo a anterior', async () => {
    const fixture = await create();

    fixture.componentRef.setInput('src', 'assets/lottie/trophy.json');
    fixture.detectChanges();
    await flushAsync();

    expect(lottieMocks.animStub.destroy).toHaveBeenCalled();
    expect(lottieMocks.loadAnimation).toHaveBeenCalledTimes(2);
    expect(lottieMocks.loadAnimation).toHaveBeenLastCalledWith(
      expect.objectContaining({ path: 'assets/lottie/trophy.json' })
    );
  });

  it('alternar playing pausa/retoma a animação existente', async () => {
    const fixture = await create();

    fixture.componentRef.setInput('playing', false);
    fixture.detectChanges();
    expect(lottieMocks.animStub.goToAndStop).toHaveBeenCalledWith(0, true);

    fixture.componentRef.setInput('playing', true);
    fixture.detectChanges();
    expect(lottieMocks.animStub.play).toHaveBeenCalled();
  });

  it('destrói a animação no ngOnDestroy', async () => {
    const fixture = await create();

    fixture.destroy();

    expect(lottieMocks.animStub.destroy).toHaveBeenCalled();
  });
});
