# Modelo de dados — V1 (lógico, não físico)

Escopo: apenas as entidades necessárias para os fluxos em `docs/flows.md` e os requisitos funcionais FR-01 a FR-10 (PRD seção 8) mais o Diagnostic (ADR-0002). Entidades de V2+ (Flashcard, Assessment completo, Calendar, Recommendation, Career Readiness) estão listadas no PRD seção 15 e no `curriculum/`, mas fora deste documento.

Por decisão de escopo (PRD seção 15): **o desenho físico (tipos de coluna, índices, migrations) acontece na implementação da Foundation, não aqui.** Este documento fixa entidades, atributos essenciais e relacionamentos — o suficiente para validar que os fluxos desenhados têm onde guardar seus dados.

## Identity & Profile

- **User** — id, email, name, timezone, created_at
- **LoginIdentity** — user_id, auth_method (password | google), password_hash (só password), google_subject (só google), created_at *(um User pode ter os dois métodos, no máximo um de cada; substitui o antigo `User.auth_method` — ADR-0004)*
- **UserPreference** — user_id, study_window_start, study_window_end, weekly_hours_target *(criada vazia junto com o User)*

## Goals & Career (parte mínima usada no Onboarding)

- **Goal** — id, user_id, career_track_id, title, description (nullable), priority (high | medium | low), target_date (nullable)
- **CareerTrack** — id, name *(id legível, ex.: `fde-ai-engineer`; valores fixos no V1: FDE/AI Engineer, Software Engineer — PRD seção 6)*
- Goal → CareerTrack: muitos-para-um

## Curriculum

- **LearningTrack** — id, slug, title, kind (technical | english), order *(`kind` separa o Inglês das trilhas técnicas: a carga horária dele nunca é somada à técnica — `CONTEXT.md`, "Separação deliberada")*
- **Skill** — id, learning_track_id, slug, title, description, order
- **Module** — id, skill_id, slug, title, order
- **Topic** — id, module_id, slug, title, difficulty, estimated_hours, order
- **TopicPrerequisite** — topic_id, prerequisite_topic_id *(muitos-para-muitos em Topic, sem auto-referência)*
- **LearningObjective** — id, topic_id, description, order
- **LearningResource** — id, topic_id, type (course | book | video | article | docs | practice), title, url (nullable), priority (primary | complementary | practice), notes, order

Estas entidades são populadas pelo comando `import-curriculum` (ver `backend/README.md`), a partir de `curriculum/*/track.yaml` (LearningTrack, Skill e Module) e `curriculum/*/topics.yaml` (Topic e seus detalhes). Reimportar atualiza as linhas existentes sem trocar os ids e nunca exclui nada, porque o estado do usuário aponta para elas. Skill, Module e Topic também podem ser criados, editados e excluídos pela API; a reimportação sobrescreve essas edições nas linhas que estão nos YAMLs. A `order` de Modules e Topics também pode ser mudada pela API, dentro do mesmo pai, e volta à do arquivo na reimportação.

## Progresso do usuário sobre o Curriculum

Separado das definições de currículo (que são compartilháveis/reimportáveis) porque representam estado do usuário, não estrutura:

- **UserTopicProgress** — user_id, topic_id, status (not_started | in_progress | done), started_at, completed_at
- **UserResourceStatus** — user_id, resource_id, status (not_started | in_progress | done) *(sem linha, `not_started`; bloqueia a exclusão do Topic; excluir só o recurso apaga o status de todos os usuários nele)*

## Mastery & Evidence (ver ADR-0003)

- **Evidence** — id, user_id, skill_id, type (diagnostic | assessment_result | self_explanation | practical_application), diagnostic_answer (só em diagnostic: never_seen | seen_not_mastered | partially_mastered | well_mastered), source_ref (tabela + id de origem), recorded_at, summary
- **UserSkillMastery** *(projeção, não editável diretamente)* — user_id, skill_id, state (not_started | learning | needs_reinforcement | mastered), last_evidence_id, updated_at

`Evidence` é imutável por triggers no banco e só é removida junto com o próprio User. `UserSkillMastery` só existe com uma `Evidence` do mesmo User e Skill em `last_evidence_id`; sem linha, o estado é `not_started`.

Regra: `UserSkillMastery.state` só é recalculado quando uma nova `Evidence` é criada. Nenhum endpoint de API escreve `state` diretamente.

## Learning Execution

