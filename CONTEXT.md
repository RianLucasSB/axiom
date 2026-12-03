# Axiom

Axiom é um Personal Learning System: o usuário define objetivos profissionais, e o sistema transforma esses objetivos em currículo, atividades, sessões de estudo e revisões, acompanhando evidências de domínio ao longo do tempo. Único usuário inicial: o próprio criador, preparando-se para oportunidades de Forward Deployed Engineer (FDE) / AI Engineer.

## Language

### Objetivos e carreira

**Goal**:
Um objetivo profissional cadastrado pelo usuário, com descrição, prioridade e data-alvo opcional (ex.: "conseguir vaga de FDE").
_Avoid_: meta, target

**Career Track**:
Um caminho profissional de destino (ex.: FDE/AI Engineer, Software Engineer) usado para mapear competências necessárias e lacunas.
_Avoid_: career path, job track

### Currículo

**Learning Track** (Trilha):
Um agrupamento temático de alto nível do currículo técnico (ex.: AI Fundamentals, LLM Fundamentals, Agentic AI). Contém competências.
_Avoid_: course, path, curriculum section

**Skill** (Competência):
Uma capacidade mensurável que o usuário deve adquirir dentro de uma trilha. Tem estado de domínio próprio, distinto do progresso de conteúdo.
_Avoid_: competency, ability

**Module**:
Um agrupamento de tópicos dentro de uma competência, usado para organizar sequência de estudo.
_Avoid_: unit, section

**Topic** (Tópico):
A menor unidade de currículo que o usuário efetivamente estuda. Tem objetivos de aprendizagem, estimativa de duração, nível de dificuldade, recursos e pré-requisitos.
_Avoid_: lesson, subject

**Prerequisite** (Pré-requisito):
Uma dependência declarada entre tópicos: um Topic não deve ser recomendado como próximo passo enquanto seus pré-requisitos pendentes não estiverem satisfeitos. O usuário pode sobrescrever essa recomendação, registrando o motivo.
_Avoid_: dependency (use apenas no sentido técnico de software)

**Learning Objective** (Objetivo de aprendizagem):
Uma descrição explícita do que o usuário deve ser capaz de fazer ou explicar ao final de um Topic. Usado como critério de avaliação de domínio, não de conclusão de conteúdo.
_Avoid_: learning outcome

**Learning Resource** (Recurso):
Uma referência externa (URL, tipo, descrição, prioridade, status de consumo) associada a um Topic — livro, vídeo, artigo ou curso. Axiom armazena a referência e o progresso, nunca o conteúdo em si.
_Avoid_: material, content, course (quando genérico)

### Execução de estudo

**Activity** (Atividade):
Uma unidade de trabalho executável associada a um Topic, com tipo, duração estimada, prioridade e status. Uma Activity concluída não implica domínio da Skill correspondente.
_Avoid_: task (reservar "Task" para itens de checklist diário/semanal), exercise

**Study Session** (Sessão de estudo):
Um bloco de tempo iniciado, pausado e concluído pelo usuário, com duração planejada e realizada, usado para registrar o tempo efetivo de estudo.
_Avoid_: study block, focus session

**Routine Availability** (Disponibilidade):
O registro de horários recorrentes e exceções em que o usuário está livre para estudar, usado como insumo para o planejamento — nunca assumido como ilimitado.
_Avoid_: free time, schedule

### Domínio e evidências

**Mastery State** (Estado de domínio):
O nível de domínio de uma Skill, com valores Not Started, Learning, Needs Reinforcement e Mastered. É distinto e não decorre automaticamente da conclusão de Activities.
_Avoid_: progress (reservar "progress" para progresso de conteúdo/conclusão, nunca para domínio)

**Mastered**:
Estado de domínio que exige evidências configuráveis (explicação própria, avaliação, aplicação prática) — nunca apenas a conclusão de conteúdo.
_Avoid_: completed, done

**Needs Reinforcement**:
Estado de domínio atribuído por desempenho baixo em avaliação, dificuldade reportada pelo usuário ou revisão vencida.
_Avoid_: at risk, weak

**Evidence** (Evidência):
Um registro histórico e imutável — resultado de avaliação, explicação própria, aplicação prática — que sustenta ou revisa um Mastery State. Evidências antigas nunca são sobrescritas, apenas complementadas por novas.
_Avoid_: proof, result

### Conhecimento e revisão

**Study Note** (Nota):
Um registro pessoal — resumo, explicação própria, dúvida ou exemplo — associado a um Topic ou a uma Study Session.
_Avoid_: annotation, summary (quando usado isoladamente)

**Flashcard**:
Um cartão de revisão associado a um Topic, criado manualmente ou com assistência de IA, agendado via repetição espaçada.
_Avoid_: card, review card

**Review Schedule** (Agendamento de revisão):
A data e intervalo calculados para a próxima revisão de um Flashcard ou Topic, baseados em desempenho e repetição espaçada (ex.: FSRS).
_Avoid_: next review, spaced repetition date

**Assessment** (Avaliação):
Um conjunto de perguntas usado para testar domínio de uma Skill via recuperação ativa, gerando um Assessment Attempt com resultado que se torna Evidence.
_Avoid_: quiz, test

**Diagnostic** (Diagnóstico de competências):
Um Assessment inicial, feito dentro do produto pelo usuário autenticado (fluxo de onboarding, no primeiro acesso), cobrindo várias Skills de uma vez. Seu resultado é persistido como Evidence e define o Mastery State inicial de cada Skill — nunca é um processo externo ao produto. Pode ser refeito ou estendido quando novas Skills são adicionadas ao currículo.
_Avoid_: skill test, placement test, avaliação externa

### Orientação e adaptação

**Recommendation** (Recomendação):
Uma sugestão gerada pelo sistema — de reforço, revisão, avanço ou reagendamento — que o usuário pode aceitar, ajustar ou sobrescrever com motivo registrado. Nunca é aplicada automaticamente sem confirmação humana (human-in-the-loop).
_Avoid_: suggestion (usar apenas como sinônimo informal), auto-adjustment

### Carreira e portfólio

**Project Evidence**:
Um registro de projeto, repositório, documentação ou demonstração prática usado para compor o Career Readiness e, potencialmente, como Evidence de Mastery.
_Avoid_: portfolio item (usar apenas em contexto de UI)

**Job Application**:
Um registro de vaga, candidatura, entrevista e feedback, usado para comparar requisitos de mercado às Skills do usuário.
_Avoid_: application (sem contexto)

## Separação deliberada

**Currículo técnico vs. Inglês**: Inglês é uma trilha independente (English Track), com planejamento, métricas e carga horária próprios — nunca contabilizada junto à carga técnica de ~13h/semana nem misturada ao mesmo Learning Track hierárquico do currículo técnico.

**Content Progress vs. Mastery**: concluir Activities/Resources de um Topic avança o progresso de conteúdo, mas nunca altera o Mastery State de uma Skill por si só. Apenas Evidence altera o Mastery State.
