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
(Spring Boot, ver `backend/`) via `rewrites` em `next.config.ts`.
O destino padrão é `http://localhost:8080`; para apontar para outro endereço:

```bash
BACKEND_URL=http://localhost:9090 pnpm dev
```

## Verificações

```bash
pnpm lint         # ESLint (eslint-config-next)
pnpm typecheck    # next typegen + tsc --noEmit
```

## Estrutura

```
app/
  layout.tsx          layout raiz
  page.tsx            página inicial (placeholder)
  backend-status.tsx  componente client que exibe o status de /api/health
  health.ts           chamada a /api/health e normalização de erros
```
