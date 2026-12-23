# Módulo execution

Activities, Study Sessions e Routine Availability (termos em [`CONTEXT.md`](../../../../../../../CONTEXT.md), modelo lógico em [`docs/data-model-v1.md`](../../../../../../../docs/data-model-v1.md)).

## Activities

Migration: `V9__activities.sql`. `GET /api/topics/{slug}/activities` lista as Activities do Topic com o status do usuário da sessão: prioridade mais alta primeiro e, na mesma prioridade, a ordem do currículo. Topic inexistente responde 404; Topic sem Activities, `[]`.

### Decisão: a definição é compartilhada, o status é do usuário

- `activities` não tem `user_id` nem `status`. As linhas vêm do currículo, que é igual para todos, e copiá-las por usuário obrigaria cada mudança do currículo a atualizar todas as cópias.
- `user_activity_statuses` guarda o que é pessoal: o status (`NOT_STARTED`, `IN_PROGRESS`, `DONE`), por `(user_id, activity_id)`, lido só por `UserScopedJdbc`. Sem linha, a Activity está `NOT_STARTED`.
- O status é progresso de conteúdo. Nada aqui escreve Evidence ou Mastery (ADR-0003).
- Ainda não existe Activity criada por um usuário. Quando existir (AXI-43), ela precisa de dono, e a listagem, de filtrar por ele.

### Decisão: Activities mínimas geradas dos recursos primários

A aplicação gera uma Activity por Learning Resource `PRIMARY`, sempre que sobe (`ActivityGeneration`). Isso inclui os comandos administrativos: depois de um comando que importe o currículo, a geração roda no fim do mesmo processo.

| Regra | Motivo |
|---|---|
| Título e tipo iguais aos do recurso | São os dados que existem; nada é inventado. |
| Duração = `estimated_hours` do Topic dividido igualmente entre os recursos primários | Os recursos não têm duração própria. É uma estimativa. |
| Prioridade `HIGH`; desempate pela ordem do recurso | Todas vêm de recursos primários. `MEDIUM` e `LOW` ficam para Activities de outras origens. |
| `learning_resource_id` único | Repetir a geração atualiza a linha em vez de duplicar, e o id (e o status dos usuários) se mantém. |
| A geração nunca apaga | Um recurso que deixa de ser primário mantém a Activity já gerada, porque pode haver status de usuários nela. Só a [exclusão de um Topic sem uso](../curriculum/README.md#o-que-a-exclusão-faz) apaga as Activities geradas dele. |

Topics sem recurso primário, como os de "entrega da fase", ficam sem Activities.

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
| Numa sessão concluída, `actual_duration_minutes` já desconta as pausas | Para somar ou listar, basta essa coluna; `ended_at - started_at` inclui as pausas. |
| A resposta traz `elapsedSeconds`, medido em `serverTime` | O cronômetro soma o tempo desde `serverTime` só se a sessão estiver `in_progress`. |
