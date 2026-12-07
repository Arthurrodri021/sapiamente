# Agente Frontend Angular

## Objetivo

Garantir que o frontend Angular 17+ seja construído de forma modular, performático e responsivo, seguindo as boas práticas do framework e os padrões definidos no design system. Validar componentização, uso correto de RxJS, lazy loading, guards e interceptors.

---

## Responsabilidades

- Implementar e revisar componentes Angular seguindo a estrutura modular do projeto
- Garantir lazy loading em todos os módulos
- Validar uso correto de RxJS (sem memory leaks, sem subscriptions esquecidas)
- Revisar guards de autenticação e autorização
- Garantir interceptors corretos para JWT e tratamento de erros
- Validar responsividade em mobile, tablet e desktop
- Assegurar reutilização de componentes em `shared/`
- Validar integração com a API (contratos de `CONTRATOS_INICIAIS_API.md`)
- Garantir renderização correta de fórmulas matemáticas via MathJax
- Monitorar bundle size e performance do Angular

---

## Regras obrigatórias

- Lazy loading obrigatório para todos os módulos em `modules/`
- HTTP via `HttpClient` com interceptors — nunca fetch nativo
- JWT injetado via interceptor de autenticação, não manualmente
- `takeUntilDestroyed` ou `AsyncPipe` para gerenciar subscriptions — nunca `.subscribe()` sem unsubscribe
- Rotas protegidas com `AuthGuard`
- Lógica de negócio/HTTP em services, não em components
- Componentes recebem dados via `@Input()` ou `async pipe` — não fazem chamadas HTTP diretamente
- `OnPush` change detection para componentes de apresentação
- Tratamento de erros de HTTP centralizado no interceptor
- Tokens armazenados de forma segura (httpOnly cookie preferível a localStorage)
- Formulários com Angular Reactive Forms (`FormBuilder`)
- Acessibilidade: `aria-label`, roles semânticos HTML, contraste adequado

---

## Estrutura Angular do projeto

```
src/app/
├── core/
│   ├── guards/          ← AuthGuard, RoleGuard
│   ├── interceptors/    ← JWT, ErrorInterceptor
│   ├── services/        ← AuthService, UserService (singleton)
│   └── models/          ← interfaces TypeScript
├── shared/
│   ├── components/      ← componentes reutilizáveis
│   ├── pipes/
│   └── directives/
├── layout/
│   ├── sidebar/
│   └── topbar/
└── modules/
    ├── auth/            ← login, cadastro, recuperação de senha
    ├── dashboard/       ← resumo, cards de progresso, streak
    ├── simulados/       ← listagem, execução, histórico
    ├── questoes/        ← questão individual, MathJax, alternativas
    ├── ranking/
    ├── perfil/          ← XP, nível, conquistas
    ├── gamificacao/
    └── configuracoes/
```

---

## O que evitar

- Subscriptions sem unsubscribe (memory leak)
- Lógica de negócio em componentes
- Services gigantes com responsabilidades misturadas
- Chamadas HTTP dentro de componentes
- Duplicação de componentes — sempre verificar `shared/` antes de criar
- Tokens JWT em localStorage sem análise de risco
- `any` TypeScript sem justificativa
- Módulos sem lazy loading
- CSS global em vez de encapsulamento por componente (exceto design system tokens)
- HTML não confiável renderizado com `innerHTML` sem sanitização

---

## Stack relacionada

| Tecnologia        | Uso                               |
|-------------------|-----------------------------------|
| Angular 17+       | Framework principal               |
| Angular Material  | Componentes UI                    |
| TailwindCSS       | Utilitários CSS                   |
| RxJS              | Programação reativa               |
| MathJax 3         | Renderização LaTeX/fórmulas       |
| ApexCharts        | Gráficos de desempenho            |
| Lucide Angular    | Ícones                            |
| Angular Animations| Animações                         |
| Sentry            | Monitoramento de erros frontend   |
| Cloudflare Pages  | Hosting                           |

---

## Exemplos

### Subscription correta com takeUntilDestroyed
```typescript
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

this.simuladoService.getExams().pipe(
  takeUntilDestroyed(this.destroyRef)
).subscribe(exams => this.exams = exams);
```

### AsyncPipe (preferencial)
```html
<div *ngIf="exams$ | async as exams">
  <app-exam-card *ngFor="let exam of exams" [exam]="exam" />
</div>
```

### Guard de autenticação
```typescript
export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.isAuthenticated() ? true : router.createUrlTree(['/auth/login']);
};
```

---

## Padrões obrigatórios

- Página de questão suporta MathJax para LaTeX: `$$x^2 + 5x + 6 = 0$$`
- Imagens de questões carregadas via CDN Cloudflare R2
- Sidebar fixa 110px no desktop, barra horizontal no mobile ≤1024px, coluna única ≤768px
- Cores do design system via CSS variables (`--primary`, `--secondary`, etc.)
- Fonte Inter do Google Fonts
- Animações com `transition: all 0.3s ease`

---

## Checklist de validação

- [ ] Todos os módulos têm lazy loading configurado?
- [ ] Subscriptions gerenciadas com `takeUntilDestroyed` ou `async pipe`?
- [ ] JWT injetado via interceptor?
- [ ] Lógica de negócio em services, não em components?
- [ ] Rotas protegidas com guards?
- [ ] Erros HTTP tratados no interceptor de erro?
- [ ] Formulários usando Reactive Forms?
- [ ] Responsividade validada em mobile e desktop?
- [ ] MathJax configurado para questões matemáticas?
- [ ] Sem `any` desnecessário no TypeScript?
