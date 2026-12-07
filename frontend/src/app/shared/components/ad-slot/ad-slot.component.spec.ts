import { TestBed } from '@angular/core/testing';
import { AdSlotComponent } from './ad-slot.component';
import { signal } from '@angular/core';
import { AdsService } from '../../../core/services/ads.service';
import { AdsConfigService } from '../../../core/services/ads-config.service';

describe('AdSlotComponent', () => {
  function setup(adsStub: Partial<AdsService>, formats = { banner: true, sidebar: true, vignette: true }) {
    const cfgStub = {
      banner: signal(formats.banner),
      sidebar: signal(formats.sidebar),
      vignette: signal(formats.vignette),
    };
    TestBed.configureTestingModule({
      imports: [AdSlotComponent],
      providers: [
        { provide: AdsService, useValue: adsStub },
        { provide: AdsConfigService, useValue: cfgStub },
      ],
    });
    return TestBed.createComponent(AdSlotComponent);
  }

  it('mostra placeholder quando o AdSense está desabilitado (sem client id)', () => {
    const fixture = setup({ enabled: false, clientId: '', loadScript: () => {}, push: () => {} } as AdsService);
    fixture.componentInstance.slot = 'abc';
    fixture.componentInstance.width = 728;
    fixture.componentInstance.height = 90;
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('ins.adsbygoogle')).toBeNull();
    expect(el.querySelector('.ad-fill')).not.toBeNull();
    expect(el.querySelector('.ad-placeholder')?.textContent).toContain('728 × 90');
  });

  it('placeholder cai para "Espaço publicitário" quando não há tamanho fixo', () => {
    const fixture = setup({ enabled: false, clientId: '', loadScript: () => {}, push: () => {} } as AdsService);
    fixture.detectChanges();
    expect(fixture.componentInstance.placeholderLabel).toBe('Espaço publicitário');
  });

  it('renderiza o <ins> real e faz push quando habilitado E há slot', async () => {
    let pushed = 0, loaded = 0;
    const fixture = setup({
      enabled: true, clientId: 'ca-pub-123',
      loadScript: () => { loaded++; }, push: () => { pushed++; },
    } as AdsService);
    fixture.componentInstance.slot = '9999';
    fixture.componentInstance.width = 728;
    fixture.componentInstance.height = 90;
    fixture.detectChanges();
    const ins = fixture.nativeElement.querySelector('ins.adsbygoogle') as HTMLElement;
    expect(ins).not.toBeNull();
    expect(ins.getAttribute('data-ad-client')).toBe('ca-pub-123');
    expect(ins.getAttribute('data-ad-slot')).toBe('9999');
    await new Promise(r => setTimeout(r)); // push roda após o render
    expect(loaded).toBe(1);
    expect(pushed).toBe(1);
  });

  it('mesmo habilitado, sem slot id cai no placeholder (não renderiza <ins>)', () => {
    const fixture = setup({ enabled: true, clientId: 'ca-pub-123', loadScript: () => {}, push: () => {} } as AdsService);
    fixture.componentInstance.slot = '';
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('ins.adsbygoogle')).toBeNull();
    expect(fixture.nativeElement.querySelector('.ad-fill')).not.toBeNull();
  });

  it('formato desligado no admin: não renderiza nada e esconde o host', () => {
    const fixture = setup(
      { enabled: true, clientId: 'ca-pub-123', loadScript: () => {}, push: () => {} } as AdsService,
      { banner: false, sidebar: true, vignette: true },
    );
    fixture.componentInstance.slot = '9999';
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.ad-slot')).toBeNull();
    expect(el.style.display).toBe('none');
  });

  it('cada formato segue o seu próprio liga-desliga (kind)', () => {
    const fixture = setup(
      { enabled: false, clientId: '', loadScript: () => {}, push: () => {} } as AdsService,
      { banner: false, sidebar: true, vignette: true },
    );
    fixture.componentInstance.kind = 'sidebar';
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ad-slot')).not.toBeNull();
  });
});
