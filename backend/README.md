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
| `GET /api/me` | usuário da sessão |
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

## Estrutura de módulos

```
src/main/java/com/axiom/
  AxiomApplication.java   ponto de entrada Spring Boot
  health/                 GET /api/health (infraestrutura, não é domínio)
  identity/               identidade e acesso do usuário
  goals/                  Goals e Career Tracks
  curriculum/             Learning Tracks, Skills, Modules, Topics, Prerequisites, Learning Resources
  execution/              Activities, Study Sessions, Routine Availability
  knowledge/              Study Notes
```

O módulo `curriculum` tem [README próprio](src/main/java/com/axiom/curriculum/README.md), com o desenho físico das tabelas e a decisão de manter o currículo compartilhado entre usuários.

Os termos seguem o glossário em [`CONTEXT.md`](../CONTEXT.md).

Cada pacote de topo é um módulo de domínio. **Um módulo não importa classes de outro módulo.** Assim, uma extração futura para um serviço separado continua possível (ADR-0001). A regra é verificada pelo `ModuleBoundariesTest` (ArchUnit) e roda junto com `./gradlew test`. Ao criar um módulo novo, adicione-o à lista `MODULES` desse teste.

Os módulos que só contêm `package-info.java` são fronteiras prontas para receber código.

## Testes

Os testes que sobem o contexto Spring usam `TestcontainersConfiguration`: um Postgres 17 descartável em container, compartilhado pela execução inteira, com as migrations Flyway aplicadas. Eles **não** usam o banco do `docker-compose.yml`, mas precisam do Docker rodando.

| Teste | O que verifica |
|---|---|
| `persistence.FlywayBaselineIntegrationTest` | roda contra Postgres real; a baseline está em `flyway_schema_history` |
| `identity.PasswordLoginIntegrationTest` | login, `/api/me`, logout, CSRF, limite de tentativas, expiração, reset de senha e ausência de credenciais nos logs |
| `identity.GoogleLoginIntegrationTest` | login com Google contra um provedor OIDC local (`FakeGoogle`); não substitui a verificação manual com o Google real |
| `curriculum.CurriculumSchemaIntegrationTest` | entidades do currículo gravam e leem; slugs únicos, FKs e checks são impostos pelo banco |
| `curriculum.TopicDetailsSchemaIntegrationTest` | pré-requisitos, objetivos e recursos gravam e leem; auto-referência, duplicatas e `type`/`priority` inválidos são rejeitados pelo banco |
| `AxiomApplicationTests` | o contexto Spring sobe sem erro |
| `health.HealthEndpointTest` | sobe o servidor em porta aleatória; `GET /api/health` responde 200 com `{"status":"UP"}` |
| `ModuleBoundariesTest` | nenhum módulo de domínio depende de outro |
