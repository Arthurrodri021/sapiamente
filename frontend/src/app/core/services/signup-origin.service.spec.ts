import { TestBed } from '@angular/core/testing';
import { SignupOriginService } from './signup-origin.service';

describe('SignupOriginService', () => {
  let service: SignupOriginService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({});
    service = TestBed.inject(SignupOriginService);
  });

  it('guarda os parâmetros utm_* do link', () => {
    service.capture('?utm_source=tiktok&utm_medium=social&utm_campaign=enem-30s', '');
    expect(service.get()).toEqual({ source: 'tiktok', medium: 'social', campaign: 'enem-30s', referrer: null });
  });

  it('sem utm, grava o site de referência externo', () => {
    service.capture('', 'https://www.instagram.com/p/abc');
    expect(service.get()?.referrer).toBe('https://www.instagram.com/p/abc');
    expect(service.get()?.source).toBeNull();
  });

  it('ignora referência do retorno do login Google e do próprio site', () => {
    service.capture('', 'https://accounts.google.com/o/oauth2');
    service.capture('', 'https://sapiamente.com/planos');
    expect(service.get()).toBeUndefined();
  });

  it('visita sem utm não apaga a campanha guardada; nova campanha substitui', () => {
    service.capture('?utm_source=tiktok', '');
    service.capture('', 'https://www.google.com/');
    expect(service.get()?.source).toBe('tiktok');

    service.capture('?utm_source=youtube&utm_campaign=shorts', '');
    expect(service.get()?.source).toBe('youtube');
    expect(service.get()?.campaign).toBe('shorts');
  });

  it('expira depois de 30 dias', () => {
    localStorage.setItem('signup_origin', JSON.stringify({ source: 'tiktok', at: Date.now() - 31 * 24 * 3600 * 1000 }));
    expect(service.get()).toBeUndefined();
  });

  it('clear remove a origem', () => {
    service.capture('?utm_source=tiktok', '');
    service.clear();
    expect(service.get()).toBeUndefined();
  });
});
