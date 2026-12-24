# Axiom — frontend

Next.js (App Router) + TypeScript, gerenciado com pnpm.

## Rodando

```bash
pnpm install
pnpm dev          # http://localhost:3000
```

A página inicial redireciona para `/dashboard`. Toda rota exige sessão (sem ela,
vai para `/login`), então o backend precisa estar no ar e ter um usuário criado
(ver "Usuários" em `backend/README.md`).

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
pnpm evidence:shot /login login         # → ../.evidence/login.png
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
  page.tsx            redireciona para /dashboard
  api.ts              POST/PUT/DELETE na API, com o token CSRF
  auth.ts             chamadas de login, logout e /api/me
  (app)/              páginas que exigem sessão
    app-shell.tsx     menu, usuário logado e verificação da sessão em /api/me
    onboarding/       primeiro acesso; o app-shell traz para cá quem não tem Evidence.
                      onboarding.tsx lista os passos; os visitados ficam montados.
                      O resumo pede o Mastery inicial a POST /api/diagnostic/preview, e a
                      confirmação grava tudo com POST /api/diagnostic
    diagnostic/       refazer o Diagnostic (aberto pelo Roadmap): parte de GET /api/diagnostic,
                      reusa os passos do onboarding e envia só o que mudou.
                      questionnaire.tsx, usado nos dois, não busca nem grava
    goals/            lista, criação, edição e exclusão de Goals
    dashboard/        a página só compõe cards; cada card busca os próprios dados.
                      what-to-study.tsx liga o plano de hoje às próximas atividades: concluir
                      uma Task vinculada atualiza as sugestões
    plan/             plano do dia; o dia vem de ?date=AAAA-MM-DD e, sem ele, é hoje no
                      fuso do usuário
    week/             Tasks da semana por dia; ?date= aceita qualquer dia da semana
    roadmap/          árvore Learning Track → Skill → Module → Topic, com aviso de
                      pré-requisitos pendentes. add-item.tsx cria itens em cada nível;
                      move-buttons.tsx sobe e desce Modules e Topics.
                      Quem muda o currículo atualiza a árvore pelo RefreshTreeContext
    topics/[slug]/    Topic Detail: uma seção por arquivo, compostas em topic-detail.tsx.
                      topic-edit-form.tsx é o modo edição, aberto pelo cabeçalho;
                      objective-form.tsx e resource-form.tsx editam as listas
                      topic-prerequisites.tsx adiciona e remove pré-requisitos
    session/          leva à Study Session em andamento ou pausada. start-session.tsx é o botão
                      que inicia uma, com duração planejada opcional, ou abre a ativa,
                      usado no Topic Detail e no plano de hoje do Dashboard
    session/[id]/     cronômetro, resumo e notas da sessão; o tempo vem do servidor, somado
                      ao decorrido desde a resposta
  (public)/           páginas sem sessão
    login/            tela de login (e-mail/senha e Google)
    demo/markdown-editor/   demonstração do editor (/demo/markdown-editor)
components/
  markdown-editor/    editor markdown compartilhado (Topic Detail e Study Session)
  tasks/              lista de Tasks (concluir, reabrir, remover), sua API e contas com dias
  study-notes/        lista e formulário de Study Notes de um Topic e, opcionalmente, de uma sessão
  mastery/            badge de Mastery por Skill, somente leitura (Roadmap e Topic Detail)
proxy.ts              redireciona ao login quem não tem cookie de sessão
```

Página nova que exige sessão vai em `app/(app)/`. Página pública vai em
`app/(public)/` e precisa entrar na exceção do `matcher` em `proxy.ts`.
