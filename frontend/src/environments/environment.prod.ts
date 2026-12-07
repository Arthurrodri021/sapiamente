export const environment = {
  production: true,
  // API de produção (Cloudflare Tunnel → backend na VPS). CORS liberado no backend
  // via CORS_ALLOWED_ORIGINS. Mesmo shape do environment.ts (dev).
  apiUrl: 'https://api.sapiamente.com/api',
  // Google OAuth: mesmo client ID; adicione https://sapiamente.com como Authorized
  // JavaScript origin no Google Cloud Console (ou crie um client de produção).
  googleClientId: '286301006950-5dru5stft645cntcu1b06jb6aha4hp3t.apps.googleusercontent.com',
  // Base pública (CDN/domínio custom) do bucket R2 das imagens de questões.
  cdnBaseUrl: 'https://cdn.sapiamente.com',
  // Sentry — captura de erros do frontend. Vazio => desativado (no-op).
  // DSN público do projeto Angular (browser DSN não é segredo — roda no cliente).
  sentryDsn: 'https://4ea4f32c3c33ff8dbdcbb5e1500af918@o4511772994633729.ingest.us.sentry.io/4511773028384768',
  sentryTracesSampleRate: 0.1,
  // Cloudflare Turnstile — site key (pública) do widget anti-bot de auth.
  turnstileSiteKey: '0x4AAAAAAD6gcyzco3pDlNZ1',
  // Google AdSense — client id do publisher. Ativa anúncios reais em produção (só plano gratuito vê).
  // Os ad units ainda precisam ser criados no painel e ter o data-ad-slot ligado em cada <app-ad-slot>;
  // enquanto o slot ficar vazio, a posição mostra placeholder. O script já carrega no boot (verificação
  // da conta + Auto Ads). ads.txt em frontend/public/ads.txt.
  adsenseClientId: 'ca-pub-5142653450969334',
  // Chave de ofuscação (AES-256-GCM) do corpo das respostas de conteúdo de questão
  // (Trilha/Simulado/Desafios) — ver payload-decryption.interceptor.ts. PRECISA ser IDÊNTICA à
  // variável PAYLOAD_ENCRYPTION_KEY no .env da VPS (platform.security.payload-encryption-key).
  // Se trocar aqui, troque lá também (e redeploy os dois) — senão a decriptação quebra em prod.
  payloadEncryptionKey: 'REPLACE_WITH_PAYLOAD_ENCRYPTION_KEY',
};
