import { TestBed } from '@angular/core/testing';
import { ApplicationRef, signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AnalyticsService } from './analytics.service';
import { AuthService } from './auth.service';
import { ConsentService, CookieChoice } from './consent.service';
import { environment } from '../../../environments/environment';

/** Flusha os effects pendentes (zoneless): TestBed.tick() quando disponível. */
function flushEffects(): void {
  const tb = TestBed as unknown as { tick?: () => void };
  if (typeof tb.tick === 'function') tb.tick();
  else TestBed.inject(ApplicationRef).tick();
}

describe('AnalyticsService', () => {
  const url = `${environment.apiUrl}/events`;
  const choice = signal<CookieChoice | null>(null);
  let service: AnalyticsService;
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    choice.set(null);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: AuthService, useValue: { getAccessToken: () => null, isAuthenticated: () => false } },
        {
          provide: ConsentService,
          useValue: { choice, measurementAllowed: () => choice() === 'accepted' },
        },
      ],
    });
    service = TestBed.inject(AnalyticsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('não coleta nada sem o consentimento de medição', () => {
    service.track('plans_viewed', { from: 'perfil' }, '/planos');
    service.flush();

    http.expectNone(url);
    expect(localStorage.getItem('sapiamente_aid')).toBeNull();
  });

  it('com consentimento envia o lote com id anônimo, sessão e caminho sem query', () => {
    choice.set('accepted');
    service.track('plans_viewed', { from: 'score_locked' }, '/planos?from=score_locked');
    service.paywall('no_hearts');
    service.flush();

    const req = http.expectOne(url);
    expect(req.request.method).toBe('POST');
    const body = req.request.body;
    expect(body.anonymousId).toBeTruthy();
    expect(body.sessionId).toBeTruthy();
    expect(body.events.map((e: { name: string }) => e.name)).toEqual(['plans_viewed', 'paywall_shown']);
    expect(body.events[0].path).toBe('/planos');
    expect(body.events[1].props).toEqual({ reason: 'no_hearts' });
    req.flush({ accepted: 2 });
  });

  it('ignora telas do admin', () => {
    choice.set('accepted');
    service.track('page_view', undefined, '/admin/usuarios');
    service.flush();

    http.expectNone(url);
  });

  it('rejeitar depois de aceitar descarta a fila e apaga o id anônimo', () => {
    choice.set('accepted');
    service.track('page_view', undefined, '/simulados');
    localStorage.setItem('sapiamente_aid', 'id-antigo-123');

    choice.set('rejected');
    flushEffects();
    service.flush();

    http.expectNone(url);
    expect(localStorage.getItem('sapiamente_aid')).toBeNull();
  });
});
