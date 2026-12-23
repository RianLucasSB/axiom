# Axiom

Axiom é um **Personal Learning System**: um sistema pessoal de aprendizado que transforma objetivos profissionais de longo prazo em um currículo executável, acompanha a aquisição real de competências (não apenas consumo de conteúdo) e, progressivamente, adapta o plano com base em evidências de aprendizagem.

Usuário inicial: o próprio criador, preparando-se para oportunidades como **Forward Deployed Engineer (FDE) / AI Engineer**, com **Software Engineer internacional** como caminho alternativo.

> Para a terminologia do domínio (Skill, Mastery, Evidence, Topic, etc.), veja [`CONTEXT.md`](./CONTEXT.md). Para decisões arquiteturais, veja [`docs/adr/`](./docs/adr/).

## Por que existe

Decidir todos os dias "o que estudar, como estudar e como saber se aprendi" consome energia mental. Axiom existe para tirar essa decisão do caminho crítico: o usuário define onde quer chegar, o sistema organiza currículo, sessões, revisões e evidências de domínio.

Construir o próprio Axiom também é parte do processo de aprendizado — conceitos de IA, backend, frontend, arquitetura e cloud estudados no currículo são aplicados no produto.

Documentos de origem completos: [`docs/prd.md`](./docs/prd.md) e [`docs/project-context.md`](./docs/project-context.md).

## Princípios

- **Competência acima de consumo** — assistir a uma aula não é dominar o assunto.
- **Aprendizagem ativa** — recuperação ativa, prática, explicação com palavras próprias.
- **Adaptação com evidências** — recomendações usam resultados reais, não suposição.
- **Rotina realista** — planejamento parte da disponibilidade real, nunca de tempo ilimitado.
- **Entrega incremental** — sistema útil sem IA primeiro; inteligência depois.
- **Human-in-the-loop** — o usuário sempre pode sobrescrever recomendações.
- **Portabilidade** — notas, currículo e histórico devem ser exportáveis.

## Estrutura do repositório

```
CONTEXT.md              glossário de domínio (linguagem ubíqua)
docs/
  prd.md                PRD completo (requisitos, escopo, roadmap)
  project-context.md     contexto e visão do produto
  flows.md               fluxos principais e wireframes de baixa fidelidade (V1)
  data-model-v1.md       modelo lógico de dados do V1
  adr/                   decisões de arquitetura
backend/                 backend Java 21 / Spring Boot (monólito modular) — ver backend/README.md
curriculum/              grade de estudos: trilhas, tópicos e recursos
  01-ai-foundations/
  02-llm-fundamentals/
  03-ai-application-engineering/
  04-agentic-ai/
  05-production-ai-system-design/
  06-career-readiness/
  english/
```

O scaffold do backend (Java/Spring Boot) já existe em [`backend/`](./backend/), ainda sem módulos de domínio implementados; o frontend Next.js ainda não existe. O repositório está saindo da fase de **Discovery & Design** (ver roadmap no PRD, seção 20): modelo de domínio, currículo inicial e decisões técnicas antes da implementação do V1 (Learning Management).

> Resultado de "buscar materiais": todas as 6 trilhas técnicas + Inglês já têm pelo menos um recurso gratuito pesquisado e validado por tópico (ver tabela de status em `curriculum/README.md`). Os links foram pesquisados em dez/2026 e devem ser reconfirmados antes do primeiro uso.

## A grade de estudos (`curriculum/`)

Cada trilha é uma pasta com um `README.md` descrevendo seu escopo, um `track.yaml` com a divisão em competências e módulos (formato em `curriculum/README.md`) e um `topics.yaml` com os tópicos, seguindo o formato:

```yaml
- id: neural-networks-basics
  title: Fundamentos de Redes Neurais
  prerequisites: []
  learning_objectives:
    - Explicar com palavras próprias como forward e backward propagation funcionam
  resources:
    - type: course
      title: "..."
      url: "..."
      priority: primary   # primary | complementary | practice
      status: not_started # not_started | in_progress | done
```

Antes de cadastrar um recurso, validar: disponibilidade, atualidade, pré-requisitos, idioma e custo (ver `docs/project-context.md`, seção 15). Todas as trilhas já têm recursos pesquisados e curados (ver tabela de status em `curriculum/README.md`).

Este currículo é a base de dados inicial do módulo **Curriculum** do produto (ver modelo de domínio no PRD, seção 15) — o comando `import-curriculum` os importa para o banco (ver `backend/README.md`).

## Status

- [x] PRD e Project Context revisados
- [x] Modelo de domínio inicial (`CONTEXT.md`)
- [x] ADR-0001: monólito modular
- [x] ADR-0002: Diagnostic como fluxo de onboarding dentro do produto (não como etapa externa prévia)
- [x] Esqueleto da grade de estudos (6 trilhas técnicas + Inglês)
- [x] Pesquisa de recursos para todas as trilhas (técnicas + Inglês)
- [x] ADR-0003: Mastery State como projeção derivada de Evidence
- [x] Fluxos principais e wireframes de baixa fidelidade — Onboarding/Diagnostic, Dashboard, Roadmap, Topic Detail, Study Session (`docs/flows.md`)
- [x] Modelo lógico de dados do V1 (`docs/data-model-v1.md`)
- [ ] Implementação do V1 (Learning Management) — inclui onboarding com Diagnostic
- [ ] Calibração do currículo de 24 semanas via Diagnostic (depende do item anterior)
