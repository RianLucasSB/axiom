**PRODUCT DOCUMENTATION**

Axiom

Product Requirements Document\
Personal Learning System

Versão 0.1 \| 02 de dezembro de 2026

# 1. Resumo executivo

Axiom é um sistema pessoal de aprendizado que transforma objetivos de
longo prazo em um plano de estudos executável, acompanha a aquisição de
competências e adapta atividades com base no desempenho, disponibilidade
e evidências de aprendizagem. O primeiro usuário é o próprio criador,
que deseja preparar-se para oportunidades internacionais como Forward
Deployed Engineer (FDE) ou AI Engineer, mantendo Software Engineer como
caminho alternativo.

O produto deve reduzir a carga mental de decidir o que estudar, quando
estudar e como revisar. Em vez de ser apenas um checklist ou repositório
de cursos, Axiom combina currículo estruturado, sessões de estudo,
notas, flashcards, avaliações, repetição espaçada, planejamento de
rotina e, progressivamente, um tutor com IA.

# 2. Visão e princípios do produto

Visão: o usuário define onde quer chegar; Axiom organiza o que aprender,
quando aprender e como verificar se aprendeu.

- Competência acima de consumo: assistir a uma aula não equivale a
  dominar um assunto.

- Aprendizagem ativa: priorizar recuperação ativa, prática, explicação
  com palavras próprias e aplicação.

- Adaptação com evidências: recomendações devem considerar resultados de
  avaliações, revisões e projetos.

- Rotina realista: planejar a partir da disponibilidade e dos
  compromissos, sem assumir tempo ilimitado.

- Entrega incremental: construir primeiro um sistema útil sem IA e
  adicionar inteligência progressivamente.

- Human-in-the-loop: o usuário mantém controle sobre currículo, agenda,
  recomendações e alterações importantes.

- Portabilidade: conteúdo, notas e histórico devem poder ser exportados.

# 3. Problema

Pessoas que estudam para uma transição ou evolução profissional
enfrentam excesso de conteúdo, dificuldade para priorizar, falta de
continuidade, revisões inconsistentes e pouca conexão entre teoria e
prática. Ferramentas isoladas para tarefas, notas, flashcards, cursos e
calendários fragmentam o processo.

# 4. Objetivos e resultados esperados

  -----------------------------------------------------------------------
  **Objetivo**                        **Resultado observável**
  ----------------------------------- -----------------------------------
  Planejamento claro                  Roadmap com competências,
                                      pré-requisitos, objetivos e
                                      atividades.

  Execução diária                     Plano do dia com sessões e tarefas
                                      adequadas à disponibilidade.

  Retenção                            Revisões espaçadas e recuperação
                                      ativa com histórico de desempenho.

  Domínio demonstrável                Critérios de domínio baseados em
                                      explicação, avaliação e aplicação.

  Aprendizagem prática                Projetos e exercícios ligados às
                                      competências estudadas.

  Preparação profissional             Visibilidade de lacunas para FDE/AI
                                      Engineer e Software Engineer.
  -----------------------------------------------------------------------

# 5. Não objetivos do MVP

- Não será inicialmente uma plataforma pública multiusuário ou
  marketplace de cursos.

- Não hospedará nem reproduzirá cursos de terceiros; armazenará
  referências e progresso.

- Não tentará substituir professores, documentação oficial ou mentoria
  humana.

- Não terá agentes autônomos com permissão irrestrita para alterar
  currículo ou calendário.

- Não começará com microservices ou infraestrutura distribuída
  desnecessária.

- Não prometerá medir conhecimento com precisão absoluta; apresentará
  estimativas e evidências.

# 6. Usuário inicial e contexto

Usuário inicial: desenvolvedor com aproximadamente cinco anos de
experiência, familiaridade com Java, Spring, React, Node.js, bancos
relacionais e NoSQL, AWS, Docker e CI/CD. Trabalha remotamente,
normalmente das 09h às 18h, e prefere estudar pela manhã quando
possível. A disponibilidade inicial planejada é de aproximadamente 13
horas por semana, sujeita a ajustes.

Objetivo profissional prioritário: FDE / AI Engineer. Objetivo
secundário: Software Engineer internacional. Inglês será uma trilha
independente, com progresso e planejamento separados do currículo
técnico.

# 7. Escopo funcional

