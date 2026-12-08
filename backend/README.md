# Axiom — backend

Backend do Axiom: **Java 21 + Spring Boot 4 + Gradle (Kotlin DSL)**, organizado como monólito modular ([ADR-0001](../docs/adr/0001-modular-monolith.md)). Ainda não há banco de dados nem autenticação.

## Pré-requisitos

- Qualquer JDK **17 ou mais novo** para rodar o Gradle wrapper (Gradle 9.9.3).
- **Não é preciso instalar o Java 21.** O build usa uma [Gradle toolchain](https://docs.gradle.org/current/userguide/toolchains.html) de Java 21. Se nenhum JDK 21 for encontrado na máquina, o plugin `foojay-resolver-convention` baixa um automaticamente (para `~/.gradle/jdks`) na primeira execução.

## Como rodar

Todos os comandos rodam dentro de `backend/`:

```bash
./gradlew bootRun        # sobe a aplicação em http://localhost:8080
./gradlew test           # roda os testes
./gradlew build          # compila, testa e gera build/libs/axiom-backend-0.0.1-SNAPSHOT.jar
```

Para checar se a aplicação está no ar:

```bash
curl -i http://localhost:8080/api/health
# HTTP/1.1 200
# {"status":"UP"}
```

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

Os termos seguem o glossário em [`CONTEXT.md`](../CONTEXT.md).

Cada pacote de topo é um módulo de domínio. **Um módulo não importa classes de outro módulo.** Assim, uma extração futura para um serviço separado continua possível (ADR-0001). A regra é verificada pelo `ModuleBoundariesTest` (ArchUnit) e roda junto com `./gradlew test`. Ao criar um módulo novo, adicione-o à lista `MODULES` desse teste.

Por enquanto os módulos só contêm `package-info.java`: são fronteiras prontas para receber código.

## Testes

| Teste | O que verifica |
|---|---|
| `AxiomApplicationTests` | o contexto Spring sobe sem erro |
| `health.HealthEndpointTest` | sobe o servidor em porta aleatória; `GET /api/health` responde 200 com `{"status":"UP"}` |
| `ModuleBoundariesTest` | nenhum módulo de domínio depende de outro |
