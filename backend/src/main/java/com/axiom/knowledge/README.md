# Módulo knowledge

Study Notes (termo em [`CONTEXT.md`](../../../../../../../CONTEXT.md), modelo lógico em [`docs/data-model-v1.md`](../../../../../../../docs/data-model-v1.md)). Endpoints e erros em [`backend/README.md`](../../../../../../README.md#study-notes).

Migration: `V15__study_notes.sql`.

| Regra | Motivo |
|---|---|
| A nota exige um Topic ou uma Study Session, por `check` no banco e pela API | Uma nota sem nenhum dos dois não apareceria em tela alguma. |
| Nota criada numa sessão grava também o Topic da sessão | A nota da sessão aparece na lista do Topic. Informar um Topic diferente do da sessão é erro. |
| Topic e sessão não mudam depois de criada | A edição é do tipo e do conteúdo. |
| `(user_id, study_session_id)` é chave estrangeira composta | O banco recusa uma nota na sessão de outro usuário. |
| `content` é markdown puro, gravado sem alteração | Espaços no início têm significado em markdown. Não há sanitização aqui: quem exibe deve usar o componente `markdown-editor` do frontend, que renderiza com segurança. |
| Até 20.000 caracteres (unidades UTF-16, como o `length` do JavaScript), limite só na API | É um limite de UX, não de armazenamento. Mudá-lo não exige migration. |
| Nota não é Evidence, nem do tipo `explanation` | Só Evidence altera o Mastery (ADR-0003). Escrever uma nota só altera `study_notes`. |

## O que acontece com a nota numa exclusão

Vale a regra do [currículo](../curriculum/README.md#o-que-a-exclusão-faz): dados do usuário nunca somem nem são desligados em silêncio.

| Ao excluir | O que acontece |
|---|---|
| Topic com notas de qualquer usuário | recusado: 409 `in_use`. As notas precisam ser excluídas antes. |
| Study Session com notas | recusado pelo banco. Ainda não existe endpoint que exclua sessões; quando existir, ele precisa tratar essa recusa. |
| Usuário | as notas dele são excluídas junto |

As duas primeiras chaves não têm `on delete`. `set null` na sessão preservaria o texto, mas apagaria sem aviso o registro de onde ele foi escrito.