## 7.1. V1 --- Learning Management (MVP)

- Cadastro e edição de objetivos profissionais.

- Trilhas, competências, módulos, tópicos e pré-requisitos.

- Objetivos de aprendizagem e critérios de conclusão por tópico.

- Cadastro de recursos externos (URL, tipo, descrição, prioridade e
  status).

- Atividades e tarefas associadas a tópicos.

- Sessões de estudo com duração planejada e realizada.

- Checklist diário e semanal.

- Dashboard com progresso por trilha, horas estudadas e próximas
  atividades.

- Estados: Not Started, Learning, Needs Reinforcement e Mastered.

## 7.2. V2 --- Knowledge Management

- Editor de notas por tópico e por sessão.

- Resumos, explicações próprias, dúvidas e exemplos de código.

- Criação manual de flashcards.

- Revisões com agendamento espaçado; avaliar integração/implementação do
  FSRS.

- Banco de perguntas e avaliações.

- Histórico de respostas, dificuldade percebida e desempenho.

## 7.3. V3 --- AI Learning Assistant

- Geração assistida de flashcards e perguntas a partir de notas e
  materiais autorizados.

- Tutor contextualizado pelo conteúdo do usuário (RAG).

- Feedback sobre respostas com identificação de acertos, lacunas e
  possíveis erros.

- Sugestão de exercícios e aplicações práticas.

- Recomendações de reforço, sujeitas à confirmação do usuário.

- Exibição das fontes utilizadas pelo tutor e indicação de incerteza.

## 7.4. V4 --- Smart Scheduling

- Cadastro de disponibilidade recorrente e exceções.

- Integração com Google Calendar, inicialmente leitura de eventos e
  criação de sessões com consentimento.

- Planejamento de sessões em horários livres.

- Replanejamento de atividades não concluídas, sem acumular
  indefinidamente atrasos.

- Limites de carga diária/semanal e períodos de descanso.

- Confirmação antes de criar, mover ou excluir eventos externos.

## 7.5. V5 --- Adaptive Learning

- Identificação de lacunas por competência com base em evidências.

- Ajuste da sequência de estudo respeitando pré-requisitos.

- Recomendação de revisão, reforço ou avanço.

- Reavaliação de competências ao longo do tempo.

- Explicação transparente do motivo de cada recomendação.

## 7.6. Career Readiness

- Mapa de competências para FDE / AI Engineer e Software Engineer.

- Registro de projetos, repositórios, documentação e demonstrações.

- Registro de vagas, candidaturas, entrevistas e feedback.

- Comparação manual ou assistida entre requisitos de vagas e
  competências.

- Painel de prontidão profissional sem apresentar pontuação como
  garantia de contratação.

# 8. Requisitos funcionais detalhados do MVP

  -----------------------------------------------------------------------
  **ID**                              **Requisito**
  ----------------------------------- -----------------------------------
  FR-01                               O usuário pode criar e editar
                                      objetivos com descrição, prioridade
                                      e data-alvo opcional.

  FR-02                               O usuário pode criar trilhas,
                                      competências, módulos e tópicos em
                                      estrutura hierárquica.

  FR-03                               Um tópico pode ter múltiplos
                                      pré-requisitos; o sistema deve
                                      sinalizar dependências pendentes.

  FR-04                               Cada tópico pode armazenar
                                      objetivos de aprendizagem,
                                      estimativa de duração e nível de
                                      dificuldade.

  FR-05                               O usuário pode associar recursos
                                      externos a um tópico e marcar
                                      status de leitura/consumo.

  FR-06                               O usuário pode criar atividades com
                                      tipo, duração estimada, prioridade
                                      e status.

  FR-07                               O usuário pode iniciar, pausar e
                                      concluir uma sessão de estudo,
                                      registrando duração real.

  FR-08                               O dashboard apresenta tarefas do
                                      dia, progresso por trilha e
                                      histórico de sessões.

  FR-09                               O usuário pode registrar
                                      disponibilidade semanal e
                                      compromissos recorrentes
                                      manualmente.

  FR-10                               O sistema mantém histórico de
                                      alterações de status e progresso.
  -----------------------------------------------------------------------

# 9. Regras de domínio e aprendizagem

- Progresso de conteúdo e domínio de competência são conceitos
  distintos.

