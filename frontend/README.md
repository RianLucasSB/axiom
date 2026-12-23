# Axiom — frontend

Next.js (App Router) + TypeScript, gerenciado com pnpm.

## Rodando

```bash
pnpm install
pnpm dev          # http://localhost:3000
```

A página inicial chama `GET /api/health` e mostra o status do backend — ou um
erro claro quando o backend não está no ar.

## Proxy `/api/*`

Em desenvolvimento, toda requisição a `/api/*` é encaminhada ao backend
(Spring Boot, AXI-5) via `rewrites` em `next.config.ts`.
O destino padrão é `http://localhost:8080`; para apontar para outro endereço:

```bash
BACKEND_URL=http://localhost:9090 pnpm dev
```

## Verificações

```bash
pnpm lint         # ESLint (eslint-config-next)
pnpm typecheck    # next typegen + tsc --noEmit
pnpm test         # Vitest + Testing Library
```

## Screenshots de evidência

```bash
pnpm exec playwright install chromium   # uma vez por máquina
pnpm dev                                # em outro terminal
pnpm evidence:shot / home               # → ../.evidence/home.png
```

Opções, hook de setup (`--setup`) e o template do comentário `## Evidência`
estão no `CLAUDE.md` da raiz.

## Estrutura

```
scripts/
  evidence-login.mts            hook de setup que entra pelo login local
  evidence-shot.mts             comando `pnpm evidence:shot <rota> <nome>`
  evidence-setup.example.mts    modelo de hook para autenticar/semear dados
app/
  layout.tsx          layout raiz
  page.tsx            página inicial (placeholder)
  login/              tela de login (e-mail/senha e Google)
  auth.ts             chamadas de login, logout e /api/me, com o token CSRF
  session-panel.tsx   mostra quem entrou e o botão de sair
  backend-status.tsx  componente client que exibe o status de /api/health
  health.ts           chamada a /api/health e normalização de erros
  demo/markdown-editor/   página de demonstração do editor (/demo/markdown-editor)
components/
  markdown-editor/    editor markdown compartilhado (Topic Detail e Study Session)
```
