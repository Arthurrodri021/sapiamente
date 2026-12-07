import { TestBed, ComponentFixture } from '@angular/core/testing';
import { AnimatedEmojiComponent } from './animated-emoji.component';

const lottieMocks = vi.hoisted(() => {
  const listeners: Record<string, () => void> = {};
  const animStub = {
    totalFrames: 198,
    destroy: vi.fn(),
    goToAndStop: vi.fn(),
    playSegments: vi.fn(),
    addEventListener: vi.fn((name: string, cb: () => void) => { listeners[name] = cb; }),
  };
  return { animStub, listeners, loadAnimation: vi.fn((_opts: Record<string, unknown>) => animStub) };
});

vi.mock('lottie-web/build/player/lottie_light', () => ({
  default: { loadAnimation: lottieMocks.loadAnimation },
}));

/** Aguarda o import dinâmico + fetch do JSON dentro de load(). */
async function flushAsync(): Promise<void> {
  for (let i = 0; i < 4; i++) await new Promise(resolve => setTimeout(resolve, 0));
}

describe('AnimatedEmojiComponent', () => {
  let fetchMock: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    lottieMocks.loadAnimation.mockClear();
    lottieMocks.animStub.goToAndStop.mockClear();
    lottieMocks.animStub.playSegments.mockClear();
    for (const k of Object.keys(lottieMocks.listeners)) delete lottieMocks.listeners[k];
    fetchMock = vi.fn(async () => ({ ok: true, status: 200, json: async () => ({ v: '5.8.1' }) }));
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => vi.unstubAllGlobals());

  async function create(inputs: Record<string, unknown>): Promise<ComponentFixture<AnimatedEmojiComponent>> {
    const fixture = TestBed.createComponent(AnimatedEmojiComponent);
    for (const [key, value] of Object.entries(inputs)) fixture.componentRef.setInput(key, value);
    fixture.detectChanges();
    await flushAsync();
    fixture.detectChanges();
    return fixture;
  }

  const lastOptions = () => lottieMocks.loadAnimation.mock.calls.at(-1)![0];

  it('❤️ usa o coração do Noto, em loop e tocando', async () => {
    await create({ code: '2764_fe0f', size: 22 });
    expect(fetchMock).toHaveBeenCalledWith('assets/lottie/red-heart.json');
    expect(lastOptions()).toMatchObject({ renderer: 'svg', loop: true, autoplay: true });
  });

  it('💔 parado ([playing]=false) mostra o coração já partido (quadro 40)', async () => {
    await create({ code: '1f494', playing: false });
    expect(fetchMock).toHaveBeenCalledWith('assets/lottie/broken-heart.json');
    expect(lastOptions()).toMatchObject({ autoplay: false });
    lottieMocks.listeners['DOMLoaded']();
    expect(lottieMocks.animStub.goToAndStop).toHaveBeenCalledWith(40, true);
  });

  it('[segment] toca só o trecho, uma vez, sem loop', async () => {
    await create({ code: '1f494', segment: [0, 110] });
    expect(lastOptions()).toMatchObject({ loop: false, autoplay: false });
    lottieMocks.listeners['DOMLoaded']();
    expect(lottieMocks.animStub.playSegments).toHaveBeenCalledWith([0, 110], true);
  });

  it('se o JSON não carregar, mostra a imagem de reserva', async () => {
    fetchMock.mockImplementation(async () => ({ ok: false, status: 404, json: async () => ({}) }));
    const fixture = await create({ code: '1f494', size: 46 });
    expect(lottieMocks.loadAnimation).not.toHaveBeenCalled();
    const img = fixture.nativeElement.querySelector('img') as HTMLImageElement;
    expect(img.getAttribute('src')).toBe('assets/lottie/broken-heart.webp');
  });

  it('é decorativo (aria-hidden)', async () => {
    const fixture = await create({ code: '2764_fe0f' });
    expect(fixture.nativeElement.getAttribute('aria-hidden')).toBe('true');
  });
});
