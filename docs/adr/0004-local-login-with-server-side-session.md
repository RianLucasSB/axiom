---
status: accepted
---

# Login local (e-mail/senha) com sessão no servidor; Google OAuth fica como acréscimo futuro

O PRD (seção 22) deixou em aberto "login local, Google OAuth ou ambos". O Axiom tem um único usuário inicial (o próprio criador) e pode virar multiusuário no futuro (também em aberto no PRD). O Google Calendar (V4, PRD seção 17) vai exigir OAuth com o Google de qualquer forma, e o design no Paper já tem telas de sign-in/sign-up com os dois métodos. Além disso, a regra de verificabilidade do projeto exige evidência capturada da aplicação real, com `pnpm evidence:shot --setup` autenticando pela API de verdade num browser headless.

Decisão: o V1 autentica **somente com e-mail e senha** (login local). A sessão fica **no servidor**, persistida no PostgreSQL, e o browser recebe um cookie de sessão. **Google OAuth não entra no V1.** Se entrar mais tarde (por exemplo, na evolução para multiusuário), será como um segundo método de login, acrescentado sem migração, porque `User.auth_method` já existe no modelo de dados (`docs/data-model-v1.md`). A conexão com o Google Calendar é **autorização de acesso a dados**, não identidade: ela é independente do método de login e não depende desta decisão.

## Considered Options

- **Só Google OAuth (OIDC)**: não guarda senha, e MFA e recuperação de conta ficam com o Google. Rejeitado para o V1 porque cria dependência externa (projeto no Google Cloud, client secret, Google no ar) já na Foundation e porque testes de integração e evidência automatizada exigiriam um login de desenvolvimento ou um IdP simulado. Um bypass de login é risco de segurança, e mock contraria a regra de evidência.
- **Ambos desde o V1**: é o que o design no Paper mostra. Rejeitado por ter o maior custo agora (dois fluxos, mais vínculo de contas pelo e-mail) sem benefício para um único usuário. As telas continuam válidas: o botão do Google fica fora do V1 até a decisão ser revista.
- **JWT stateless em vez de sessão no servidor**: rejeitado. Com um monólito (ADR-0001) e um único frontend na mesma origem, JWT só torna revogação e logout mais difíceis, sem ganho de escala que importe aqui.

## Consequences

**Sessão/token**
- A sessão fica no servidor, persistida no PostgreSQL (ex.: Spring Session JDBC). Assim ela sobrevive a restart do backend e pode ser revogada na hora: logout ou troca de senha invalidam as sessões do usuário.
- O cookie de sessão é `HttpOnly`, `Secure` (fora do ambiente local) e `SameSite=Lax`, sem token em `localStorage`. Frontend e API ficam na mesma origem (o Next.js encaminha `/api` ao backend), o que evita CORS com credenciais.
- Requisições que mudam estado precisam de proteção contra CSRF (token CSRF do Spring Security ou exigência de header próprio). O ID da sessão é renovado no login (contra session fixation). A sessão tem expiração por inatividade e expiração absoluta.
- Testes e evidência autenticam pela API real (`POST` de login) e reaproveitam o cookie. Não existe rota nem perfil de "login sem senha".

**Armazenamento de credenciais**
- Senha só como hash adaptativo e com salt (Argon2id, ou bcrypt como alternativa), nunca em texto puro nem com criptografia reversível. O hash não aparece em logs nem em respostas da API.
- Tentativas de login têm limite (rate limit e bloqueio temporário por conta/IP). A mensagem de erro é genérica e não revela se o e-mail existe.
- Sem e-mail transacional no V1: o reset de senha, para o usuário único, é feito por um comando administrativo. Reset por e-mail e verificação de e-mail viram pré-requisito quando o produto for multiusuário.
- Segredos da aplicação (credenciais do banco, chaves) ficam fora do repositório, em variáveis de ambiente ou gerenciador de segredos.

**Tokens OAuth de integrações (Google Calendar, V4)**
- O Calendar terá um fluxo OAuth próprio, iniciado pelo usuário já autenticado, com escopos mínimos (primeiro só leitura; escrita só com consentimento, PRD seção 17). O resultado é uma conexão de calendário ligada ao usuário, não um login.
- O refresh token fica no banco **cifrado em repouso** (ex.: AES-GCM com chave fora do banco). O access token fica só em memória ou cache de curta duração. O usuário pode desconectar a qualquer momento, e isso revoga o token no Google e apaga o registro.

**Evolução**
- Acrescentar Google OAuth como login exige revisar este ADR: vincular contas pelo e-mail verificado, aceitar usuários sem senha (`auth_method = google`) e trazer de volta o botão do Google nas telas de sign-in/sign-up.
