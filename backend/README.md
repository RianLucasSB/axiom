# Axiom — backend

Backend do Axiom: **Java 21 + Spring Boot 4 + Gradle (Kotlin DSL)**, organizado como monólito modular ([ADR-0001](../docs/adr/0001-modular-monolith.md)). Persistência em **PostgreSQL 17** com migrations **Flyway**. Autenticação por e-mail/senha e Google, com sessão no servidor ([ADR-0004](../docs/adr/0004-local-and-google-login-with-server-side-session.md)).

## Pré-requisitos

- Qualquer JDK **17 ou mais novo** para rodar o Gradle wrapper (Gradle 9.9.3).
- **Docker** (com Compose v2): o Postgres local e os testes de integração (Testcontainers) rodam em containers.
- **Não é preciso instalar o Java 21.** O build usa uma [Gradle toolchain](https://docs.gradle.org/current/userguide/toolchains.html) de Java 21. Se nenhum JDK 21 for encontrado na máquina, o plugin `foojay-resolver-convention` baixa um automaticamente (para `~/.gradle/jdks`) na primeira execução.

## Banco de dados

O Postgres local fica no [`docker-compose.yml`](../docker-compose.yml) da raiz do repositório (container `axiom-postgres`, volume `axiom-postgres-data`, porta **5433** no host):

```bash
docker compose up -d     # na raiz do repositório
```

A aplicação conecta em `jdbc:postgresql://localhost:5433/axiom` (usuário e senha `axiom`). Para outro ambiente, defina `AXIOM_DB_URL`, `AXIOM_DB_USER` e `AXIOM_DB_PASSWORD`.

O schema é versionado pelo Flyway em `src/main/resources/db/migration/`. As migrations rodam sozinhas quando a aplicação sobe. `V1__baseline.sql` é vazia e só marca o ponto de partida. Para ver o que já foi aplicado:

```bash
docker compose exec postgres psql -U axiom -d axiom -c 'select version, description, success from flyway_schema_history'
```

## Como rodar

Com o Postgres de pé, todos os comandos rodam dentro de `backend/`:

```bash
./gradlew bootRun        # sobe a aplicação em http://localhost:8080
./gradlew test           # roda os testes
./gradlew build          # compila, testa e gera build/libs/axiom-backend-0.0.1-SNAPSHOT.jar
```

Variáveis de ambiente da autenticação (todas opcionais em desenvolvimento):

| Variável | Para quê |
|---|---|
| `AXIOM_PUBLIC_URL` | origem usada pelo browser (padrão `http://localhost:3000`). Define a URL de callback do Google; quando é `https`, os cookies são marcados como `Secure` |
| `AXIOM_GOOGLE_CLIENT_ID`, `AXIOM_GOOGLE_CLIENT_SECRET` | ligam o login com Google. Sem as duas, a aplicação sobe normalmente só com o login local |

Para o login com Google, cadastre no client OAuth a URI de redirecionamento `<AXIOM_PUBLIC_URL>/api/login/oauth2/code/google`.

Para checar se a aplicação está no ar:

```bash
curl -i http://localhost:8080/api/health
# HTTP/1.1 200
# {"status":"UP"}
```

## Autenticação

Todo endpoint exige sessão, exceto `/api/health` e os de login. Sem sessão, a resposta é `401 {"error":"unauthenticated"}`.

| Endpoint | O que faz |
|---|---|
| `POST /api/auth/login` | `{"email","password"}` → 200 com o usuário; 401 `invalid_credentials`; 429 `too_many_attempts` (5 tentativas por conta ou 20 por IP em 15 min) |
| `POST /api/auth/logout` | encerra a sessão no servidor → 204 |
| `GET /api/me` | usuário da sessão. `onboardingRequired` é `true` enquanto ele não tiver nenhuma Evidence (ADR-0002); é calculado a cada leitura, não há flag gravada |
| `GET /api/auth/methods` | métodos de login ligados neste ambiente |
| `GET /api/oauth2/authorization/google` | inicia o login com Google |
| `POST /api/auth/google/link` | `{"password"}`: confirma o vínculo quando o e-mail do Google já tem conta com senha |

Todo `POST` precisa do header `X-XSRF-TOKEN` com o valor do cookie `XSRF-TOKEN`, que qualquer `GET` na API devolve:

```bash
curl -s -c jar -b jar http://localhost:8080/api/auth/methods
curl -i -c jar -b jar http://localhost:8080/api/auth/login \
  -H "X-XSRF-TOKEN: $(awk '$6 == "XSRF-TOKEN" {print $7}' jar)" \
  -H 'Content-Type: application/json' -d '{"email":"voce@example.com","password":"..."}'
curl -i -b jar http://localhost:8080/api/me
```

O limite por IP usa o `X-Forwarded-For`, e o Next.js repassa sem alteração o valor que o cliente enviar. Em produção, o proxy de borda precisa sobrescrever esse header; sem isso, um cliente consegue forjar o IP. O limite por conta não depende dele.

### Usuários

Não há tela de cadastro. O usuário com senha é criado, e a senha é redefinida, por um comando administrativo. A senha (mínimo de 12 caracteres) vem de uma variável de ambiente, para não aparecer na lista de processos nem no histórico do shell:

```bash
read -rs AXIOM_USER_PASSWORD && export AXIOM_USER_PASSWORD
./gradlew bootRun --args='--spring.main.web-application-type=none --axiom.command=create-user --email=voce@example.com --name=Voce --timezone=America/Sao_Paulo'
./gradlew bootRun --args='--spring.main.web-application-type=none --axiom.command=reset-password --email=voce@example.com'
unset AXIOM_USER_PASSWORD
```

`reset-password` também encerra todas as sessões do usuário. Quem entra com Google pela primeira vez tem o usuário criado automaticamente, sem senha.

## Leitura do currículo

| Endpoint | O que faz |
|---|---|
| `GET /api/curriculum/tree` | `{"tracks":[...]}`: Learning Track → Skill → Module → Topic, na ordem do currículo, com o `status` do usuário em cada Topic e nos pré-requisitos diretos dele |
| `GET /api/topics/{slug}` | o Topic com trilha, Skill, Module, objetivos, recursos (com o `status` do usuário em cada um), pré-requisitos diretos e o progresso do usuário; 404 `not_found` |
| `PUT /api/resources/{id}/status` | marca o status do recurso para o usuário: `{"status": "not_started" \| "in_progress" \| "done"}`; 400 `invalid_request`, 404 `not_found` |
| `GET /api/topics/{slug}/activities` | as Activities do Topic, com o `status` do usuário em cada uma; 404 `not_found` |
| `PUT /api/activities/{id}/status` | marca o status da Activity para o usuário: `{"status": "NOT_STARTED" \| "IN_PROGRESS" \| "DONE"}`; 400 `invalid_request`, 404 `not_found` |
| `GET /api/curriculum/progress` | Topics concluídos pelo usuário e total de Topics, por Learning Track |

Formato das respostas no [README do módulo](src/main/java/com/axiom/curriculum/README.md#leitura).

## Editar Activities

| Endpoint | O que faz |
|---|---|
| `POST /api/topics/{slug}/activities` | cria no Topic → 201 com a Activity; 404 `not_found` se o Topic não existe |
| `PUT /api/activities/{id}` | substitui os valores → 200 com a Activity; 404 `not_found` |
| `DELETE /api/activities/{id}` | remove → 204; 404 `not_found` |

Corpo: `{"type","title","estimatedDurationMinutes","priority"}`, todos obrigatórios. `type` é `COURSE`, `BOOK`, `VIDEO`, `ARTICLE`, `DOCS` ou `PRACTICE`; `title` tem até 200 caracteres; a duração é um inteiro de 1 a 60000; `priority` é `HIGH`, `MEDIUM` ou `LOW`. Valor inválido responde 400 `invalid_request`. Tudo vale só para o usuário da sessão; o que acontece com sessões e Tasks na remoção está no [README do módulo](src/main/java/com/axiom/execution/README.md#decisão-criar-editar-e-remover-valem-só-para-o-usuário).

## Goals e Career Tracks

| Endpoint | O que faz |
|---|---|
| `GET /api/career-tracks` | os Career Tracks disponíveis: `fde-ai-engineer` e `software-engineer`, criados pela migration |
| `GET /api/goals` | Goals do usuário, por prioridade e depois pela data-alvo mais próxima |
| `POST /api/goals` | cria → 201 com o Goal |
| `GET`, `PUT`, `DELETE /api/goals/{id}` | lê, substitui (200) e exclui (204); 404 `not_found` |

Corpo do `POST` e do `PUT`: `{"title","description","priority","targetDate","careerTrackId"}`. `description` e `targetDate` são opcionais, e o `PUT` apaga o que não vier. `priority` é `HIGH`, `MEDIUM` ou `LOW`; `targetDate` é `AAAA-MM-DD`. Erros: 400 `invalid_career_track` (Career Track ausente ou inexistente) ou `invalid_request`.

## Plano do dia (Tasks)

| Endpoint | O que faz |
|---|---|
| `GET /api/tasks?date=AAAA-MM-DD` | Tasks do dia, na ordem em que foram adicionadas |
| `GET /api/tasks?week=AAAA-MM-DD` | Tasks da semana (segunda a domingo) que contém a data, por dia |
| `POST /api/tasks` | `{"date","title","sourceActivityId"}` → 201 com a Task `PENDING` |
| `PUT /api/tasks/{id}/status` | `{"status"}`, `DONE` ou `PENDING` → 200. `DONE` também conclui a Activity de origem |
| `DELETE /api/tasks/{id}` | remove → 204 |

A Task é `{id, date, title, sourceActivityId, status}`. Sem `sourceActivityId`, ela é avulsa e `title` (até 200 caracteres) é obrigatório; com ele, `title` é opcional e o padrão é o da Activity. A listagem aceita `date` ou `week`, nunca os dois.

Erros: 400 `invalid_request` ou `invalid_activity` (Activity inexistente); 404 `not_found`; 409 `activity_already_planned` (a Activity já está naquele dia). O que acontece com a Activity ao reabrir ou remover a Task está no [README do módulo](src/main/java/com/axiom/execution/README.md#tasks).

## Editar o currículo

| Endpoint | Corpo |
|---|---|
| `POST /api/skills` | `{"learningTrackSlug","slug","title","description"}` |
| `POST /api/modules` | `{"skillSlug","slug","title"}` |
| `POST /api/topics` | `{"moduleSlug","slug","title","difficulty","estimatedHours"}` |
| `PUT /api/skills/{slug}`, `/api/modules/{slug}`, `/api/topics/{slug}` | os mesmos campos, sem o pai e o `slug`, que não mudam e são ignorados se vierem |
| `DELETE` nos mesmos caminhos do `PUT` | — |
| `POST /api/modules/{slug}/move`, `/api/topics/{slug}/move` | `{"direction"}`: `UP` ou `DOWN` |
| `PUT`, `DELETE /api/topics/{slug}/prerequisites/{prerequisiteSlug}` | — |

`POST` responde 201 e `PUT` 200, com o item; `DELETE`, 204. O item novo entra no fim do pai. `description` é opcional, e o `PUT` a apaga se ela não vier. `difficulty` é `FOUNDATIONAL`, `INTERMEDIATE` ou `ADVANCED`; `estimatedHours` é um inteiro de 1 a 1000.

`move` troca o item de lugar com o vizinho, dentro do mesmo pai, e responde 200 com o item. Na ponta, nada muda e a resposta também é 200.

| Erro | Quando |
|---|---|
| 400 `invalid_request` | corpo ou valor inválido |
| 400 `invalid_learning_track`, `invalid_skill`, `invalid_module` | o pai não existe |
| 404 `not_found` | o item não existe |
| 409 `slug_taken` | outro item do mesmo tipo já usa o slug |
| 409 `topic_is_prerequisite` | exclusão de Topic que é pré-requisito; `dependents` lista quem depende dele |
| 409 `in_use` | exclusão de item com filhos ou com dados de algum usuário |

O `PUT` de pré-requisito responde 200 com `{"prerequisites":[...]}`, todos os do Topic, e repeti-lo não muda nada. O `DELETE` responde 204, ou 404 `not_found` se não era pré-requisito. Erros do `PUT`: 404 `not_found` (o Topic) ou `prerequisite_not_found`, e 409 `prerequisite_cycle`, com o caminho em `cycle`: cada Topic (`{slug, title}`) depende do seguinte, e o último repete o primeiro.

Os 409 trazem também `message`, com a explicação. As regras de exclusão estão no [README do módulo](src/main/java/com/axiom/curriculum/README.md#edição-manual).

### Objetivos e recursos do Topic

| Endpoint | Corpo |
|---|---|
| `POST /api/topics/{slug}/objectives`, `PUT /api/objectives/{id}` | `{"description"}` |
| `POST /api/topics/{slug}/resources`, `PUT /api/resources/{id}` | `{"type","title","url","priority","notes"}` |
| `DELETE` nos mesmos caminhos do `PUT` | — |

`POST` responde 201 e `PUT` 200, com o item (o recurso, sem o status do usuário); `DELETE`, 204. O item novo entra no fim da lista. `description` tem até 500 caracteres; `title`, 200; `notes`, 2000. `type` é `COURSE`, `BOOK`, `VIDEO`, `ARTICLE`, `DOCS` ou `PRACTICE`; `priority` é `PRIMARY`, `COMPLEMENTARY` ou `PRACTICE`. `url` e `notes` são opcionais, e o `PUT` os apaga se não vierem.

Erros: 400 `invalid_url` (não é um endereço `http` ou `https` completo, tem espaços, usuário ou mais de 2000 caracteres) ou `invalid_request`; 404 `not_found`; 409 `in_use`. O que a exclusão de um recurso leva junto está no [README do módulo](src/main/java/com/axiom/curriculum/README.md#excluir-só-um-recurso).

## Study Sessions

| Endpoint | O que faz |
|---|---|
| `POST /api/sessions` | inicia → 201 com a sessão `in_progress`; 409 `session_already_in_progress` se já houver uma em andamento ou pausada |
| `GET /api/sessions/active` | a sessão em andamento ou pausada; 204 se não houver |
| `GET /api/sessions/{id}` | lê a sessão em qualquer estado; 404 `not_found` |
| `POST /api/sessions/{id}/pause` | pausa → 200; 409 `session_not_in_progress`; 404 `not_found` |
| `POST /api/sessions/{id}/resume` | retoma → 200; 409 `session_not_paused`; 404 `not_found` |
| `POST /api/sessions/{id}/finish` | conclui, mesmo pausada → 200 com `endedAt` e `actualDurationMinutes`; 409 `session_not_in_progress`; 404 `not_found` |

Toda resposta de sucesso traz `elapsedSeconds` (tempo estudado, sem as pausas) e `serverTime`, a hora em que ele foi medido.

`GET /api/sessions/current-week` responde `{weekStart, weekEnd, timezone, totalSeconds, technicalSeconds, englishSeconds}`: o tempo das sessões concluídas na semana corrente (segunda a domingo, no fuso do usuário). Regras no [README do módulo](src/main/java/com/axiom/execution/README.md#horas-da-semana).

`GET /api/sessions/recent` responde `{"sessions":[...]}` com as 5 últimas sessões concluídas, da mais recente para a mais antiga: `{id, topicSlug, topicTitle, activityTitle, endedOn, plannedDurationMinutes, actualDurationMinutes}`. Regras no [README do módulo](src/main/java/com/axiom/execution/README.md#histórico-recente).

Corpo do `POST /api/sessions`: `topicSlug` ou `activityId` (exatamente um) e, opcional, `plannedDurationMinutes` (1 a 1440). Erros: 400 `invalid_topic`, `invalid_activity` ou `invalid_request`.

## Próximas atividades

`GET /api/activities/next` responde `{"topics":[...]}` com no máximo um Topic das trilhas técnicas e um do Inglês, o motivo e as Activities pendentes de cada um. Regra no [README do módulo](src/main/java/com/axiom/execution/README.md#próximas-atividades).
## Study Notes

| Endpoint | O que faz |
|---|---|
| `GET /api/notes` | notas do usuário, da mais recente para a mais antiga; filtros opcionais e combináveis: `?topicSlug=` e `?studySessionId=` |
| `POST /api/notes` | cria → 201 com `id`, `type`, `content`, `topicSlug`, `studySessionId` e `createdAt` |
| `GET`, `PUT`, `DELETE /api/notes/{id}` | lê, edita (200) e exclui (204); 404 `not_found` |

Corpo do `POST`: `{"topicSlug","studySessionId","type","content"}`, com ao menos um entre `topicSlug` e `studySessionId`. A nota de uma sessão recebe também o Topic dela. O `PUT` troca só `type` e `content`. `type` é `summary`, `explanation`, `question` ou `example`; `content` é markdown, com até 20.000 caracteres. Erros 400: `topic_or_session_required`, `invalid_topic` (inexistente ou diferente do da sessão), `invalid_study_session`, `content_too_long` ou `invalid_request`. As regras estão no [README do módulo](src/main/java/com/axiom/knowledge/README.md).

## Dados do usuário

Toda tabela com dados de um usuário tem uma coluna `user_id`, e o acesso a ela passa por `com.axiom.userdata.UserScopedJdbc`. Ele preenche `:currentUserId` com o usuário da sessão e recusa, antes de chegar ao banco, o SQL que não se limita a ele. Repositórios do Spring Data não servem para esses dados: `findById` e `findAll` não filtram por usuário.

Num repositório novo:

```java
@Repository
class GoalRepository {

    private final UserScopedJdbc jdbc;

    Optional<Goal> findById(UUID id) {
        return jdbc.sql("select id, title from goals where id = :id and user_id = :currentUserId")
                .param("id", id).query(Goal.class).optional();
    }

    Goal create(String title) {
        return jdbc.sql("insert into goals (user_id, title) values (:currentUserId, :title) returning id, title")
                .param("title", title).query(Goal.class).single();
    }

    boolean rename(UUID id, String title) {
        return jdbc.sql("update goals set title = :title where id = :id and user_id = :currentUserId")
                .param("id", id).param("title", title).update() == 1;
    }
}
```

1. **Migration**: `user_id uuid not null references users (id) on delete cascade`. Quando uma tabela do usuário aponta para outra, use chave estrangeira composta (`foreign key (user_id, goal_id) references goals (user_id, id)`, com `unique (user_id, id)` em `goals`): o banco passa a recusar referência a dado de outro usuário.
2. **Repositório**: `select`, `update` e `delete` filtram por `user_id = :currentUserId`, no `where` ou no `on` de um join; `insert ... values` grava `:currentUserId` em `user_id`. Não receba o id do usuário como parâmetro do método nem do cliente.
3. **Controller**: `Optional` vazio ou zero linhas alteradas vira `404 {"error":"not_found"}`. A resposta é a mesma para "não existe" e "é de outro usuário".
4. **Teste**: copie o modelo `example.UserIsolationIntegrationTest`. `TestUsers.signIn` devolve um cliente HTTP já autenticado como um usuário novo.

O que acontece se o escopo for esquecido:

| Esquecimento | Resultado |
|---|---|
| SQL sem `user_id = :currentUserId` | `IllegalArgumentException` na primeira execução, sem tocar no banco |
| repositório usando Spring Data, `JdbcClient`, `JdbcTemplate`, `DataSource` ou JPA direto | `UserScopeArchitectureTest` falha |
| código sem usuário autenticado (rota pública, thread separada, tarefa agendada) | exceção; numa requisição, `401` |

**Dados que não são de ninguém**, como as definições do currículo, usam Spring Data ou `JdbcClient` direto, num repositório anotado com `@SharedData("motivo")`. Esse repositório não pode tocar em tabelas com `user_id`.

**Limites**: a verificação pega o filtro esquecido, não o filtro errado, porque não interpreta o SQL. Na revisão, confira condições com `or` (use parênteses), joins entre duas tabelas do usuário (filtre as duas), `on conflict ... do update` e o que está sob `@SharedData`.

### Evidence é imutável

`evidence` só aceita `insert` e `select` (ADR-0003). Triggers no banco recusam `update`, `delete` e `truncate`, venham de onde vierem. Para corrigir uma Evidence, registre outra.

- **Exclusão de usuário**: `delete from users` apaga também a Evidence dele, por `on delete cascade`. O trigger só deixa um `delete` passar quando o dono já não existe em `users`, o que só acontece dentro desse cascade. Não há flag nem configuração que libere apagar Evidence de um usuário existente.
- **`user_skill_mastery`**: `last_evidence_id` é obrigatório e aponta para uma Evidence do mesmo usuário e da mesma Skill. Sem linha, o estado é Not Started.
- **Limite**: a aplicação conecta como dona das tabelas, então os triggers não impedem DDL (`drop trigger`, `alter table ... disable trigger`). Uma migration que faça isso precisa ser barrada na revisão.

## Importar o currículo

O comando administrativo `import-curriculum` leva os YAMLs de [`curriculum/`](../curriculum/README.md) para o banco:

```bash
./gradlew bootRun --args='--spring.main.web-application-type=none --axiom.command=import-curriculum'
```

O diretório padrão é `../curriculum`; use `--curriculum-dir=<caminho>` para outro (necessário ao rodar o jar fora de `backend/`).

- **Tudo ou nada**: qualquer problema nos arquivos (pré-requisito inexistente, ciclo, tópico fora de um módulo...) encerra o comando com código diferente de zero, lista todos os problemas encontrados naquela etapa da validação e não altera o banco.
- **Idempotente**: rodar de novo só atualiza o que mudou, mantendo os ids.
- **Nunca exclui**: o que saiu dos YAMLs continua no banco e aparece no relatório como `missing`. A exclusão, se for o caso, é manual.
- **Sobrescreve edições manuais**: nas linhas que estão nos YAMLs, valem os YAMLs, inclusive na ordem de Modules e Topics. Um item deles que foi excluído pela API volta. Itens criados só pela API não são tocados.

Um comando novo é um bean que implementa `com.axiom.admin.AdminCommand`, no módulo a que pertence.

## Estrutura de módulos

```
src/main/java/com/axiom/
  AxiomApplication.java   ponto de entrada Spring Boot
  admin/                  execução dos comandos administrativos (infraestrutura, não é domínio)
  health/                 GET /api/health (infraestrutura, não é domínio)
  userdata/               acesso a dados isolado por usuário, comum a todos os módulos (não é domínio)
  identity/               identidade e acesso do usuário
  goals/                  Goals e Career Tracks
  curriculum/             Learning Tracks, Skills, Modules, Topics, Prerequisites, Learning Resources
  execution/              Activities, Study Sessions, Routine Availability
  knowledge/              Study Notes
  assessment/             Evidence, Mastery State, Diagnostic
```

O módulo `curriculum` tem [README próprio](src/main/java/com/axiom/curriculum/README.md), com o desenho físico das tabelas e a decisão de manter o currículo compartilhado entre usuários. O módulo `execution` também tem [README](src/main/java/com/axiom/execution/README.md), com a geração das Activities e a separação entre definição compartilhada e status do usuário. O módulo `assessment` tem [README](src/main/java/com/axiom/assessment/README.md) com a API e as regras da projeção de Mastery. O módulo `knowledge` tem [README](src/main/java/com/axiom/knowledge/README.md), com as regras das Study Notes e o que as protege numa exclusão.

Os termos seguem o glossário em [`CONTEXT.md`](../CONTEXT.md).

Cada pacote de topo, exceto `health` e `userdata`, é um módulo de domínio. **Um módulo não importa classes de outro módulo.** Assim, uma extração futura para um serviço separado continua possível (ADR-0001). A regra é verificada pelo `ModuleBoundariesTest` (ArchUnit) e roda junto com `./gradlew test`. Ao criar um módulo novo, adicione-o à lista `MODULES` desse teste.

Os módulos que só contêm `package-info.java` são fronteiras prontas para receber código.

## Testes

Os testes que sobem o contexto Spring usam `TestcontainersConfiguration`: um Postgres 17 descartável em container, compartilhado pela execução inteira, com as migrations Flyway aplicadas. Eles **não** usam o banco do `docker-compose.yml`, mas precisam do Docker rodando.

| Teste | O que verifica |
|---|---|
| `persistence.FlywayBaselineIntegrationTest` | roda contra Postgres real; a baseline está em `flyway_schema_history` |
| `identity.PasswordLoginIntegrationTest` | login, `/api/me`, logout, CSRF, limite de tentativas, expiração, reset de senha e ausência de credenciais nos logs |
| `identity.OnboardingIntegrationTest` | `onboardingRequired` no login e em `/api/me`: vem só da Evidence do próprio usuário e nenhuma requisição o altera |
| `identity.GoogleLoginIntegrationTest` | login com Google contra um provedor OIDC local (`FakeGoogle`); não substitui a verificação manual com o Google real |
| `curriculum.CurriculumSchemaIntegrationTest` | entidades do currículo gravam e leem; slugs únicos, FKs e checks são impostos pelo banco |
| `curriculum.TopicDetailsSchemaIntegrationTest` | pré-requisitos, objetivos e recursos gravam e leem; auto-referência, duplicatas e `type`/`priority` inválidos são rejeitados pelo banco |
| `curriculum.CurriculumFilesTest` | leitura e validação dos YAMLs; cada tipo de erro é relatado com arquivo e item |
| `curriculum.CurriculumImportIntegrationTest` | importa os YAMLs reais duas vezes sem mudar nada na segunda; atualizações mantêm os ids; o que saiu do YAML fica no banco e no relatório |
| `curriculum.CurriculumReadIntegrationTest` | árvore igual aos YAMLs reais e na ordem deles; detalhe do Topic; progresso gravado e lido de volta, isolado por usuário; 404 e 401, via HTTP |
| `curriculum.CurriculumEditIntegrationTest` | criação, edição e exclusão de Skill, Module e Topic via HTTP; slug duplicado e exclusão de item em uso respondem 409, inclusive para tabelas desconhecidas, sem apagar nada |
| `curriculum.TopicContentIntegrationTest` | CRUD de objetivos e recursos via HTTP, validação, e a exclusão de recurso: leva o status de todos os usuários e preserva a Activity com histórico |
| `curriculum.ResourceUrlTest` | quais URLs um recurso aceita |
| `curriculum.CurriculumMoveIntegrationTest` | subir e descer Modules e Topics via HTTP; pontas, ordem com empates e lacunas, requisições simultâneas, erros, e que só a ordem é escrita (Mastery, Evidence e progresso intactos) |
| `curriculum.TopicPrerequisiteEditIntegrationTest` | adicionar e remover pré-requisito via HTTP, com efeito na árvore; ciclo direto e transitivo respondem 409 com o caminho, inclusive em gravações simultâneas |
| `admin.AdminCommandRunnerTest` | só o comando pedido roda; comando desconhecido falha |
| `curriculum.TopicProgressIntegrationTest` | transições de status e timestamps, erros, isolamento por usuário, e que mudar o progresso não escreve em nenhuma outra tabela (Mastery/Evidence) |
| `curriculum.ResourceStatusIntegrationTest` | status de recurso: gravação e leitura no detalhe do Topic, erros, isolamento por usuário, exclusão, e que nenhuma outra tabela é escrita |
| `curriculum.TrackProgressIntegrationTest` | Topics concluídos e total por Learning Track, só `done`, isolado por usuário e sem Mastery na resposta, via HTTP |
| `goals.GoalApiIntegrationTest` | seed dos Career Tracks, CRUD de Goal, validação e isolamento entre usuários, via HTTP |
| `persistence.EvidenceSchemaIntegrationTest` | `update`, `delete` e `truncate` em `evidence` falham; excluir o usuário leva a Evidence junto; `last_evidence_id` só aceita Evidence do mesmo usuário e Skill |
| `assessment.MasteryRulesTest` | tabela de decisão da projeção de Mastery |
| `assessment.MasteryProjectionIntegrationTest` | registrar Evidence recalcula o Mastery na mesma transação; concluir Topics e Activities não o altera; erros, isolamento e registros simultâneos; o preview do Diagnostic coincide com o que é gravado depois e não grava nada |
| `assessment.DiagnosticConfirmationIntegrationTest` | a confirmação do onboarding grava uma Evidence por Skill, tudo ou nada; repetida ou em requisições simultâneas, não duplica; refeita, grava só o que mudou e deixa a Evidence antiga intacta; `GET /api/diagnostic` devolve a última resposta por Skill, só do próprio usuário |
| `MasteryWriteArchitectureTest` | só `MasteryProjection` escreve `evidence` e `user_skill_mastery`; nenhum método não privado recebe um Mastery State |
| `execution.NextTopicIntegrationTest` | Topic com pré-requisito pendente não é sugerido e aparece quando ele é concluído; Inglês sugerido à parte; isolamento por usuário, via HTTP |
| `execution.ActivityIntegrationTest` | geração idempotente a partir dos recursos primários; `GET /api/topics/{slug}/activities` em ordem de prioridade, com o status isolado por usuário; concluir e reabrir, e o efeito no progresso do Topic, sem tocar em Mastery nem Evidence |
| `execution.ActivityEditIntegrationTest` | criar, editar e remover Activity só para o usuário, com um segundo usuário e a geração rodando de novo; sessões e Tasks preservadas na remoção; validação; Mastery e Evidence intactos |
| `execution.TaskIntegrationTest` | plano por dia e por semana; Task vinculada e avulsa; concluir a Task conclui a Activity sem escrever em Mastery, Evidence ou progresso do Topic; validação e isolamento entre usuários, via HTTP |
| `execution.StudySessionIntegrationTest` | iniciar, pausar, retomar, concluir e ler sessões (por id e a ativa), duração sem as pausas com relógio controlado, conflito com sessão ativa (inclusive em requisições simultâneas) e isolamento por usuário |
| `execution.WeeklyStudyTimeIntegrationTest` | horas da semana: soma das sessões concluídas, sem perder segundos nem contar pausas; bordas da semana em fusos diferentes de UTC e com horário de verão; Inglês à parte; isolamento por usuário |
| `execution.RecentStudySessionIntegrationTest` | histórico recente: ordem, limite, só sessões concluídas, planejado e realizado, dia no fuso do usuário, Activity editada e removida, isolamento por usuário |
| `knowledge.StudyNoteIntegrationTest` | CRUD de Study Notes, filtros por Topic e por sessão, validação, isolamento por usuário, exclusão de Topic e de sessão com notas, e que uma nota não escreve em nenhuma outra tabela |
| `AxiomApplicationTests` | o contexto Spring sobe sem erro |
| `health.HealthEndpointTest` | sobe o servidor em porta aleatória; `GET /api/health` responde 200 com `{"status":"UP"}` |
| `ModuleBoundariesTest` | nenhum módulo de domínio depende de outro |
| `UserScopeArchitectureTest` | nenhum módulo acessa o banco sem passar por `UserScopedJdbc`, salvo `identity` e classes `@SharedData` |
| `userdata.UserScopedJdbcTest` | SQL sem o escopo do usuário é recusado antes de executar |
| `example.UserIsolationIntegrationTest` | modelo: um usuário não lê nem altera dados de outro, via HTTP e Postgres reais |

O pacote de teste `example` é um módulo fictício que só é carregado com o profile `example`. Para experimentar com `curl`, com o Postgres de pé: `./gradlew bootTestRun --args='--spring.profiles.active=example'` (cria as tabelas `example_books` e `example_pages` no banco configurado).
