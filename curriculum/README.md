# Grade de estudos

Esta pasta é a grade de estudos do currículo técnico do Axiom: a sequência inicial de 24 semanas descrita no PRD (seção 11) e no Project Context (seção 8), quebrada em trilhas. **Inglês é tratado como trilha independente** (`english/`) e não entra na carga horária técnica de ~13h/semana — ver `CONTEXT.md`, seção "Separação deliberada".

Este currículo é uma **hipótese inicial**, a ser validada por diagnóstico de competências antes de fixar carga por tópico (PRD, seção 11).

## Estrutura de cada trilha

```
NN-nome-da-trilha/
  README.md     escopo da trilha, semanas previstas, entrega esperada
  topics.yaml    lista de tópicos: objetivos, pré-requisitos e recursos
```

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
| [02 — LLM Fundamentals](./02-llm-fundamentals/) | 5–8 | Esqueleto (tópicos sem recursos) |
| [03 — AI Application Engineering](./03-ai-application-engineering/) | 9–12 | Esqueleto |
| [04 — Agentic AI](./04-agentic-ai/) | 13–16 | Esqueleto |
| [05 — Production AI & System Design](./05-production-ai-system-design/) | 17–20 | Esqueleto |
| [06 — Career Readiness](./06-career-readiness/) | 21–24 | Esqueleto |
| [English](./english/) | paralelo | Esqueleto |

Para preencher uma trilha em esqueleto, repita o processo usado na trilha 01: para cada tópico, pesquisar 1–3 recursos (priorizando as fontes já validadas em `project-context.md` seção 15: DeepLearning.AI, Hugging Face Learn, OpenAI Developers, Full Stack Deep Learning, AWS Skill Builder, NeetCode), verificar os critérios acima, e preencher `resources:` no `topics.yaml`.
