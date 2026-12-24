# Módulo curriculum

Hierarquia do currículo: **Learning Track → Skill → Module → Topic** (termos em [`CONTEXT.md`](../../../../../../../CONTEXT.md), modelo lógico em [`docs/data-model-v1.md`](../../../../../../../docs/data-model-v1.md)).

## Decisão: o currículo é compartilhado, não escopado por usuário

As tabelas `learning_tracks`, `skills`, `modules`, `topics`, `topic_prerequisites`, `learning_objectives` e `learning_resources` **não têm `user_id`**. Existe uma única definição de currículo, igual para todos os usuários e reimportável a partir de `curriculum/*/track.yaml` e `topics.yaml`.

- **Por quê:** o currículo é estrutura, não estado do usuário. Copiá-lo por usuário duplicaria linhas e obrigaria cada reimportação a atualizar todas as cópias.
- **A regra "dados sempre isolados por usuário" continua valendo** para o estado do usuário (`UserTopicProgress`, `UserResourceStatus`, `Evidence`, `UserSkillMastery`...). Ele fica em tabelas próprias, com `user_id` e uma referência ao Topic ou à Skill.
- Nenhuma coluna de progresso ou de Mastery entra nestas tabelas (ADR-0003). O `status` dos recursos nos YAMLs é estado do usuário (`UserResourceStatus`), não coluna de `learning_resources`.

## Desenho físico

### Hierarquia

Migration: `V3__curriculum_hierarchy.sql`.

| Escolha | Motivo |
|---|---|
| `id bigint` identity | Chave interna e estável para FKs. O identificador público é o `slug`. |
| `slug` único na tabela inteira, não só dentro do pai | O Topic é buscado só pelo slug, e os pré-requisitos dos YAMLs referenciam Topics de outras trilhas pelo id. Os quatro níveis seguem a mesma regra. |
| `slug` em kebab-case, por `check` | É o formato já usado nos YAMLs e vai em URLs. |
| `sort_order` nas quatro tabelas | É o `order` do modelo lógico (`order` é palavra reservada em SQL). Não é único: assim o importador pode reordenar linha a linha. Desempate na leitura: `id`. |
| FKs sem `on delete cascade` | Apagar um nível que ainda tem filhos falha, em vez de levar junto o que depende dele. |
| Índice `(pai, sort_order)` | O Postgres não indexa FKs sozinho. Atende "filhos de X, em ordem". |
| `difficulty` como `text` + `check`, em maiúsculas | Mesmo nome do enum `Difficulty`, sem conversor. Nos YAMLs o valor é minúsculo: o importador converte. |
| `estimated_hours integer`, maior que zero | Todas as estimativas dos YAMLs são horas inteiras. |
| `learning_tracks.kind`: `TECHNICAL`, `ENGLISH` (`V5__learning_track_kind.sql`), sem valor padrão | O Inglês é uma trilha própria, cuja carga nunca é somada à técnica (`CONTEXT.md`). Sem padrão, ninguém classifica uma trilha sem perceber. |

As entidades são records do Spring Data JDBC que guardam o id do pai, sem navegação entre objetos.

### Detalhes do Topic

Migration: `V4__topic_prerequisites_objectives_resources.sql`. Valem as mesmas escolhas da hierarquia (ids, `sort_order`, FKs sem cascade, enums como `text` + `check` em maiúsculas), mais estas:

| Escolha | Motivo |
|---|---|
| `topic_prerequisites` com chave primária `(topic_id, prerequisite_topic_id)`, sem `id` | A linha é só o par. A chave impede duplicatas. |
| `check (topic_id <> prerequisite_topic_id)` | Um Topic não é pré-requisito de si mesmo. Ciclos entre dois ou mais Topics **não** são barrados pelo banco: um `check` só enxerga a própria linha. |
| Índice em `prerequisite_topic_id` | Atende "quem depende de X", usado ao excluir um Topic. |
| `type`: `COURSE`, `BOOK`, `VIDEO`, `ARTICLE`, `DOCS`, `PRACTICE`; `priority`: `PRIMARY`, `COMPLEMENTARY`, `PRACTICE` | São os valores do formato em [`curriculum/README.md`](../../../../../../../curriculum/README.md). |
| `url` opcional, mas nunca vazia | Alguns recursos dos YAMLs não têm link (`url: ""`). O importador grava `null`. |