- Concluir atividades não deve, por si só, marcar uma competência como
  Mastered.

- Mastered deve exigir evidências configuráveis, como explicação
  própria, avaliação e aplicação prática.

- Needs Reinforcement pode ser atribuído por desempenho baixo,
  dificuldade reportada ou revisão vencida.

- Pré-requisitos devem ser considerados ao sugerir o próximo tópico.

- O usuário pode sobrescrever recomendações e registrar o motivo.

- O sistema deve preservar histórico de tentativas e avaliações; não
  sobrescrever evidências antigas.

# 10. Metodologias de aprendizagem

  -----------------------------------------------------------------------
  **Metodologia**                     **Como será aplicada**
  ----------------------------------- -----------------------------------
  Active Recall / Retrieval Practice  Perguntas e testes sem consulta ao
                                      material.

  Spaced Repetition                   Revisões programadas conforme
                                      desempenho e intervalo.

  Feynman Technique                   Explicação de conceitos com
                                      palavras próprias e feedback.

  Project-Based Learning              Projetos ligados a competências e
                                      objetivos profissionais.

  Deliberate Practice                 Exercícios direcionados a lacunas
                                      específicas.

  Interleaving                        Alternância planejada de assuntos
                                      relacionados quando apropriado.
  -----------------------------------------------------------------------

# 11. Currículo inicial

  ------------------------------------------------------------------------
  **Fase**          **Semanas**       **Conteúdo         **Entrega**
                                      principal**        
  ----------------- ----------------- ------------------ -----------------
  1\. AI            1--4              AI/ML/DL,          Experimento
  Foundations                         paradigmas de      simples de ML
                                      aprendizado, redes documentado
                                      neurais, Python e  
                                      dados              

  2\. Understanding 5--8              NLP, tokenização,  Experimento de
  LLMs                                embeddings,        similaridade
                                      Transformers,      semântica
                                      attention,         
                                      treinamento e      
                                      inferência         

  3\. AI            9--12             APIs, prompting,   Tutor baseado em
  Application                         structured         documentos
  Engineering                         outputs, function  próprios
                                      calling, RAG e     
                                      avaliação          

  4\. Agentic AI    13--16            Agentes,           Agente que
                                      ferramentas,       consulta
                                      workflows, estado, progresso e
                                      memória, MCP e     sugere estudo
                                      supervisão         

  5\. Production AI 17--20            Avaliação,         Versão funcional
  & System Design                     observabilidade,   do Axiom em
                                      segurança, system  produção
                                      design, AWS e      
                                      deploy             

  6\. Career        21--24            Algoritmos,        Portfólio e
  Readiness                           entrevistas de     simulações de
                                      system design,     entrevista
                                      behavioral,        
                                      portfólio e        
                                      candidaturas       
  ------------------------------------------------------------------------

O currículo de 24 semanas é uma primeira versão e deve ser validado por
diagnóstico de competências. Inglês é uma trilha independente e não está
incluído na carga horária técnica de 13 horas semanais.

# 12. Rotina e alocação de tempo

Carga inicial desejada: aproximadamente 13 horas por semana. O usuário
prefere estudar pela manhã, com janela de referência entre 07:30 e
09:00, e pode distribuir atividades adicionais no fim de semana. O
planejamento deve ser configurável e nunca assumir que essa janela está
sempre livre.

- AI Fundamentals / AI Engineering: 5 h por semana.

- System Design / Software Engineering: 2 h por semana.

- Algoritmos: 1 h por semana.

- Desenvolvimento do Axiom: 3 h por semana.

- Revisões: 1 h por semana.

- A alocação pode ser alterada pelo usuário e pelo planejamento
  adaptativo, com confirmação.

# 13. Stack e arquitetura técnica sugeridas

