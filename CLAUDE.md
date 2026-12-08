# Axiom — regras para agents

Leia `CONTEXT.md` (linguagem de domínio) e `docs/adr/` antes de mexer no código. O trabalho vive no **Linear** (time Axiom, chave `AXI`): cada issue tem a spec completa na descrição, com escopo, critérios de aceitação e bloqueios. Pegue só issues sem bloqueadores abertos.

## Regra de verificabilidade (obrigatória)

**Nenhuma issue/feature é entregue sem evidência de que funciona e de como funciona.** "Testes passam" sozinho não basta, e "implementei" não é evidência.

1. Cada critério de aceitação da issue precisa de um artefato que o prove:
   - **UI**: screenshots da aplicação real rodando, um por estado relevante (vazio, preenchido, erro).
   - **API**: requisição e resposta reais (curl), cobrindo sucesso e erro.
   - **Dados/migrations**: saída da migration e consultas SQL reais.
   - **Infra/CLI**: comando executado e sua saída, ou link da execução de CI.
2. A evidência é anexada **na própria issue do Linear**, como comentário que começa com `## Evidência` (a revisão e as ferramentas de fila procuram por esse cabeçalho), neste formato:

   ```
   ## Evidência
   Commit/branch: <sha> · Ambiente: <local/CI>
   Como subir: <comandos>

   | # | Critério | Artefato | Como reproduzir / o que mostra |
   |---|---|---|---|
   | 1 | <critério> | <imagem/arquivo anexado ou bloco de código> | <passo a passo> |

   Não verificado / limitações: <o que ficou de fora; "nada" só se for verdade>
   ```
   Imagens e arquivos são enviados ao Linear com `prepare_file_upload` (o markdown retornado entra no comentário) e/ou `create_attachment_from_upload`; o comentário é criado com `save_comment`; saídas de texto vão em blocos de código no comentário. Nada de evidência no repositório — arquivos temporários ficam fora do git.
3. A evidência vem da aplicação rodando de verdade, nunca de mock, wireframe ou saída inventada. Se algo não pôde ser verificado, diga no comentário — não omita nem simule.
4. Sem o comentário `## Evidência` cobrindo todos os critérios, a issue **não** vai para *In Review*.

### Capturando screenshots (`pnpm evidence:shot`)

O frontend tem um comando (Playwright + Chromium headless) que captura uma rota da aplicação rodando e salva o PNG em `.evidence/<nome>.png`, na raiz do repositório. `.evidence/` está no `.gitignore`: os PNGs vão para o Linear, nunca para o git.

```bash
# uma vez por máquina
cd frontend && pnpm install && pnpm exec playwright install chromium

# terminal 1: a aplicação de verdade (e o backend, se a tela depender dele)
pnpm dev

# terminal 2: um screenshot por estado relevante
pnpm evidence:shot / home                        # → .evidence/home.png (página inteira)
pnpm evidence:shot /goals goals-vazio --viewport-only
pnpm evidence:shot /goals goals-preenchido --setup scripts/meu-setup.mts
file ../.evidence/home.png                       # confira: "PNG image data, 1280 x ..."
```

- `<rota>` começa com `/`; `<nome>` vira o nome do arquivo (letras, números, `-`, `_`, `.`).
- `EVIDENCE_BASE_URL` muda a base (padrão `http://localhost:3000`).
- `--setup <arquivo>` (ou `EVIDENCE_SETUP`) é o hook para autenticar/semear dados antes da captura: um módulo `.mjs`/`.mts` com `export default async ({ page, context, baseURL }) => { ... }`, que roda no mesmo contexto do browser antes de navegar para a rota. Semeie pela API real (`page.request.post("/api/...")`), nunca com mocks. Modelo comentado: `frontend/scripts/evidence-setup.example.mts`.
- Sai com código ≠ 0 se a aplicação não estiver no ar; HTTP ≥ 400 gera aviso, mas a captura é feita (estados de erro também são evidência).

Depois, cada PNG é enviado ao Linear com `prepare_file_upload` (PUT dos bytes na URL assinada) e o markdown retornado entra na coluna *Artefato*. Exemplo de comentário preenchido:

```
## Evidência
Commit/branch: 1a2b3c4 (feat/axi-31-ui-goals) · Ambiente: local
Como subir: cd backend && ./mvnw spring-boot:run; cd frontend && pnpm dev

| # | Critério | Artefato | Como reproduzir / o que mostra |
|---|---|---|---|
| 1 | Lista vazia mostra estado vazio | <markdown retornado pelo prepare_file_upload, ex.: ![goals-vazio.png](https://uploads.linear.app/...)> | `pnpm evidence:shot /goals goals-vazio` com banco limpo; mostra a mensagem de lista vazia |
| 2 | Goal criado aparece na lista | <markdown do upload de goals-preenchido.png> | `pnpm evidence:shot /goals goals-preenchido --setup scripts/seed-goals.mts`; o hook cria 2 Goals via `POST /api/goals` |
| 3 | Lint e tipos ok | bloco de código abaixo | `pnpm lint && pnpm typecheck` |

Não verificado / limitações: responsividade mobile não capturada.
```

## Fluxo de uma issue

1. Escolha uma issue pronta (Backlog/Todo sem bloqueadores abertos) e mova para *In Progress*.
2. Crie o branch a partir de `main` seguindo a regra de branches abaixo (não use o nome sugerido pelo Linear).
3. Implemente só o que está em *Escopo*; o que está em *Fora de escopo* vira nova issue.
4. Poste a evidência na issue, abra o PR para `main` referenciando a issue (`AXI-<n>` no título) e mova para *In Review*.
5. *Done* só depois do merge do PR.

## Branches e status (git workflow padrão)

- Nome do branch: `<tipo>/axi-<n>-<descricao>`, com `tipo` = `feat` (funcionalidade nova, scaffold, melhoria) ou `fix` (correção de bug). `descricao` é curta, em kebab-case, sem acentos. Ex.: `feat/axi-5-scaffold-backend`, `fix/axi-12-health-timeout`.
- Um branch por issue, sempre saindo de `main`; o PR volta para `main`.
- Status no Linear acompanha o PR:
  - issue com PR aberto → *In Review* (nunca fica em *In Progress* com PR aberto);
  - PR mergeado → *Done*;
  - PR fechado sem merge → volta para *In Progress* (ou *Canceled*, se a issue foi abandonada).

## Domínio (não negociável)

- Mastery State nunca é escrito diretamente: só derivado de Evidence (ADR-0003).
- Concluir Activity/Topic altera progresso de conteúdo, nunca Mastery.
- Dados sempre isolados por usuário.
