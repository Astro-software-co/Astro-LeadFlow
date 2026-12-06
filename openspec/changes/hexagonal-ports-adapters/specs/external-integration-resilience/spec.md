# Spec Delta

## Purpose

Garante que uma integração externa lenta ou indisponível (Abacate Pay, Meta WhatsApp, Webmotors, Mercado Livre) falhe rápido e de forma previsível, em vez de travar threads do servidor ou propagar lentidão para o resto do sistema.

## ADDED Requirements

### Requirement: Timeout em toda chamada a integração externa
Toda chamada HTTP a uma integração externa (Abacate Pay, Meta, Webmotors, Mercado Livre) SHALL ter um timeout configurado explicitamente. Nenhuma chamada SHALL depender do timeout padrão (ou ausência dele) do cliente HTTP.

#### Scenario: Integração não responde
- **WHEN** uma integração externa não responde dentro do timeout configurado
- **THEN** a chamada falha com um erro explícito, sem bloquear a thread indefinidamente

### Requirement: Circuit breaker por integração
O sistema SHALL abrir o circuito de uma integração externa após uma sequência de falhas consecutivas (taxa configurável), interrompendo novas tentativas por um período de espera, e SHALL voltar a tentar (half-open) após esse período.

#### Scenario: Falhas consecutivas abrem o circuito
- **WHEN** uma integração externa falha repetidamente acima do limiar configurado
- **THEN** novas chamadas a essa integração falham imediatamente (sem nova tentativa de rede) até o circuito permitir uma nova tentativa

### Requirement: Retry com backoff para falhas transitórias
Para operações idempotentes (ex.: consultas, leitura de status), o sistema SHALL tentar novamente um número limitado de vezes com backoff crescente antes de propagar a falha. Operações não-idempotentes (ex.: criar cobrança) SHALL NOT ser repetidas automaticamente sem controle de idempotência.

#### Scenario: Falha transitória em operação de leitura
- **WHEN** uma consulta a uma integração externa falha por erro transitório (timeout, 5xx)
- **THEN** o sistema tenta novamente até o limite configurado antes de reportar falha

#### Scenario: Operação de escrita não é duplicada
- **WHEN** uma chamada de criação (ex.: checkout) falha por erro transitório
- **THEN** o sistema SHALL NOT reenviar automaticamente a mesma criação sem uma chave de idempotência