- **Activity** — id, user_id (nullable), topic_id, learning_resource_id (nullable), type, title, estimated_duration_minutes, priority (high | medium | low), order *(sem `user_id`, é compartilhada e gerada dos recursos primários; com `user_id`, foi criada pelo usuário e só existe para ele)*
- **UserActivityOverride** — user_id, activity_id, hidden, type, title, estimated_duration_minutes, priority *(o que o usuário editou ou removeu em uma Activity compartilhada; não afeta os outros usuários nem é desfeito pela geração)*
- **UserActivityStatus** — user_id, activity_id, status (not_started | in_progress | done) *(sem UserTopicProgress gravado, uma Activity iniciada ou concluída faz o Topic aparecer in_progress; nunca o conclui)*
- **StudySession** — id, user_id, activity_id (nullable), topic_id, planned_duration_minutes (nullable), actual_duration_minutes, started_at, ended_at, accumulated_ms, running_since (nullable), status (planned | in_progress | paused | completed) *(remover a Activity deixa `activity_id` nulo; no máximo uma `in_progress` ou `paused` por User; `planned` ainda não existe)*
- **Task** — id, user_id, title, date, source_activity_id (nullable), status (pending | done) *(itens do checklist diário/semanal — FR-08; concluir uma Task vinculada conclui a Activity para o usuário; remover a Activity deixa a Task avulsa)*
- **RoutineAvailability** — id, user_id, day_of_week, start_time, end_time, is_exception, exception_date (nullable)

## Knowledge (mínimo usado no Topic Detail / Study Session do V1)

- **StudyNote** — id, user_id, topic_id (nullable), study_session_id (nullable), content, type (summary | explanation | question | example), created_at

`content` é **markdown puro**, armazenado como `TEXT` (Postgres), sem limite artificial de tamanho por preocupação de espaço: `TEXT`/`VARCHAR` sem limite têm armazenamento idêntico, de tamanho variável — ocupam só o que foi escrito — e valores grandes (~2KB+) são automaticamente movidos para armazenamento TOAST comprimido pelo próprio Postgres. Um limite, se existir, deve ser por UX (evitar colar conteúdo gigante numa nota), nunca por custo de armazenamento. O editor de notas (Topic Detail e Study Session) é o mesmo componente — a nota escrita durante uma Study Session é a mesma `StudyNote`, associada tanto ao `topic_id` quanto ao `study_session_id`, e aparece na lista de notas do Topic depois.

Ao menos um entre `topic_id` e `study_session_id` é obrigatório. O limite por UX é de 20.000 caracteres, aplicado na API. Topic e Study Session com notas não podem ser excluídos.

## Diagnostic (ADR-0002)

Não é uma tabela nova — é um `Evidence` com `type = diagnostic`, gerado em lote durante o Onboarding, uma linha por Skill respondida. O fluxo de onboarding em si não precisa de tabela própria: ele é um estado de UI (user ainda não tem nenhuma Evidence) resolvido ao criar as primeiras Evidences do usuário. `GET /api/me` o expõe como `onboardingRequired`.

## Relacionamentos principais

```
User ──1:N── LoginIdentity
User ──1:1── UserPreference
User ──1:N── Goal ──N:1── CareerTrack
User ──1:N── UserTopicProgress ──N:1── Topic ──N:1── Module ──N:1── Skill ──N:1── LearningTrack
Topic ──N:N── Topic (TopicPrerequisite)
Topic ──1:N── LearningObjective
Topic ──1:N── LearningResource ──1:N── UserResourceStatus (por User)
Topic ──1:N── Activity ──1:N── StudySession ──N:1── User
Activity ──1:N── UserActivityStatus (por User)
Activity ──1:N── UserActivityOverride (por User)
User ──1:N── Activity (só as que ele criou)
Skill ──1:N── Evidence ──N:1── User
Skill ──1:1── UserSkillMastery (por User) ──N:1── Evidence (last_evidence_id)
User ──1:N── StudyNote ──N:1── Topic / StudySession (opcional)
User ──1:N── Task ──N:1── Activity (opcional)
User ──1:N── RoutineAvailability
```

## Fora do escopo deste documento (V2+)

Flashcard, ReviewSchedule, ReviewAttempt, Question/Assessment completo, Project/ProjectEvidence, JobApplication/InterviewRecord, CalendarConnection/CalendarEventReference, Recommendation — ver PRD seção 15 para a lista conceitual completa.
