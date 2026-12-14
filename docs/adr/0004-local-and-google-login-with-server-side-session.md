---
status: accepted
---

# Login local (e-mail/senha) e Google OAuth desde o V1, com sessão no servidor

O PRD (seção 22) deixou em aberto "login local, Google OAuth ou ambos". O Axiom tem um único usuário inicial (o próprio criador) e pode virar multiusuário no futuro (também em aberto no PRD). O design no Paper já tem telas de sign-in/sign-up com os dois métodos. A regra de verificabilidade do projeto exige evidência capturada da aplicação real, com `pnpm evidence:shot --setup` autenticando pela API de verdade num browser headless. O Google Calendar (V4, PRD seção 17) vai exigir OAuth com o Google de qualquer forma.

Decisão: o V1 oferece **os dois métodos de login**, **e-mail/senha** e **Google OAuth** (OpenID Connect). A sessão fica **no servidor**, persistida no PostgreSQL, e o browser recebe um cookie de sessão. Os dois métodos terminam na mesma sessão, então o resto da aplicação não sabe como o usuário entrou. O motivo do "ambos" é de produto e de aprendizado: o criador quer implementar e dominar os dois fluxos, aceitando o custo inicial maior. O login local continua sendo o caminho de testes e de evidência automatizada. A conexão com o Google Calendar é **autorização de acesso a dados**, não identidade: ela é independente do método de login (ver Consequences).

## Considered Options

- **Só login local**: era a opção mais barata para o V1, e foi a primeira decisão registrada neste ADR. Foi substituída porque o objetivo do projeto inclui aprender os dois fluxos, e o design já os prevê.
- **Só Google OAuth (OIDC)**: não guarda senha, e MFA e recuperação de conta ficam com o Google. Rejeitado porque testes de integração e evidência automatizada exigiriam um login de desenvolvimento ou um IdP simulado. Um bypass de login é risco de segurança, e mock contraria a regra de evidência. Também deixaria o produto dependente do Google estar no ar.
- **JWT stateless em vez de sessão no servidor**: rejeitado. Com um monólito (ADR-0001) e um único frontend na mesma origem, JWT só torna revogação e logout mais difíceis, sem ganho de escala que importe aqui.

## Consequences

**Sessão/token** (igual para os dois métodos)
- A sessão fica no servidor, persistida no PostgreSQL (ex.: Spring Session JDBC). Assim ela sobrevive a restart do backend e pode ser revogada na hora: logout ou troca de senha invalidam as sessões do usuário.
- O cookie de sessão é `HttpOnly`, `Secure` (fora do ambiente local) e `SameSite=Lax`, sem token em `localStorage`. Frontend e API ficam na mesma origem (o Next.js encaminha `/api` ao backend), o que evita CORS com credenciais.
- Requisições que mudam estado precisam de proteção contra CSRF (token CSRF do Spring Security ou exigência de header próprio). O ID da sessão é renovado no login, nos dois métodos (contra session fixation). A sessão tem expiração por inatividade e expiração absoluta.
- Os tokens do Google (ID token e access token do login) **não** são guardados nem usados como sessão: o backend valida o ID token no callback, cria a sessão própria e descarta o resto.

**Login com Google (OIDC)**
- Authorization Code com PKCE, tratado pelo backend (ex.: Spring OAuth2 Client). Escopos só `openid email profile`. O parâmetro `state` e o `nonce` são obrigatórios e validados.
- Só se aceita o e-mail se o Google informar `email_verified = true`. O identificador estável da conta é o `sub` do Google, não o e-mail. O `sub` fica guardado no usuário.
- O client ID e o client secret ficam fora do repositório, em variáveis de ambiente ou gerenciador de segredos. As URIs de callback são cadastradas por ambiente (local, produção).

**Vínculo entre os dois métodos**
- Existe um único `User` por pessoa. Se um login com Google chega com e-mail verificado já cadastrado por senha, a conta é vinculada ao mesmo `User` só depois de o usuário confirmar a senha daquela conta. Vincular automaticamente, só pelo e-mail, permitiria tomar uma conta criada antes por outra pessoa com o mesmo e-mail.
- O modelo precisa permitir mais de um método por usuário. O campo único `User.auth_method` de `docs/data-model-v1.md` deixa de bastar. A forma exata (por exemplo, uma tabela de identidades de login) é decidida na implementação (AXI-11), e o modelo de dados é atualizado lá.
- Usuário criado só pelo Google não tem senha. Pode definir uma depois, o que exige estar com sessão ativa.

**Armazenamento de credenciais (login local)**
- Senha só como hash adaptativo e com salt (Argon2id, ou bcrypt como alternativa), nunca em texto puro nem com criptografia reversível. O hash não aparece em logs nem em respostas da API.
- Tentativas de login têm limite (rate limit e bloqueio temporário por conta/IP). A mensagem de erro é genérica e não revela se o e-mail existe.
- Sem e-mail transacional no V1: o reset de senha, para o usuário único, é feito por um comando administrativo. Reset por e-mail e verificação de e-mail do cadastro local viram pré-requisito quando o produto for multiusuário.
- Segredos da aplicação (credenciais do banco, chaves) ficam fora do repositório.

**Testes e evidência**
- Testes de integração e `evidence:shot --setup` autenticam pelo login local, na API real (`POST` de login), e reaproveitam o cookie. Não existe rota nem perfil de "login sem senha".
- O fluxo do Google não roda em CI com a conta real. Ele é verificado manualmente, com um client OAuth de desenvolvimento, e a evidência registra isso como limitação. Testes automatizados do callback podem usar um IdP OIDC local de teste, sem substituir a verificação manual.

**Tokens OAuth de integrações (Google Calendar, V4)**
- O Calendar tem um fluxo OAuth próprio, iniciado pelo usuário já autenticado, com escopos mínimos (primeiro só leitura; escrita só com consentimento, PRD seção 17). Entrar com Google não concede acesso à agenda, e quem entrou com senha também pode conectar o calendário. O resultado é uma conexão de calendário ligada ao usuário, não um login.
- O refresh token fica no banco **cifrado em repouso** (ex.: AES-GCM com chave fora do banco). O access token fica só em memória ou cache de curta duração. O usuário pode desconectar a qualquer momento, e isso revoga o token no Google e apaga o registro.

**Escopo do V1**
- O design no Paper já cobre os dois métodos, então nenhum ajuste de telas é necessário por causa desta decisão.
