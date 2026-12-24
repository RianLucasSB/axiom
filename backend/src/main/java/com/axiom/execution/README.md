# Módulo execution

Activities, Tasks, Study Sessions e Routine Availability (termos em [`CONTEXT.md`](../../../../../../../CONTEXT.md), modelo lógico em [`docs/data-model-v1.md`](../../../../../../../docs/data-model-v1.md)).

## Activities

Migrations: `V9__activities.sql` e `V16__user_activities.sql`. `GET /api/topics/{slug}/activities` lista as Activities do Topic com o status do usuário da sessão: prioridade mais alta primeiro e, na mesma prioridade, a ordem do currículo. Topic inexistente responde 404; Topic sem Activities, `[]`.

### Decisão: a definição é compartilhada, o status é do usuário

- `activities` não tem `user_id` nem `status`. As linhas vêm do currículo, que é igual para todos, e copiá-las por usuário obrigaria cada mudança do currículo a atualizar todas as cópias.
- `user_activity_statuses` guarda o que é pessoal: o status (`NOT_STARTED`, `IN_PROGRESS`, `DONE`), por `(user_id, activity_id)`, lido só por `UserScopedJdbc`. Sem linha, a Activity está `NOT_STARTED`.
- O status é progresso de conteúdo. Nada aqui escreve Evidence ou Mastery (ADR-0003).
- `PUT /api/activities/{id}/status` com `{"status": "NOT_STARTED" | "IN_PROGRESS" | "DONE"}` responde 200 com `{"status"}`; `400 invalid_request` para corpo, status ou id inválido; `404 not_found` se a Activity não existe. Qualquer status pode seguir qualquer outro. As Tasks da Activity não mudam.
- O que cada usuário criou, editou ou removeu fica [separado das linhas compartilhadas](#decisão-criar-editar-e-remover-valem-só-para-o-usuário).

### Decisão: criar, editar e remover valem só para o usuário

`ActivityEditController` → `ActivityEditor`. Endpoints em [`backend/README.md`](../../../../../../README.md#editar-activities).

| Ação | Na Activity criada pelo usuário | Na compartilhada |
|---|---|---|
| Criar | linha em `activities` com `user_id` | — |
| Editar | altera a linha | grava tipo, título, duração e prioridade em `user_activity_overrides` |
| Remover | apaga a linha | grava `hidden` em `user_activity_overrides` |

- **Por que não alterar a linha compartilhada**: os outros usuários veriam a mudança, e a geração a desfaria na próxima subida. A geração só escreve em `activities`, e só nas linhas com recurso, que o banco não deixa terem dono.
- **O custo**: uma Activity editada deixa de acompanhar o currículo para aquele usuário, e não há como desfazer a remoção pela aplicação.
- **Toda leitura em nome de um usuário usa a view `user_activities`**, filtrada por `user_id = :currentUserId`: as compartilhadas com os ajustes dele, sem as que ele removeu, mais as que ele criou. Não consulte `activities` direto. Uma Activity removida ou de outro usuário responde como inexistente em qualquer endpoint.
- `ActivityCatalog` é `@SharedData` e escreve em `activities`, que tem `user_id`: é uma exceção à regra dessa anotação, restrita às linhas sem dono.

Ao remover, na mesma transação e só nos dados do usuário:

| Dado | O que acontece | Motivo |
|---|---|---|
| Study Sessions | ficam, com `activity_id` nulo; tempo, Topic e notas não mudam | O tempo de estudo é histórico. Uma sessão em andamento continua. |
| Tasks | ficam no plano como avulsas, com o título e o status que tinham (`source_activity_id` nulo) | O plano guarda o que foi planejado. Recusar a remoção obrigaria a apagar Tasks antes. |
| Status da Activity | é apagado | Não há mais Activity para ele. O Topic pode deixar de aparecer `in_progress`, se era só por causa dela. |
| Progresso marcado no Topic, Mastery e Evidence | não mudam | ADR-0003 |

As chaves estrangeiras continuam sem ação no banco: quem solta as referências é o `ActivityEditor`, e uma tabela nova que aponte para `activities` precisa ser tratada nele.

### Decisão: a Activity coloca o Topic em andamento, mas nunca o conclui

Sem status marcado pelo usuário, o Topic aparece `in_progress` enquanto alguma Activity dele estiver `IN_PROGRESS` ou `DONE`. Isso é calculado na leitura pelo módulo [`curriculum`](../curriculum/README.md#progresso-do-usuário) e nunca é gravado.

| Situação | Progresso do Topic |
|---|---|
| Concluir uma Activity, pela tela ou por uma Task | `in_progress` |
| Concluir todas | Continua `in_progress`. Concluir o Topic é decisão do usuário. |
| Reabrir a única Activity iniciada | Volta a `not_started` |
| Reabrir só a Task | Não muda, porque a Activity continua `DONE` |
| O usuário já marcou um status no Topic, qualquer que seja | Vale o que ele marcou |

- **Por que calcular, e não gravar**: uma regra só cobre a tela e as Tasks, um clique errado se desfaz reabrindo a Activity, e este módulo não escreve em tabela de outro.
- **O custo**: `startedAt` vem `null` nesse caso, porque o status da Activity não guarda data.

### Decisão: Activities mínimas geradas dos recursos primários

A aplicação gera uma Activity por Learning Resource `PRIMARY`, sempre que sobe (`ActivityGeneration`). Isso inclui os comandos administrativos: depois de um comando que importe o currículo, a geração roda no fim do mesmo processo.

| Regra | Motivo |
|---|---|
| Título e tipo iguais aos do recurso | São os dados que existem; nada é inventado. |
| Duração = `estimated_hours` do Topic dividido igualmente entre os recursos primários | Os recursos não têm duração própria. É uma estimativa. |
| Prioridade `HIGH`; desempate pela ordem do recurso | Todas vêm de recursos primários. `MEDIUM` e `LOW` ficam para Activities de outras origens. |
| `learning_resource_id` único | Repetir a geração atualiza a linha em vez de duplicar, e o id (e o status dos usuários) se mantém. |
| A geração nunca apaga | Um recurso que deixa de ser primário mantém a Activity já gerada, porque pode haver status de usuários nela. Só apagam Activities geradas a [exclusão de um Topic sem uso](../curriculum/README.md#o-que-a-exclusão-faz) e a [de um recurso](../curriculum/README.md#excluir-só-um-recurso), que mantém as que têm histórico. |

Topics sem recurso primário, como os de "entrega da fase", ficam sem Activities.

## Próximas atividades

`GET /api/activities/next` sugere o primeiro Topic, na ordem do currículo, que não está concluído e cujos pré-requisitos diretos estão todos concluídos. Não usa IA nem grava nada.

| Regra | Motivo |
|---|---|
| Uma sugestão para as trilhas técnicas e outra para o Inglês | O Inglês é uma trilha independente (`CONTEXT.md`). Com uma sugestão só, ele apareceria apenas depois de todo o currículo técnico. |
| Só `DONE` satisfaz um pré-requisito | Um pré-requisito em andamento ainda está pendente. |
| Mastery não entra na regra nem na resposta | A sugestão depende de progresso de conteúdo (ADR-0003). |
| `satisfiedPrerequisites`, `inProgress` e `trackKind` compõem o motivo | O backend decide; o frontend só escreve a frase. |
| Topic sem Activities pendentes continua sugerido, com `activities` vazia | Pulá-lo travaria os Topics que dependem dele. |

## Tasks

Migration: `V13__tasks.sql`. Uma Task é um item do checklist de um dia (FR-08). Pode ser avulsa ou vinculada a uma Activity (`source_activity_id`). Endpoints e erros em [`backend/README.md`](../../../../../../README.md#plano-do-dia-tasks).

### Decisão: concluir a Task conclui a Activity, e só isso se propaga

| Ação | Efeito na Activity de origem |
|---|---|
| Concluir a Task | O status do usuário nela vira `DONE`, na mesma transação. Repetir a conclusão dá o mesmo resultado. |
| Reabrir a Task (`PENDING`) | Nenhum: a Activity continua `DONE`. |
| Remover a Task, concluída ou não | Nenhum. |
| Adicionar ao dia uma Activity já `DONE` | Nenhum. A Task nasce `PENDING`, por exemplo para rever o conteúdo. |

- **Por que reabrir não desfaz**: a mesma Activity pode estar em vários dias e pode ser concluída fora do plano. A Task não sabe se foi ela que a concluiu, e desfazer apagaria progresso registrado por outro caminho. O custo: quem marca uma Task por engano precisa reabrir também a Activity, no Topic Detail.
- **O contrário não acontece**: mudar o status da Activity não altera as Tasks dela.
- **Um lugar só grava o status da Activity**: `ActivityRepository.saveStatus`, usado pelas Tasks e pelo `PUT` de status.
- É progresso de conteúdo: nada aqui escreve Evidence, Mastery ou o progresso do Topic (ADR-0003). O progresso do Topic só [reflete](#decisão-a-activity-coloca-o-topic-em-andamento-mas-nunca-o-conclui) a Activity na leitura.

### Outras decisões

| Escolha | Motivo |
|---|---|
| Excluir um Topic não leva as Tasks das Activities dele (chave estrangeira sem ação) | É a [regra das tabelas que apontam para `activities`](../curriculum/README.md#o-que-a-exclusão-faz). Excluir o Topic dela responde 409 `in_use`, e a Task fica intacta. Para excluir, remova antes as Tasks, de todos os usuários. Já quem remove a própria Activity [fica com a Task avulsa](#decisão-criar-editar-e-remover-valem-só-para-o-usuário). |
| O título é copiado da Activity na criação, ou é o que o usuário enviar | O plano guarda o que foi planejado, mesmo que o currículo mude depois. Um título próprio serve para dividir uma Activity longa entre dias. |
| Cada Activity entra uma vez por dia (`unique`) | Evita duplicata por clique repetido. Em outro dia ela pode entrar de novo. Tasks avulsas podem se repetir. |
| O cliente sempre envia a data | O dia é o do calendário do usuário; o servidor não precisa adivinhar o "hoje" dele. |
| A semana vai de segunda a domingo | Padrão ISO 8601. |

## Study Sessions

Migrations: `V11__study_sessions.sql` e `V14__study_sessions_pause.sql`. Endpoints em [`backend/README.md`](../../../../../../README.md#study-sessions).

| Regra | Motivo |
|---|---|
| Começa de um Topic ou de uma Activity, e `topic_id` é sempre gravado | A Activity já determina o Topic. Gravá-lo preserva o histórico se a Activity mudar de Topic. |
| Uma sessão ativa (`IN_PROGRESS` ou `PAUSED`) por usuário, garantida por índice único parcial | Uma consulta antes do `insert` deixaria passar duas requisições simultâneas. |
| Início, fim e duração vêm do `Clock` da aplicação | O cliente não informa horários, e os testes controlam o tempo. |
| Duração em minutos inteiros, arredondada para baixo | Uma sessão de menos de um minuto grava 0. `started_at` e `ended_at` guardam o valor exato. |
| Duração planejada opcional, sem valor padrão | Não se inventa um plano que o usuário não fez. |
| Concluir a sessão não muda o status da Activity nem do Topic | Tempo de estudo não é conclusão de conteúdo, nem Evidence (ADR-0003). |
| `accumulated_ms` soma os intervalos fechados; `running_since` marca o início do intervalo aberto | Pausar e concluir fecham o intervalo; retomar abre outro. Em milissegundos, para várias pausas não acumularem arredondamento. |
| Numa sessão concluída, `actual_duration_minutes` já desconta as pausas | Para listar, basta essa coluna (para somar, use `accumulated_ms`); `ended_at - started_at` inclui as pausas. |
| A resposta traz `elapsedSeconds`, medido em `serverTime` | O cronômetro soma o tempo desde `serverTime` só se a sessão estiver `in_progress`. |

### Horas da semana

`GET /api/sessions/current-week` soma as sessões `COMPLETED` do usuário na semana corrente. Não grava nada.

| Regra | Motivo |
|---|---|
| Semana de segunda a domingo, no `users.timezone` | A mesma semana das Tasks. Os limites são a meia-noite local, então a semana da mudança de horário de verão tem uma hora a mais ou a menos. |
| A sessão pertence inteira à semana em que **terminou** (`ended_at`) | Ela só conta depois de concluída, então aparece no total assim que o usuário conclui, e uma semana encerrada não muda mais. Dividi-la entre as semanas não é possível: os intervalos entre pausas não são guardados. |
| Soma `accumulated_ms`, não `actual_duration_minutes` | Os minutos são arredondados por sessão; somá-los perderia até um minuto em cada uma. |
| `technicalSeconds` e `englishSeconds`, além do total | A carga do Inglês nunca se mistura à carga técnica (`CONTEXT.md`). |

### Histórico recente

`GET /api/sessions/recent` lista as últimas sessões `COMPLETED` do usuário, da terminada mais recentemente para a mais antiga. Não grava nada.

| Regra | Motivo |
|---|---|
| No máximo 5 (`RecentStudySessionRepository.LIMIT`), sem parâmetro | É um resumo para o Dashboard, não uma busca. |
| `endedOn` é o dia de `ended_at` no `users.timezone` | É a data que ordena a lista e que define a semana em que a sessão conta. |
| `plannedDurationMinutes` pode ser nulo | A sessão não tinha duração planejada; a tela diz isso em vez de mostrar zero. |
| `activityTitle` vem de `user_activities` e pode ser nulo | Mostra o título como o usuário o editou. É nulo se a sessão começou do Topic ou se ele removeu a Activity; a sessão continua na lista. |
