/*
 * Service Worker de notificações push (Web Push W3C + VAPID) do Sapiamente.
 *
 * Escopo único: receber o push do backend e mostrar a notificação; no clique, focar/abrir a página.
 * NÃO faz cache nem intercepta requisições (o app não usa @angular/service-worker).
 *
 * Payload (JSON, montado no backend em WebPushService.buildPayload):
 *   { "title": "...", "body": "...", "url": "/dashboard", "tag": "STREAK_AT_RISK" }
 */

const DEFAULT_URL = '/dashboard';
const ICON = '/assets/mascote/projeto-answer-sapo-gamificacao-512.png';
const BADGE = '/favicon.png';

self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

/** Só caminhos internos ("/x") — nunca abre um site externo a partir da notificação. */
function safePath(url) {
  return typeof url === 'string' && url.startsWith('/') && !url.startsWith('//') ? url : DEFAULT_URL;
}

self.addEventListener('push', (event) => {
  let data = {};
  if (event.data) {
    try {
      data = event.data.json();
    } catch (e) {
      data = { body: event.data.text() };
    }
  }

  const title = data.title || 'Sapiamente';
  const options = {
    body: data.body || '',
    icon: ICON,
    badge: BADGE,
    tag: data.tag || 'sapiamente',
    renotify: true,
    data: { url: safePath(data.url) },
  };
  event.waitUntil(self.registration.showNotification(title, options));
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const target = new URL(safePath(event.notification.data && event.notification.data.url), self.location.origin).href;

  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    for (const client of windows) {
      if (new URL(client.url).origin !== self.location.origin) continue;
      try {
        await client.focus();
        if ('navigate' in client) await client.navigate(target);
        return;
      } catch (e) {
        // Aba não controlada por este SW (navigate rejeita) — cai para abrir uma nova janela.
      }
    }
    await self.clients.openWindow(target);
  })());
});