A stack é uma hipótese inicial, não uma decisão irreversível. Deve ser
validada durante o desenho técnico.

  -----------------------------------------------------------------------
  **Camada**              **Tecnologia sugerida** **Responsabilidade**
  ----------------------- ----------------------- -----------------------
  Frontend                Next.js, React,         Dashboard, roadmap,
                          TypeScript              sessões e experiência
                                                  do usuário

  Backend principal       Java + Spring Boot      Regras de domínio, API,
                                                  autenticação e
                                                  persistência

  Banco de dados          PostgreSQL              Dados relacionais e
                                                  histórico

  Busca vetorial          pgvector                Embeddings e
                                                  recuperação semântica
                                                  na fase de IA

  Serviço de IA           Python + FastAPI        Orquestração de tarefas
                          (quando necessário)     de IA e experimentos

  LLM                     API de provedor         Tutor, geração e
                          selecionado             avaliação assistida

  Cache/fila              Redis, se justificado   Cache e processamento
                                                  assíncrono

  Infraestrutura          Docker e AWS            Ambientes, deploy e
                                                  operação

  CI/CD                   GitHub Actions          Build, testes e
                                                  implantação
  -----------------------------------------------------------------------

Arquitetura inicial recomendada: monólito modular Spring Boot. Um
serviço Python separado só deve ser introduzido quando houver
necessidade concreta de bibliotecas, processamento ou experimentação em
Python. Evitar microservices no início.

# 14. Módulos de domínio sugeridos

- Identity & Profile: usuário, preferências e configurações.

- Goals & Career: objetivos profissionais e preparação de carreira.

- Curriculum: trilhas, competências, módulos, tópicos e dependências.

- Resources: materiais e referências externas.

- Learning Execution: atividades, sessões, tarefas e checklists.

- Knowledge: notas, resumos e exemplos.

- Assessment: perguntas, tentativas, avaliações e evidências.

- Review: flashcards, agendamento e histórico de revisão.

- Scheduling: disponibilidade, plano e eventos de calendário.

- AI Assistant: tutor, RAG, geração, avaliação e recomendações.

# 15. Modelo de dados inicial (conceitual)

- User, UserPreference, Goal, CareerTrack

- LearningTrack, Skill, Module, Topic, TopicPrerequisite

- LearningObjective, LearningResource, Activity

- StudySession, StudyNote, Task, RoutineAvailability

- Flashcard, ReviewSchedule, ReviewAttempt

- Question, Assessment, AssessmentAttempt, AssessmentResult

- Project, ProjectEvidence, JobApplication, InterviewRecord

- CalendarConnection, CalendarEventReference, Recommendation

As entidades devem ter identificadores estáveis, timestamps de
criação/atualização e, quando relevante, histórico de status. O desenho
físico do banco deve ocorrer após validação dos fluxos do MVP.

# 16. Requisitos não funcionais

- Segurança: autenticação segura, autorização por usuário e proteção de
  segredos.

- Privacidade: notas, objetivos e dados de calendário são privados por
  padrão.

- Integrações: tokens OAuth devem ser armazenados com proteção adequada
  e escopos mínimos.

- Confiabilidade: operações de progresso e avaliações devem ser
  persistidas sem perda.

- Usabilidade: tarefas do dia devem ser acessíveis com poucos passos.

- Acessibilidade: navegação por teclado, contraste adequado e estrutura
  semântica.

- Observabilidade: logs estruturados e monitoramento de erros nas fases
  de produção.

- Portabilidade: exportação de dados essenciais em formato aberto,
  quando viável.

- Custos: chamadas a modelos devem ter limites, registro de uso e
  possibilidade de desativação.

# 17. Integração com calendário

- Integração inicial planejada: Google Calendar.

- Primeiro passo: consultar eventos e disponibilidade com escopos
  mínimos.

- Segundo passo: sugerir blocos de estudo em horários livres.

- Terceiro passo: criar eventos somente após consentimento explícito.

- O sistema deve evitar duplicidade, respeitar fuso horário e tratar
  eventos alterados externamente.

- Se a integração estiver indisponível, o usuário ainda poderá planejar
  a rotina manualmente.

# 18. Métricas de sucesso

  -----------------------------------------------------------------------
  **Métrica**                         **Definição / uso**
  ----------------------------------- -----------------------------------
  Aderência ao plano                  Atividades concluídas em relação às
                                      planejadas.

  Consistência                        Dias/semanas com sessões
                                      realizadas.

  Tempo de estudo                     Tempo planejado versus tempo
                                      efetivo.

  Retenção                            Desempenho em revisões ao longo do
                                      tempo.

  Domínio demonstrado                 Competências com evidências
                                      suficientes.

  Aplicação prática                   Projetos/exercícios concluídos e
                                      vinculados a competências.

  Utilidade do planejamento           Percentual de recomendações aceitas
                                      ou ajustadas pelo usuário.
  -----------------------------------------------------------------------

