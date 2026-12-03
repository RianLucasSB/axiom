---
status: accepted
---

# Diagnóstico de competências como fluxo de onboarding dentro do produto

O PRD (seção 23, passo 6) e o Project Context sugerem calibrar o currículo de 24 semanas por meio de um "diagnóstico de competências" antes de fixar a carga de cada tópico — o que lia como um processo externo ao produto (ex.: conversa, planilha), feito antes de implementar o V1.

Decisão: o Diagnostic (ver `CONTEXT.md`) é um fluxo dentro do próprio Axiom — executado pelo usuário autenticado, disparado no onboarding (primeiro acesso), e seu resultado é persistido como Evidence, definindo o Mastery State inicial de cada Skill. Não haverá diagnóstico feito fora do produto como pré-requisito para começar a construir.

Consequência: a calibração fina do currículo de 24 semanas só pode ocorrer depois que a fundação do produto (Identity/Auth + Curriculum + um Assessment mínimo) já existir — ou seja, depois da etapa "1. Foundation" do roadmap (PRD seção 20), não antes dela. Até lá, a grade de estudos em `curriculum/` permanece como hipótese inicial sem calibração por diagnóstico, e o Skill deve ter um Mastery State padrão (`Not Started`) até que o onboarding seja executado.
