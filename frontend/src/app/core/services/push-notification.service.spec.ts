import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { PUSH_SW_PATH, PushNotificationService, urlBase64ToUint8Array } from './push-notification.service';
import { environment } from '../../../environments/environment';

const BASE = `${environment.apiUrl}/push`;
const SUB_JSON = { endpoint: 'https://fcm.googleapis.com/fcm/send/abc', keys: { p256dh: 'p', auth: 'a' } };

/** Mocks das APIs do navegador (Notification, PushManager, navigator.serviceWorker). */
function installBrowserMocks(opts: { permission?: NotificationPermission; requestResult?: NotificationPermission; existing?: boolean } = {}) {
  let currentSub: PushSubscription | null = null;
  const makeSub = () => ({
    endpoint: SUB_JSON.endpoint,
    toJSON: () => SUB_JSON,
    unsubscribe: vi.fn(() => { currentSub = null; return Promise.resolve(true); }),
  }) as unknown as PushSubscription;
  if (opts.existing) currentSub = makeSub();

  const pushManager = {
    getSubscription: vi.fn(() => Promise.resolve(currentSub)),
    subscribe: vi.fn(() => { currentSub = makeSub(); return Promise.resolve(currentSub); }),
  };
  const registration = { pushManager };
  const serviceWorker = {
    register: vi.fn(() => Promise.resolve(registration)),
    ready: Promise.resolve(registration),
    getRegistration: vi.fn(() => Promise.resolve(registration)),
  };

  const NotificationMock = {
    permission: opts.permission ?? 'default',
    requestPermission: vi.fn(() => {
      NotificationMock.permission = opts.requestResult ?? 'granted';
      return Promise.resolve(NotificationMock.permission);
    }),
  };

  vi.stubGlobal('Notification', NotificationMock);
  vi.stubGlobal('PushManager', function PushManager() { /* marcador de suporte */ });
  Object.defineProperty(navigator, 'serviceWorker', { value: serviceWorker, configurable: true });

  return { pushManager, serviceWorker, NotificationMock, current: () => currentSub };
}

/** Deixa as promises encadeadas (await) avançarem até o próximo request HTTP. */
const flushMicrotasks = () => new Promise(resolve => setTimeout(resolve, 0));

describe('PushNotificationService', () => {
  let httpMock: HttpTestingController;

  function create(): PushNotificationService {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    httpMock = TestBed.inject(HttpTestingController);
    return TestBed.inject(PushNotificationService);
  }

  afterEach(() => {
    httpMock?.verify();
    vi.unstubAllGlobals();
    delete (navigator as unknown as Record<string, unknown>)['serviceWorker'];
  });

  it('sem suporte do navegador: supported=false e enable retorna unsupported', async () => {
    vi.stubGlobal('PushManager', undefined);
    delete (window as unknown as Record<string, unknown>)['PushManager'];
    const service = create();

    expect(service.supported()).toBe(false);
    expect(service.permission()).toBe('unsupported');
    expect(await service.enable()).toBe('unsupported');
  });

  it('enable: pede permissão, assina com a chave VAPID e envia ao backend', async () => {
    const mocks = installBrowserMocks();
    const service = create();

    const result = service.enable();
    expect(mocks.NotificationMock.requestPermission).toHaveBeenCalled();  // antes de qualquer await
    await flushMicrotasks();

    httpMock.expectOne(`${BASE}/public-key`).flush({ enabled: true, publicKey: 'BAAB' });
    await flushMicrotasks();

    const post = httpMock.expectOne(`${BASE}/subscriptions`);
    expect(post.request.method).toBe('POST');
    expect(post.request.body).toEqual(SUB_JSON);
    post.flush(null);

    expect(await result).toBe('subscribed');
    expect(mocks.serviceWorker.register).toHaveBeenCalledWith(PUSH_SW_PATH, { scope: '/' });
    expect(mocks.pushManager.subscribe).toHaveBeenCalledWith(expect.objectContaining({ userVisibleOnly: true }));
    expect(service.subscribed()).toBe(true);
    expect(service.permission()).toBe('granted');
    expect(service.busy()).toBe(false);
  });

  it('enable: permissão negada não assina nem chama o backend', async () => {
    const mocks = installBrowserMocks({ requestResult: 'denied' });
    const service = create();

    expect(await service.enable()).toBe('denied');
    expect(service.permission()).toBe('denied');
    expect(mocks.pushManager.subscribe).not.toHaveBeenCalled();
    httpMock.expectNone(`${BASE}/public-key`);
  });

  it('enable: servidor sem chave VAPID retorna disabled', async () => {
    const mocks = installBrowserMocks({ permission: 'granted' });
    const service = create();

    const result = service.enable();
    await flushMicrotasks();
    httpMock.expectOne(`${BASE}/public-key`).flush({ enabled: false, publicKey: '' });

    expect(await result).toBe('disabled');
    expect(mocks.pushManager.subscribe).not.toHaveBeenCalled();
    expect(service.subscribed()).toBe(false);
  });

  it('init: navegador já assinado com permissão concedida re-sincroniza com o backend', async () => {
    installBrowserMocks({ permission: 'granted', existing: true });
    const service = create();

    const done = service.init();
    await flushMicrotasks();
    httpMock.expectOne(`${BASE}/subscriptions`).flush(null);
    await done;

    expect(service.subscribed()).toBe(true);
  });

  it('init: sem assinatura fica desativado e não chama o backend', async () => {
    installBrowserMocks({ permission: 'default' });
    const service = create();

    await service.init();

    expect(service.subscribed()).toBe(false);
    httpMock.expectNone(`${BASE}/subscriptions`);
  });

  it('disable: remove no backend (por endpoint) e cancela no navegador', async () => {
    const mocks = installBrowserMocks({ permission: 'granted', existing: true });
    const service = create();
    service.subscribed.set(true);
    const sub = mocks.current()!;

    const done = service.disable();
    await flushMicrotasks();
    const del = httpMock.expectOne(`${BASE}/subscriptions`);
    expect(del.request.method).toBe('DELETE');
    expect(del.request.body).toEqual({ endpoint: SUB_JSON.endpoint });
    del.flush(null);
    await done;

    expect(sub.unsubscribe).toHaveBeenCalled();
    expect(service.subscribed()).toBe(false);
  });

  it('urlBase64ToUint8Array decodifica base64url sem padding', () => {
    expect(Array.from(urlBase64ToUint8Array('AQID_-8'))).toEqual([1, 2, 3, 255, 239]);
  });
});
