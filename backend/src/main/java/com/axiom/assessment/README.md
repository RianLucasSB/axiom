# Módulo assessment

Evidence, Mastery State e Diagnostic (termos em [`CONTEXT.md`](../../../../../../../CONTEXT.md), decisão em [ADR-0003](../../../../../../../docs/adr/0003-mastery-as-derived-projection.md)).

O Mastery State nunca é escrito diretamente. Quem chama registra uma Evidence, e o estado é recalculado na mesma transação, a partir do histórico daquela Skill.

## API

| Endpoint | O que faz |
|---|---|
| `POST /api/skills/{slug}/diagnostic` | `{"answer"}` → grava uma Evidence `DIAGNOSTIC` e responde 201 com o Mastery resultante; 400 `invalid_request`; 404 `not_found` |
| `POST /api/diagnostic/preview` | `{"answers":{"<slug da Skill>":"<answer>"}}` → 200 com `[{"skill","state"}]`, na ordem recebida: o Mastery que essas respostas dariam. Não grava nada. 400 `invalid_request` (inclusive sem respostas) ou `invalid_skill` |
| `GET /api/diagnostic` | `{"answers":{"<slug da Skill>":"<answer>"}}`: a última resposta do usuário em cada Skill, no formato que o `POST` aceita. Skill sem Diagnostic não aparece; sem nenhum, `answers` é `{}` |
| `POST /api/diagnostic` | confirma o Diagnostic: mesmo corpo e mesmos erros do preview. Grava uma Evidence `DIAGNOSTIC` por Skill, todas ou nenhuma, e responde 200 com o Mastery das Skills respondidas, na ordem do currículo |
| `GET /api/skills/mastery` | o Mastery de todas as Skills do currículo, na ordem dele |

Mastery: `{"skill","state","lastEvidenceId","updatedAt"}`. `state` é `not_started`, `learning`, `needs_reinforcement` ou `mastered`. Sem Evidence, é `not_started` e os dois últimos campos são nulos. Nenhum endpoint aceita `state`.

### Confirmação do Diagnostic

`POST /api/diagnostic` grava só a resposta que difere do último Diagnostic do usuário naquela Skill. Daí:

- **Primeira vez**: uma Evidence por Skill respondida.
- **Requisição repetida** (duplo clique, nova tentativa, várias ao mesmo tempo): a primeira grava e as outras não gravam nada. Todas respondem 200 com o mesmo Mastery.
- **Usuário que já tem Evidence**: não é erro, porque o Diagnostic pode ser refeito. As respostas alteradas viram Evidence nova e recalculam o Mastery; as iguais são ignoradas, inclusive as gravadas antes por `POST /api/skills/{slug}/diagnostic`. Refazer sem mudar nada não deixa registro.
- **Skills fora do corpo** não mudam. O endpoint não exige todas; quem exige é a tela do onboarding. A de refazer (`/diagnostic`) deixa Skills sem resposta e envia só as respostas novas ou alteradas.

## Regras da projeção (`MasteryRules`)

| Resposta no Diagnostic | `answer` | Mastery State |
|---|---|---|
| Nunca vi | `never_seen` | Not Started |
| Já vi, não domino | `seen_not_mastered` | Learning |
| Domino parcialmente | `partially_mastered` | Needs Reinforcement |
| Domino bem | `well_mastered` | Learning |

- Vale o Diagnostic mais recente da Skill.
- Autoavaliação nunca resulta em `Mastered`. As regras para Assessment e aplicação prática são da V2; até lá, Evidence dos outros tipos é ignorada pela projeção.
- `MasteryRules` não acessa o banco: o preview do onboarding usa a mesma regra sem gravar nada.

## Decisões

| Escolha | Motivo |
|---|---|
| Coluna `evidence.diagnostic_answer` (`V10__evidence_diagnostic_answer.sql`), obrigatória em `DIAGNOSTIC` e proibida nos outros tipos | A regra depende da resposta, e `summary` é texto para pessoas. |
| `MasteryProjection` é a única classe que escreve `evidence` e `user_skill_mastery` | Evidence gravada por fora não recalcularia o estado. O `MasteryWriteArchitectureTest` verifica isso. |
| Um lock por usuário durante o registro | Sem ele, dois registros simultâneos não se enxergam, e o estado final poderia ser o da Evidence mais antiga. |
| Repetir a mesma resposta em `POST /api/skills/{slug}/diagnostic` cria outra Evidence | O histórico registra cada resposta. |
| Na confirmação em lote, a resposta igual à última é ignorada | Torna o duplo clique inofensivo sem guardar chave de idempotência. A comparação é feita dentro do lock do usuário, então vale também para requisições simultâneas. |
