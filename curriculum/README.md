# Grade de estudos

Esta pasta é a grade de estudos do currículo técnico do Axiom: a sequência inicial de 24 semanas descrita no PRD (seção 11) e no Project Context (seção 8), quebrada em trilhas. **Inglês é tratado como trilha independente** (`english/`) e não entra na carga horária técnica de ~13h/semana — ver `CONTEXT.md`, seção "Separação deliberada".

Este currículo é uma **hipótese inicial**, a ser validada por um Diagnostic dentro do próprio produto (fluxo de onboarding do usuário autenticado — ver `CONTEXT.md` e `docs/adr/0002-in-app-onboarding-diagnostic.md`) antes de fixar carga por tópico. Isso só é possível depois que a fundação do produto existir — até lá, este currículo serve de ponto de partida, não de versão calibrada.

## Estrutura de cada trilha

```
NN-nome-da-trilha/
  README.md     escopo da trilha, semanas previstas, entrega esperada
  track.yaml     trilha, competências (Skills) e módulos, com os tópicos de cada módulo
  topics.yaml    lista de tópicos: objetivos, pré-requisitos e recursos
```

A ordem alfabética das pastas é a ordem das trilhas. Os dois arquivos são importados para o banco pelo comando `import-curriculum` ([`backend/README.md`](../backend/README.md), "Importar o currículo"). Depois de editar, rode o comando de novo.

## Formato de `track.yaml`

```yaml
slug: slug-da-trilha
title: Título da trilha
kind: technical              # technical | english (nunca somado à carga técnica)
skills:
  - slug: slug-da-competencia
    title: Capacidade mensurável, começando por verbo   # o Diagnostic faz uma pergunta por Skill
    description: O que o usuário consegue fazer         # opcional
    modules:
      - slug: slug-do-modulo
        title: Título do módulo
        topics: [id-de-um-topico, id-de-outro-topico]   # ids do topics.yaml da mesma pasta, na ordem de estudo
```

- Cada tópico do `topics.yaml` precisa estar em exatamente um módulo. Toda Skill tem ao menos um módulo, e todo módulo, ao menos um tópico.
- Os slugs de cada nível são únicos no currículo inteiro. Eles identificam a linha no banco: mudar um slug (ou o `id` de um tópico) cria uma linha nova e deixa a antiga no banco, com os dados do usuário ligados a ela. Para renomear, mude só o `title`.

## Formato de `topics.yaml`

```yaml
- id: slug-unico
  title: Título do tópico
  prerequisites: [id-de-outro-topico]   # vazio se não houver
  difficulty: foundational   # foundational | intermediate | advanced
  estimated_hours: 4
  learning_objectives:
    - O que o usuário deve ser capaz de explicar ou fazer ao final
  resources:
    - type: course            # course | book | video | article | docs | practice
      title: "Nome do recurso"
      url: "https://..."
      priority: primary        # primary | complementary | practice
      status: not_started      # not_started | in_progress | done
      notes: "Por que este recurso foi escolhido / o que ele cobre"
```

- `prerequisites` aceita tópicos de qualquer trilha. Um id inexistente ou um ciclo impede a importação.
- Textos com `: ` no meio precisam de aspas (`"... (ex.: JSON schema)"`); sem elas, o YAML os lê como um mapa.
- O `status` dos recursos é estado do usuário e **não** é importado.
- Dentro de um tópico, o recurso é identificado pelo `title` ou, se o título mudou, pela `url`.

## Critério de seleção de recursos

Antes de marcar um recurso como pronto para uso, validar (Project Context, seção 15):

- **Disponibilidade** — ainda está no ar e acessível.
- **Atualidade** — não está desatualizado para o estado da arte.
- **Pré-requisitos** — compatível com o nível do tópico.
- **Idioma** — inglês é aceitável e esperado (English Track cobre o idioma em si).
- **Custo** — preferir gratuito; registrar custo quando pago.

## Status da pesquisa por trilha

| Trilha | Semanas | Status |
|---|---|---|
| [01 — AI Foundations](./01-ai-foundations/) | 1–4 | Pesquisado e curado |
| [02 — LLM Fundamentals](./02-llm-fundamentals/) | 5–8 | Pesquisado e curado |
| [03 — AI Application Engineering](./03-ai-application-engineering/) | 9–12 | Pesquisado e curado |
| [04 — Agentic AI](./04-agentic-ai/) | 13–16 | Pesquisado e curado |
| [05 — Production AI & System Design](./05-production-ai-system-design/) | 17–20 | Pesquisado e curado |
| [06 — Career Readiness](./06-career-readiness/) | 21–24 | Pesquisado e curado |
| [English](./english/) | paralelo | Pesquisado e curado |

Todas as trilhas têm pelo menos um recurso primário por tópico técnico, pesquisado e validado contra os critérios acima. Os tópicos de "entrega da fase" (ligados a um projeto prático) propositalmente não têm recurso externo — a entrega é o próprio trabalho do usuário, registrado como Study Note.

**O que ainda falta antes de tratar isso como definitivo:**
- Confirmar manualmente cada URL antes do primeiro uso (pesquisa feita em dez/2026; links podem mudar).
- Revisar carga horária (`estimated_hours`) após o Diagnostic no app — são estimativas, não compromissos.
- Microsoft Learn (RAG) marcado com nota de verificação adicional — a plataforma reorganiza módulos com frequência.