As métricas devem apoiar decisões, não gerar culpa ou gamificação
excessiva.

# 19. Riscos e mitigação

  -----------------------------------------------------------------------
  **Risco**                           **Mitigação**
  ----------------------------------- -----------------------------------
  Escopo excessivo                    MVP pequeno e entregas por versão.

  Planejamento irrealista             Limites de carga e replanejamento
                                      com aprovação.

  Falsa sensação de domínio           Exigir evidências variadas e
                                      revisões posteriores.

  Respostas incorretas da IA          Fontes, avaliação, feedback do
                                      usuário e sinalização de incerteza.

  Dependência de fornecedor           Camada de abstração para provedor
                                      de LLM.

  Custos de IA                        Limites, cache, telemetria e
                                      modelos adequados à tarefa.

  Integração de calendário invasiva   Escopos mínimos e consentimento
                                      antes de escrever eventos.
  -----------------------------------------------------------------------

# 20. Roadmap de desenvolvimento sugerido

  -----------------------------------------------------------------------
  **Etapa**               **Escopo**              **Critério de saída**
  ----------------------- ----------------------- -----------------------
  0\. Discovery & Design  Fluxos, personas,       Escopo do MVP validado
                          modelo de domínio,      
                          wireframes e decisões   
                          técnicas                

  1\. Foundation          Projeto, autenticação,  Aplicação executável e
                          banco, layout e         persistência básica
                          navegação               

  2\. Curriculum          Trilhas, tópicos,       Currículo navegável e
                          pré-requisitos e        editável
                          recursos                

  3\. Execution           Atividades, sessões,    Usuário consegue
                          checklists e dashboard  planejar e executar
                                                  estudos

  4\. Knowledge           Notas, flashcards,      Ciclo de estudo e
                          revisões e avaliações   revisão funcional

  5\. AI Assistant        Tutor, RAG, geração e   IA contextualizada com
                          feedback                controles

  6\. Scheduling          Disponibilidade e       Plano integrado com
                          Calendar API            agenda

  7\. Adaptation          Recomendações e ajuste  Sistema explica e
                          de roadmap              aplica adaptações
                                                  aprovadas
  -----------------------------------------------------------------------

# 21. Critérios de aceitação do MVP

1.  O usuário consegue criar um objetivo profissional e associar uma
    trilha de aprendizagem.

2.  O usuário consegue cadastrar competências, módulos, tópicos e
    pré-requisitos.

3.  O usuário consegue associar recursos e atividades aos tópicos.

4.  O usuário consegue gerar uma lista de atividades para um dia e
    marcá-las como concluídas.

5.  O usuário consegue iniciar e finalizar uma sessão, registrando
    duração.

6.  O dashboard reflete corretamente o progresso e o histórico.

7.  O sistema diferencia conclusão de atividade de domínio de
    competência.

8.  Os dados persistem entre sessões e são isolados por usuário.

9.  O usuário consegue editar ou reorganizar manualmente seu plano.

# 22. Decisões em aberto

- Nome e identidade visual definitivos (Axiom é nome provisório aprovado
  para uso inicial).

- Autenticação: login local, Google OAuth ou ambos.

- Estratégia de hospedagem e ambiente de produção.

- Provedor de LLM e política de custos.

- Formato de importação/exportação de currículo.

- Se o produto permanecerá pessoal ou poderá evoluir para multiusuário.

- Diagnóstico inicial para calibrar o currículo de 24 semanas.

- Detalhamento dos recursos e referências de cada tópico do Master
  Curriculum.

# 23. Primeira sequência de trabalho recomendada

10. Validar esta PRD e congelar o escopo do MVP.

11. Criar um documento de arquitetura (ADR inicial) e modelo de domínio.

12. Desenhar os fluxos principais: criar currículo, planejar semana,
    executar sessão e acompanhar progresso.

13. Criar wireframes de Dashboard, Roadmap, Topic Detail e Study
    Session.

14. Implementar a fundação e o módulo Curriculum.

15. Cadastrar a primeira versão do currículo técnico após diagnóstico de
    competências.

16. Usar o próprio Axiom diariamente e registrar melhorias com base no
    uso real.

Fim da PRD --- versão 0.1
