---
status: accepted
---

# Começar com monólito modular, não microservices

O produto tem um único usuário inicial e escopo evolutivo por versões (V1 Learning Management → V5 Adaptive Learning). Microservices adicionariam custo operacional (deploy, observabilidade, comunicação entre serviços) sem benefício real nesse estágio, e dividir o domínio prematuramente dificultaria corrigir os limites entre módulos conforme o modelo de domínio (ver `CONTEXT.md`) ainda está sendo descoberto.

Decisão: backend único em Java/Spring Boot, organizado em módulos internos alinhados aos contextos de domínio (Curriculum, Learning Execution, Knowledge, Assessment, Review, Scheduling, AI Assistant, Goals & Career). Um serviço Python/FastAPI separado só será introduzido quando houver necessidade concreta de bibliotecas ou processamento específico de IA (ex.: embeddings, RAG) que não seja razoável fazer em Java — não antes disso.

Consequência: módulos devem manter fronteiras internas claras (sem acoplamento direto entre domínios) para que uma eventual extração futura para serviço separado seja possível sem reescrita completa.
