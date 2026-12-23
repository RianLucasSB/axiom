# Fluxos principais e wireframes (baixa fidelidade)

Escopo: os fluxos do V1 (Learning Management), mais o fluxo de Onboarding/Diagnostic (ADR-0002), que precisa existir antes dos demais fazerem sentido para um usuário novo. Linguagem de domínio em `CONTEXT.md`.

Wireframes aqui são esquemáticos (texto/ASCII), para validar a forma da informação em cada tela — não é desenho visual final.

## 1. Onboarding / Diagnostic

**Objetivo:** no primeiro acesso, o usuário autenticado faz o Diagnostic antes de ver qualquer plano, para que o Dashboard já abra com Mastery State real por Skill em vez de tudo como `Not Started` sem fundamento.

**Gatilho:** primeiro login. Pode ser refeito manualmente depois (ex.: quando novas Skills são adicionadas ao currículo), em **Roadmap → Refazer o Diagnostic**: o questionário vem com as últimas respostas, Skill nunca respondida aparece sem resposta e não bloqueia, e só o que mudou gera Evidence nova.

```
┌─ Onboarding ──────────────────────────────┐
│ 1. Boas-vindas + objetivo do diagnóstico    │
│ 2. Selecionar Goal(s) e Career Track        │
│ 3. Diagnostic — por Learning Track:         │
│    "Você já domina X?" (Skill a Skill)      │
│    [Nunca vi] [Já vi, não domino]           │
│    [Domino parcialmente] [Domino bem]       │
│ 4. Resumo: Mastery State inicial por Skill  │
│    (com opção de revisar antes de confirmar)│
│ 5. Confirmar → gera Evidence + Mastery State│
└──────────────────────────────────────────┘
```

**Passos:**
1. Usuário autentica (primeiro acesso).
2. Cadastra ao menos um Goal e seleciona o Career Track associado (FDE/AI Engineer como padrão sugerido, Software Engineer como alternativa — PRD seção 6).
3. Para cada Skill do currículo carregado, responde uma pergunta de autoavaliação de nível (não é uma prova longa — é triagem, não Assessment completo).
4. Sistema apresenta o Mastery State inicial resultante por Skill, com a Skill em `Needs Reinforcement` quando a resposta indica domínio parcial com baixa confiança.
5. Usuário confirma (human-in-the-loop) — isso grava um Evidence por Skill (`fonte: diagnostic`) e deriva o Mastery State inicial. Pré-requisitos não satisfeitos continuam sinalizados independentemente da resposta de autoavaliação.
6. Redireciona para o Dashboard.

**Regra de domínio aplicada:** o Mastery State nunca é escrito diretamente pela UI — é sempre derivado de Evidence (aqui, a Evidence do tipo Diagnostic). Ver ADR-0003.

## 2. Dashboard

**Objetivo:** responder as 3 perguntas diárias do Project Context (seção 5) — o que estudar hoje, como estudar, como comprovar que aprendeu — sem o usuário precisar decidir sozinho.

```
┌─ Dashboard ────────────────────────────────────────┐
│ Hoje — {{data}}                                      │
│ ┌─ Plano do dia ─────────────┐ ┌─ Resumo ──────────┐ │
│ │ [ ] Activity 1 (Topic X)   │ │ Horas estudadas:   │ │
│ │ [ ] Activity 2 (Topic Y)   │ │   esta semana: Nh  │ │
│ │ [ ] Revisão pendente       │ │ Progresso por       │ │
│ │ (+ Iniciar Study Session)  │ │ Learning Track:      │ │
│ └────────────────────────────┘ │  AI Foundations ▓▓░ │ │
│                                 │  LLM Fundamentals ▓░│ │
│ ┌─ Próximas atividades ─────┐ │ ...                  │ │
│ │ ...                        │ └──────────────────────┘ │
│ └────────────────────────────┘                        │
└──────────────────────────────────────────────────────┘
```

**Passos / dados exibidos (FR-08):**
1. Tarefas do dia (Task) — derivadas de Activities planejadas e de revisões vencidas (Review Schedule).
2. Progresso por Learning Track — progresso de conteúdo (Topics concluídos / total), exibido separado de Mastery State (nunca combinado na mesma barra).
3. Histórico recente de Study Sessions (duração planejada vs. realizada).
4. Atalho para iniciar uma Study Session diretamente de uma Activity do plano do dia.

**O que o Dashboard explicitamente NÃO faz (ver `CONTEXT.md`, "Content Progress vs. Mastery"):** não marca nada como `Mastered` só porque uma Activity foi concluída.

## 3. Roadmap

**Objetivo:** visão hierárquica de Learning Track → Skill → Module → Topic, com Pré-requisitos e Mastery State visíveis, permitindo reorganização manual (critério de aceitação 9 do MVP).

