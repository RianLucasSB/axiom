# Módulo curriculum

Hierarquia do currículo: **Learning Track → Skill → Module → Topic** (termos em [`CONTEXT.md`](../../../../../../../CONTEXT.md), modelo lógico em [`docs/data-model-v1.md`](../../../../../../../docs/data-model-v1.md)).

## Decisão: o currículo é compartilhado, não escopado por usuário

As tabelas `learning_tracks`, `skills`, `modules` e `topics` **não têm `user_id`**. Existe uma única definição de currículo, igual para todos os usuários e reimportável a partir de `curriculum/*/topics.yaml`.

- **Por quê:** o currículo é estrutura, não estado do usuário. Copiá-lo por usuário duplicaria linhas e obrigaria cada reimportação a atualizar todas as cópias.
- **A regra "dados sempre isolados por usuário" continua valendo** para o estado do usuário (`UserTopicProgress`, `UserResourceStatus`, `Evidence`, `UserSkillMastery`...). Ele fica em tabelas próprias, com `user_id` e uma referência ao Topic ou à Skill.
- Nenhuma coluna de progresso ou de Mastery entra nestas quatro tabelas (ADR-0003).

## Desenho físico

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

As entidades são records do Spring Data JDBC que guardam o id do pai, sem navegação entre objetos.
