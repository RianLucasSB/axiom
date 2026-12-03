---
status: accepted
---

# Mastery State é derivado de Evidence, nunca um campo editável diretamente

A regra de domínio já existia em `CONTEXT.md` ("Content Progress vs. Mastery"): concluir Activities não implica Mastery, e `Mastered` exige evidências. Ao desenhar os fluxos (`docs/flows.md`) e o modelo de dados do V1, isso precisa de uma decisão estrutural: nada na aplicação — nem o próprio usuário via UI, nem uma rotina de progresso — pode escrever o Mastery State de uma Skill diretamente. Ele é sempre recalculado a partir dos registros de Evidence daquela Skill (Diagnostic, Assessment Result, explicação própria avaliada, aplicação prática registrada).

Decisão: `Mastery State` é uma projeção derivada (read-model), recomputada a partir da Evidence mais recente/relevante de cada Skill — não uma coluna livremente editável em `skills` ou em uma tabela de progresso do usuário. Qualquer alteração de Mastery passa, obrigatoriamente, por criar um novo registro de Evidence primeiro.

Consequência: toda alteração de Mastery é auditável (basta olhar a Evidence que a gerou) e a regra de domínio é garantida pela própria estrutura dos dados, não apenas por validação de formulário. O custo é que não existe um "editar estado de domínio" simples na UI — o usuário sobrescreve via registro de uma nova Evidence (ex.: nota justificando a sobrescrita), nunca editando o valor em si.