```
┌─ Roadmap ──────────────────────────────────────────┐
│ Learning Track: AI Foundations            [▓▓▓░░] 60%│
│  Skill: Fundamentos de ML      Mastery: Learning      │
│   Module: Python para dados                            │
│    Topic: python-for-data        [done]   (0 pré-req) │
│    Topic: ml-paradigms-overview  [learning]            │
│   Module: Redes neurais                                 │
│    Topic: neural-networks-foundations                  │
│       ⚠ pré-requisito pendente: ml-fundamentals-...     │
│ Learning Track: LLM Fundamentals          [░░░░░] 0%  │
│  ...                                                    │
└──────────────────────────────────────────────────────┘
```

**Passos:**
1. Usuário navega pela árvore Learning Track → Skill → Module → Topic.
2. Cada Topic mostra: status de progresso de conteúdo, Mastery State da Skill-mãe (não do Topic — Mastery é por Skill), e pré-requisitos pendentes sinalizados visualmente.
3. Usuário pode reordenar/editar manualmente Topics e Modules (FR-02, critério de aceitação 9) — isso não altera Mastery State, só a estrutura/sequência.
4. Clicar em um Topic abre o Topic Detail.

## 4. Topic Detail

**Objetivo:** tela de trabalho de um Topic — objetivos de aprendizagem, recursos, atividades, notas e ponto de entrada para Study Session.

```
┌─ Topic: neural-networks-foundations ────────────────┐
│ Skill: Fundamentos de ML · Mastery: Learning          │
│ Pré-requisitos: ml-fundamentals-supervised... [ok]    │
│                                                        │
│ Objetivos de aprendizagem:                            │
│  - Explicar forward/backprop com palavras próprias    │
│  - Descrever o papel de uma função de ativação        │
│                                                        │
│ Recursos:                                              │
│  [primary] 3Blue1Brown — Neural Networks   [not_started]│
│  [practice] fast.ai — Lição 1              [not_started]│
│                                                        │
│ Atividades:                                            │
│  [ ] Assistir série 3Blue1Brown (video, 2h)            │
│  [ ] Rodar notebook da Lição 1 (practice, 2h)          │
│                                                        │
│ Notas (Study Notes) · [+ Nova nota]                    │
│                                                        │
│ [Iniciar Study Session neste Topic]                    │
└──────────────────────────────────────────────────────┘
```

**Passos:**
1. Usuário revisa objetivos de aprendizagem — são o critério de avaliação de domínio, não de conclusão (ver `CONTEXT.md`).
2. Marca status de consumo dos Resources (`not_started` → `in_progress` → `done`).
3. Conclui Activities associadas — isso avança progresso de conteúdo do Topic, não o Mastery State da Skill.
4. Registra Study Notes (resumo, explicação própria, dúvida, exemplo) — editor markdown mínimo (negrito, itálico, heading, lista, código, toggle de visualização), sem recursos de grafo/backlink (ver `docs/data-model-v1.md`).
5. Pode iniciar uma Study Session diretamente deste Topic.
6. Quando o usuário sente que domina o Topic/Skill, pode disparar um Assessment (fora do escopo do V1 — V2) para gerar Evidence real de Mastery.

## 5. Study Session

**Objetivo:** registrar tempo efetivo de estudo com início/pausa/fim (FR-07), ligado a um Topic/Activity.

```
┌─ Study Session — em andamento ───────────────────────┐
│ Topic: neural-networks-foundations                     │
│ Activity: Assistir série 3Blue1Brown                   │
│ Tempo: 00:42:13                      [Pausar] [Concluir]│
│                                                         │
│ Nota rápida desta sessão: [___________________]        │
└────────────────────────────────────────────────────────┘
```

**Passos:**
1. Usuário inicia a sessão (de uma Activity específica ou de forma livre associada a um Topic).
2. Pode pausar e retomar — duração real é acumulada, não apenas início/fim.
3. Ao concluir, registra duração real (planejada vs. realizada) e pode deixar uma Study Note associada à sessão — é a mesma Study Note (e o mesmo editor) do Topic Detail, associada tanto ao Topic quanto à Session; não é um campo de texto separado.
4. Sessão concluída aparece no histórico do Dashboard e conta para as horas estudadas da semana.

## Relação entre os fluxos

```
Onboarding (uma vez) ──► Dashboard (diário) ──► Topic Detail ──► Study Session
                              ▲                        │
                              └──────── Roadmap ◄───────┘
```

Onboarding alimenta o estado inicial; Dashboard é o ponto de entrada diário; Roadmap é a navegação estrutural; Topic Detail e Study Session são onde o trabalho de fato acontece.
