export const environment = {
  production: false,
  apiUrl: 'http://localhost:8080/api',
  googleClientId: '286301006950-5dru5stft645cntcu1b06jb6aha4hp3t.apps.googleusercontent.com',
  // Base pública (CDN/domínio custom) do bucket R2 das imagens de questões.
  // Ex.: 'https://cdn.seudominio' (ou a URL r2.dev em dev). Vazio => imagens mostram placeholder.
  cdnBaseUrl: 'https://pub-c891601e16ad4825ab506a3ee0b9cf76.r2.dev',
  // Sentry — captura de erros do frontend. Vazio => desativado (no-op). Preencha com o DSN do projeto.
  sentryDsn: '',
  sentryTracesSampleRate: 0.1,
  // Turnstile desativado em dev/test (widget não renderiza, backend no-op) — igual ao secret
  // vazio no backend. A site key real fica só no environment.prod.ts. Para VER o widget em dev,
  // troque temporariamente por '1x00000000000000000000AA' (chave de teste da Cloudflare).
  turnstileSiteKey: '',
  // Google AdSense — client id do publisher ('ca-pub-XXXXXXXXXXXXXXXX'). Vazio => anúncios
  // mostram placeholder (fallback). Preencha quando a conta AdSense for aprovada e o domínio
  // verificado. Só o plano gratuito vê anúncios (gate por plano).
  adsenseClientId: '',
  // Chave de ofuscação (AES-256-GCM) do corpo das respostas de conteúdo de questão
  // (Trilha/Simulado/Desafios) — ver payload-decryption.interceptor.ts. PRECISA ser idêntica à
  // `platform.security.payload-encryption-key` do backend (PAYLOAD_ENCRYPTION_KEY no .env).
  // É ofuscação, não sigilo real: a chave já roda no navegador; o objetivo é só dificultar a
  // leitura trivial pela aba Network, não impedir scraping dedicado.
  payloadEncryptionKey: 'sapiamente-dev-payload-key-change-in-prod',
};
