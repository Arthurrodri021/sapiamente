import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { VignetteService } from './vignette.service';
import { AdsConfigService } from './ads-config.service';
import { UserService } from './user.service';

describe('VignetteService', () => {
  function setup(plan: string | null, vignetteOn = true) {
    TestBed.configureTestingModule({
      providers: [
        { provide: AdsConfigService, useValue: { vignette: signal(vignetteOn) } },
        { provide: UserService, useValue: { currentProfile: signal(plan === null ? null : { plan }) } },
      ],
    });
    return TestBed.inject(VignetteService);
  }

  it('Free com vinheta ligada: abre e só segue o fluxo ao fechar', async () => {
    const svc = setup('free');
    let done = false;
    const p = svc.show('trilha').then(ok => { done = ok; });
    expect(svc.current()?.placement).toBe('trilha');
    await Promise.resolve();
    expect(done).toBe(false);

    svc.close();
    await p;
    expect(done).toBe(true);
    expect(svc.current()).toBeNull();
  });

  it('sair pelo link do Premium resolve false (quem chamou não segue)', async () => {
    const svc = setup('free');
    const p = svc.show('challengeStart');
    svc.close(false);
    expect(await p).toBe(false);
  });

  it('Premium nunca vê vinheta', async () => {
    const svc = setup('premium-monthly');
    expect(await svc.show('simuladoStart')).toBe(true);
    expect(svc.current()).toBeNull();
  });

  it('formato desligado no admin: não abre', async () => {
    const svc = setup('free', false);
    expect(await svc.show('trilha')).toBe(true);
    expect(svc.current()).toBeNull();
  });

  it('visitante sem login: não abre', async () => {
    const svc = setup(null);
    expect(await svc.show('trilha')).toBe(true);
    expect(svc.current()).toBeNull();
  });
});
