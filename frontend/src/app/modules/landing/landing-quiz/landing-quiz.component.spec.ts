import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { LandingQuizComponent } from './landing-quiz.component';

describe('LandingQuizComponent (minijogo da página inicial)', () => {
  function setup() {
    TestBed.configureTestingModule({
      imports: [LandingQuizComponent],
      providers: [provideRouter([])],
    });
    const fixture = TestBed.createComponent(LandingQuizComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const options = () => Array.from(el.querySelectorAll<HTMLButtonElement>('button.opt'));
    const click = (btn: HTMLElement | null | undefined) => {
      btn!.click();
      fixture.detectChanges();
    };
    const continueBtn = () => el.querySelector<HTMLButtonElement>('.feedback .lp-btn');
    return { fixture, el, options, click, continueBtn };
  }

  it('começa com 5 corações, ofensiva apagada e 0 pontos', () => {
    const { el } = setup();
    const counters = Array.from(el.querySelectorAll('.ctr b')).map(b => b.textContent?.trim());
    expect(counters).toEqual(['5', '0', '0']);
    expect(el.querySelector('.ctr.off')).not.toBeNull();
    expect(el.querySelector('.hint')?.textContent).toContain('Toque em uma alternativa');
  });

  it('acerto soma 10 pontos e bloqueia as alternativas', () => {
    const { el, options, click } = setup();
    click(options()[2]); // C) R$ 102,00
    expect(el.querySelector('.ctr.pts b')?.textContent?.trim()).toBe('10');
    expect(el.querySelector('.feedback.ok')?.textContent).toContain('Mandou bem!');
    expect(options().every(b => b.disabled)).toBe(true);
    expect(options()[2].getAttribute('data-state')).toBe('right');
  });

  it('erro tira 1 coração e mostra a resposta certa', () => {
    const { el, options, click } = setup();
    click(options()[0]);
    expect(el.querySelector('.ctr b')?.textContent?.trim()).toBe('4');
    expect(el.querySelector('.feedback.bad')?.textContent).toContain('Resposta certa: C) R$ 102,00');
    expect(options()[0].getAttribute('data-state')).toBe('wrong');
    expect(options()[2].getAttribute('data-state')).toBe('right');
  });

  it('termina a fase após 3 questões, acende a ofensiva e permite jogar de novo', () => {
    const { el, options, click, continueBtn } = setup();
    click(options()[2]); // Q1 certa
    click(continueBtn());
    click(options()[0]); // Q2 errada
    click(continueBtn());
    click(options()[2]); // Q3 certa
    expect(continueBtn()?.textContent).toContain('Ver resultado');
    click(continueBtn());

    expect(el.querySelector('.r-title')?.textContent).toContain('Fase concluída!');
    expect(el.querySelector('.r-sub')?.textContent).toContain('Você acertou 2 de 3 e fez 20 pontos.');
    expect(el.querySelector('.ctr.off')).toBeNull();
    expect(el.querySelector('a.lp-btn')?.getAttribute('href')).toBe('/auth/register');

    click(el.querySelector<HTMLButtonElement>('.again'));
    expect(el.querySelector('.statement')?.textContent).toContain('Uma loja vende');
    const counters = Array.from(el.querySelectorAll('.ctr b')).map(b => b.textContent?.trim());
    expect(counters).toEqual(['5', '0', '0']);
  });
});