`TopicPrerequisiteRepository` só adiciona, remove e consulta: não há o que atualizar em uma linha que é só a chave.

### Progresso do usuário

Migration: `V6__user_topic_progress.sql`. É estado do usuário, não definição de currículo: tem `user_id` e passa por `UserScopedJdbc`.

`PUT /api/topics/{slug}/progress` com `{"status": "not_started" | "in_progress" | "done"}` responde 200 com `status`, `startedAt` e `completedAt`; `400 invalid_request` para corpo ou status inválido; `404 not_found` se o Topic não existe. Qualquer status pode seguir qualquer outro:

| Novo status | `started_at` | `completed_at` |
|---|---|---|
| `not_started` | apagado | apagado |
| `in_progress` | mantido, ou agora se estava vazio | apagado |
| `done` | mantido, ou agora se estava vazio | mantido se já estava `done`, senão agora |

Sem linha na tabela, o Topic está `not_started`, ou `in_progress` com `startedAt` nulo se o usuário já começou ou concluiu alguma Activity dele. Isso é calculado em `TopicProgressRepository.findAll`, que só lê as tabelas do módulo [`execution`](../execution/README.md#decisão-a-activity-coloca-o-topic-em-andamento-mas-nunca-o-conclui). Com linha, inclusive `not_started`, vale o que o usuário marcou. O banco recusa timestamps que não combinam com o status.

**Progresso não é Mastery** (ADR-0003): esta escrita só altera `user_topic_progress`. O `TopicProgressIntegrationTest` registra toda tabela escrita durante a requisição e falha se aparecer outra, inclusive tabelas criadas no futuro.

`GET /api/curriculum/progress` responde `{"tracks": [{id, slug, title, kind, doneTopics, totalTopics}]}`, na ordem do currículo. Só Topics `done` contam. Trilhas sem progresso, ou sem Topics, também vêm, com zero. Não há total geral, porque o Inglês nunca se soma às trilhas técnicas (`CONTEXT.md`), nem Mastery (ADR-0003). O percentual é calculado pelo cliente.

### Status dos recursos

Migration: `V12__user_resource_statuses.sql`. Segue o progresso do Topic: tem `user_id`, passa por `UserScopedJdbc`, e sem linha o recurso está `not_started`.

`PUT /api/resources/{id}/status` com `{"status": "not_started" | "in_progress" | "done"}` responde 200 com `{"status"}`; `400 invalid_request` para corpo, status ou id inválido; `404 not_found` se o recurso não existe. Qualquer status pode seguir qualquer outro. Não há timestamps, porque o modelo não os prevê. O recurso é identificado pelo `id`, que vem no `GET /api/topics/{slug}`: ele não tem slug.

Marcar um recurso não muda o progresso do Topic, o status da Activity gerada dele nem o Mastery.

**Exclusão**: a chave para `learning_resources` não age no `delete`, como as demais.

- Excluir o **Topic** falha com 409 se algum usuário tem status em um recurso dele. Com `cascade`, os status sumiriam sem aviso, porque a exclusão do Topic apaga os recursos.
- Excluir só o **recurso** apaga antes, na mesma transação, o status de todos os usuários nele. Ver [Excluir só um recurso](#excluir-só-um-recurso).

## Edição manual

`CurriculumEditController` → `CurriculumEditor`. Endpoints e erros em [`backend/README.md`](../../../../../../README.md#editar-o-currículo).

- **Quem pode editar**: no V1, qualquer usuário com sessão. A mudança vale para todos, porque o currículo é compartilhado.
- **O slug não muda**: ele casa a linha com os YAMLs e vai em URLs. Mudar de pai também não é oferecido.
- **A reimportação vence**: ela sobrescreve as edições das linhas que estão nos YAMLs e recria as que foram excluídas. Para uma mudança definitiva nelas, edite o YAML.

### Ordem de Modules e Topics

`POST /api/modules/{slug}/move` e `/api/topics/{slug}/move` sobem ou descem o item uma posição, dentro do mesmo pai.

| Escolha | Motivo |
|---|---|
| O cliente manda a direção, não a lista inteira | O movimento parte da ordem que está no banco. Movimentos simultâneos se somam, em vez de um desfazer o outro. |
| `for update` no pai durante a transação | Movimentos no mesmo pai esperam a vez, e nenhum irmão novo entra no meio. |
| Os irmãos são renumerados a partir de 1, e só quem muda de número é gravado | `sort_order` não é único: exclusões deixam lacunas e a reimportação pode deixar empates. |

- **A ordem vale para todos os usuários**, como o resto do currículo, e muda também a ordem de `GET /api/activities/next`. Progresso, Evidence e Mastery não são escritos (ADR-0003).
- **A reimportação volta à ordem do arquivo**: os itens dos YAMLs recebem de novo 1, 2, 3... Os criados só pela API mantêm o número que tinham e podem empatar com um deles; o desempate é o `id`. Para uma ordem definitiva, edite o YAML.

### Pré-requisitos

`TopicPrerequisiteController` → `TopicPrerequisiteEditor`.

- **Ciclos**: a linha é inserida e, na mesma transação, `PrerequisiteCycle` (o mesmo do importador) procura um ciclo no grafo inteiro. Se houver, tudo é desfeito e a resposta é 409 com o caminho.
- **Gravações simultâneas**: duas inclusões válidas sozinhas podem formar um ciclo juntas. Por isso a inclusão trava `topic_prerequisites` (`share row exclusive`) antes de inserir: espera qualquer outro escritor, inclusive o importador, e enxerga o que ele gravou. Leituras não esperam. Os Topics são travados antes da tabela, na mesma ordem da exclusão de Topic, para não haver deadlock.
- **Reimportação**: um pré-requisito dos YAMLs que foi removido pela API volta. Um que foi adicionado pela API fica e aparece como `missing`; se formar um ciclo com os YAMLs, a importação falha até ele ser removido.

### O que a exclusão faz

Quem decide se um item está em uso são as chaves estrangeiras, não consultas prévias. Assim a regra vale também para tabelas criadas depois, e a operação inteira é desfeita quando uma delas recusa.

| Ao excluir um Topic | O que acontece |
|---|---|
| Outro Topic o tem como pré-requisito | 409 com a lista dos dependentes |
| Progresso, status de recurso, status de Activity, Activity editada ou removida por um usuário, Task ou qualquer outra linha que aponte para o Topic, seus recursos ou suas Activities, de qualquer usuário | 409. Um progresso que voltou para `not_started` ainda é uma linha, e também bloqueia. |
| Objetivos, recursos e os pré-requisitos que o próprio Topic declara | excluídos junto: são a definição dele |
| Activities geradas dos recursos dele | excluídas junto: são derivadas, e a geração as recria se o Topic voltar |
| Activities sem recurso de origem, como as criadas por um usuário | 409: não vieram do currículo |

Skill com Modules ou com Evidence, e Module com Topics, também respondem 409.

**Para uma tabela nova que aponte para o currículo ou para `activities`**: não use `on delete cascade` nem `set null` nessa chave, porque a exclusão apagaria ou soltaria dados do usuário em vez de falhar. O `CurriculumEditIntegrationTest` verifica isso.

### Excluir só um recurso

`TopicContentController` → `TopicContentEditor`, que também cria e edita objetivos e recursos. `DELETE /api/resources/{id}` faz tudo em uma transação:

| Dado | O que acontece | Motivo |
|---|---|---|
| Status do recurso, de **todos** os usuários | é apagado | Sem o recurso, ele não significa nada, e o recurso é o mesmo para todos. Se o status de outro usuário barrasse a exclusão, ninguém conseguiria removê-lo pela aplicação. |
| Activity gerada dele, sem histórico | é apagada | É derivada do recurso. |
| Activity gerada dele, com histórico de **qualquer** usuário | fica, com `learning_resource_id` nulo e o mesmo id; status, Tasks, Study Sessions e edições não mudam | O estudo aconteceu. Responder 409 travaria o recurso para sempre, porque não há como apagar esses dados pela aplicação. |
| Linha de uma tabela que este código não conhece | 409 `in_use`, e nada é apagado | Dado novo não some sem que alguém decida. |

- **Histórico** é um status `IN_PROGRESS` ou `DONE`, uma Task, uma Study Session ou uma edição da Activity. Um status que voltou a `NOT_STARTED` e uma Activity que o usuário removeu equivalem a não ter linha, e não contam.
- **O custo de manter a Activity**: ela continua visível para todos os usuários (cada um pode removê-la para si), não acompanha mais o currículo e impede a exclusão do Topic. Se o recurso voltar por uma reimportação, ganha uma Activity nova, ao lado dela.
- **Exceção à regra do `@SharedData`**: `TopicContentEditor` apaga linhas de outros usuários, o que o `UserScopedJdbc` não permite. É restrita a esta exclusão e não devolve dado de ninguém.
- **Criar ou editar um recurso `PRIMARY`** não mexe nas Activities na hora: elas são geradas quando a [aplicação sobe](../execution/README.md#decisão-activities-mínimas-geradas-dos-recursos-primários).
- **Reimportação**: um objetivo ou recurso criado aqui pode ser assumido por um item novo dos YAMLs que case com ele, pelas regras do [importador](#importador).

## Leitura

`CurriculumReadController` → `CurriculumReader`, só com `select`. Todo item do currículo traz `id` e `slug`.

- `GET /api/curriculum/tree`: `{"tracks": [{id, slug, title, kind, skills: [{id, slug, title, description, modules: [{id, slug, title, topics: [{id, slug, title, difficulty, estimatedHours, status, prerequisites: [{id, slug, title, status}]}]}]}]}]}`. Níveis sem filhos vêm com lista vazia, e sem currículo importado `tracks` é `[]`.
- `GET /api/topics/{slug}`: `{id, slug, title, difficulty, estimatedHours, learningTrack: {id, slug, title, kind}, skill, module, learningObjectives: [{id, description}], learningResources: [{id, type, title, url, priority, notes, status}], prerequisites: [{id, slug, title, status}], progress: {status, startedAt, completedAt}}`. `url`, `notes`, `startedAt` e `completedAt` podem ser `null`.

`status` e `progress` são o progresso de conteúdo do usuário da sessão, com os mesmos valores do `PUT /api/topics/{slug}/progress`; em `learningResources`, `status` é o do `PUT /api/resources/{id}/status`. Um pré-requisito está pendente quando o `status` dele não é `done`.

| Escolha | Motivo |
|---|---|
| Enums do currículo em maiúsculas, com o nome gravado no banco | Igual a Goals e Activities. O `status` é a exceção: segue o `PUT` de progresso, em minúsculas. |
| Ordem pela posição nas listas, sem expor `sort_order` | O cliente não precisa reordenar. Pré-requisitos não têm ordem própria e seguem a do currículo. |
| Só pré-requisitos diretos | É o que o YAML declara. |
| Uma transação `REPEATABLE READ` por leitura | São várias consultas: sem isso, uma importação simultânea poderia aparecer pela metade. |
| Progresso como campo destas respostas, não em endpoint próprio | O Roadmap sai em uma requisição, e definição e progresso vêm da mesma transação. |
| Progresso lido por `TopicProgressRepository` e `ResourceStatusRepository` (`UserScopedJdbc`) | O `CurriculumReader` é `@SharedData`: o SQL dele só toca nas tabelas compartilhadas. |
| Sem Mastery | Progresso não é Mastery (ADR-0003). |

## Importador

`CurriculumImportCommand` (comando `import-curriculum`) → `CurriculumFiles` (lê e valida os YAMLs) → `CurriculumImporter` (grava, em uma transação) → `ImportReport`.

| Escolha | Motivo |
|---|---|
| Learning Track, Skill, Module e Topic casam pelo `slug` | É o identificador público. A linha pode mudar de título, de ordem e até de pai sem trocar de `id`. |
| Learning Resource casa pelo título e, se não achar, pela URL; nunca pela posição | O status de consumo de cada usuário aponta para a linha e não pode passar para outro recurso. |
| Learning Objective casa pelo texto e, se não achar, pela posição | Corrigir um texto atualiza a linha, em vez de deixar a versão antiga no banco. Nenhum dado do usuário aponta para objetivos. |
| Nada é excluído, nem pré-requisitos | O que saiu do YAML só aparece no relatório. Se um pré-requisito mantido no banco formar um ciclo com os novos, a importação falha e pede a exclusão manual dele. |
