import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { payloadDecryptionInterceptor } from './payload-decryption.interceptor';
import { environment } from '../../../environments/environment';

/** Replica a cifra do backend (PayloadEncryptionService) para montar envelopes de teste. */
async function encryptLikeBackend(passphrase: string, plaintext: unknown): Promise<{ enc: string; iv: string; data: string }> {
  const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(passphrase));
  const key = await crypto.subtle.importKey('raw', hash, { name: 'AES-GCM' }, false, ['encrypt']);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ciphertext = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv },
    key,
    new TextEncoder().encode(JSON.stringify(plaintext))
  );
  return {
    enc: 'AES-GCM',
    iv: bytesToBase64(iv),
    data: bytesToBase64(new Uint8Array(ciphertext)),
  };
}

function bytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  bytes.forEach(b => (binary += String.fromCharCode(b)));
  return btoa(binary);
}

describe('payloadDecryptionInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([payloadDecryptionInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('decifra um envelope AES-GCM e entrega o JSON original ao caller', async () => {
    const original = { questions: [{ id: 'q1', statement: 'Quanto é 2+2?' }] };
    const envelope = await encryptLikeBackend(environment.payloadEncryptionKey, original);

    const result$ = http.get('/api/roleta/trilhas/x/questoes');
    const resultPromise = new Promise(resolve => result$.subscribe(resolve));

    const req = httpMock.expectOne('/api/roleta/trilhas/x/questoes');
    expect(req.request.headers.get('X-Accepts-Encrypted-Payload')).toBe('aes-gcm');
    req.flush(envelope);

    expect(await resultPromise).toEqual(original);
  });

  it('repassa respostas normais (sem envelope) sem alterar nada', async () => {
    const plain = { id: 'abc', status: 'UP' };

    const result$ = http.get('/api/plans');
    const resultPromise = new Promise(resolve => result$.subscribe(resolve));

    httpMock.expectOne('/api/plans').flush(plain);

    expect(await resultPromise).toEqual(plain);
  });

  it('não confunde um objeto qualquer com {iv,data} parecidos com um envelope real', async () => {
    const lookalike = { enc: 'not-aes-gcm', iv: 123, data: 'x' };

    const result$ = http.get('/api/whatever');
    const resultPromise = new Promise(resolve => result$.subscribe(resolve));

    httpMock.expectOne('/api/whatever').flush(lookalike);

    expect(await resultPromise).toEqual(lookalike);
  });
});
