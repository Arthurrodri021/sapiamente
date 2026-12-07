import { HttpInterceptorFn, HttpResponse, HttpEvent } from '@angular/common/http';
import { Observable, from, of, switchMap } from 'rxjs';
import { environment } from '../../../environments/environment';

interface EncryptedEnvelope {
  enc: string;
  iv: string;
  data: string;
}

function isEncryptedEnvelope(body: unknown): body is EncryptedEnvelope {
  return (
    !!body &&
    typeof body === 'object' &&
    (body as Record<string, unknown>)['enc'] === 'AES-GCM' &&
    typeof (body as Record<string, unknown>)['iv'] === 'string' &&
    typeof (body as Record<string, unknown>)['data'] === 'string'
  );
}

function base64ToBytes(base64: string): Uint8Array {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

let cachedKeyPromise: Promise<CryptoKey> | null = null;

/** Deriva (SHA-256) a mesma chave AES-256-GCM que o backend usa — ver PayloadEncryptionService. */
function getKey(): Promise<CryptoKey> {
  if (!cachedKeyPromise) {
    cachedKeyPromise = crypto.subtle
      .digest('SHA-256', new TextEncoder().encode(environment.payloadEncryptionKey))
      .then(hash => crypto.subtle.importKey('raw', hash, { name: 'AES-GCM' }, false, ['decrypt']));
  }
  return cachedKeyPromise;
}

async function decryptEnvelope(envelope: EncryptedEnvelope): Promise<unknown> {
  const key = await getKey();
  const iv = base64ToBytes(envelope.iv);
  const ciphertext = base64ToBytes(envelope.data);
  const plaintext = await crypto.subtle.decrypt(
    { name: 'AES-GCM', iv: iv as BufferSource },
    key,
    ciphertext as BufferSource
  );
  return JSON.parse(new TextDecoder().decode(plaintext));
}

/**
 * Header que declara ao backend "eu sei decifrar AES-GCM" (ver EncryptedResponseBodyAdvice).
 * Sem ele, o backend devolve o DTO normal em texto plano — é assim que o app mobile (Flutter,
 * que consome os mesmos endpoints de Trilha/Simulado/Desafios e não implementa esta
 * decriptação) e qualquer outro cliente (Swagger "Try it out", Postman, scripts) continuam
 * funcionando sem quebrar mesmo depois dessa mudança.
 */
const SUPPORT_HEADER = 'X-Accepts-Encrypted-Payload';
const SUPPORT_VALUE = 'aes-gcm';

/**
 * Declara suporte à decriptação em toda requisição e decifra respostas que o backend ofuscou
 * com AES-GCM antes de repassar o JSON adiante — transparente para os services, que recebem o
 * body já decifrado como sempre. Respostas sem o envelope `{enc,iv,data}` passam direto, sem
 * custo (a maioria dos endpoints não é anotada no backend).
 */
export const payloadDecryptionInterceptor: HttpInterceptorFn = (req, next) => {
  const reqWithHeader = req.clone({ setHeaders: { [SUPPORT_HEADER]: SUPPORT_VALUE } });

  return next(reqWithHeader).pipe(
    switchMap((event: HttpEvent<unknown>): Observable<HttpEvent<unknown>> => {
      if (event instanceof HttpResponse && isEncryptedEnvelope(event.body)) {
        return from(decryptEnvelope(event.body)).pipe(
          switchMap(decrypted => of(event.clone({ body: decrypted })))
        );
      }
      return of(event);
    })
  );
};
