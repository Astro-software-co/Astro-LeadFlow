# Proposal

## Why

O time (hoje um mantenedor único apoiado em agentes) discutiu migrar para microsserviços com API gateway e orquestrador para isolar o raio de explosão de cada domínio. Investigação mostrou que o monólito Spring Boot atual já isola falhas de negócio por request (um erro não tratado num módulo não derruba os outros) e que o custo operacional de microsserviços (deploy, observabilidade, consistência distribuída) não se paga ainda, sem tráfego real e com um único mantenedor. Em vez disso, o ganho real de resiliência está nas chamadas às integrações externas (Abacate Pay, Meta WhatsApp, Webmotors, Mercado Livre), que hoje não têm timeout, circuit breaker nem retry — uma integração de terceiro lenta ou fora do ar pode travar threads do servidor sem limite. O projeto já tem, em pelo menos um módulo (`saas`/Abacate Pay), o padrão porta+adapter corretamente aplicado (`AbacatePayGateway` interface + `AbacatePayClient` implementação); os demais módulos de integração externa (`communication`/Meta, `ingestion`/Webmotors e Mercado Livre) ainda expõem a classe concreta do cliente HTTP direto para quem consome, sem porta.

## What Changes

- Formalizar e documentar o padrão porta+adapter já usado em `saas/infra/AbacatePayGateway` como a convenção oficial do projeto para qualquer integração externa, pavimentando o caminho para uma eventual extração futura em serviço (cada porta já seria o contrato do serviço; a extração deixa de ser um redesenho e vira só mudar o adapter de "chamada local" para "chamada de rede").
- Introduzir uma porta (interface) para `MetaClient` (hoje classe concreta sem abstração), preservando o comportamento atual — os consumidores passam a depender da interface, não da implementação.
- Adicionar resiliência (timeout, circuit breaker, retry com backoff) na borda de cada adapter de integração externa: Abacate Pay, Meta WhatsApp, Webmotors, Mercado Livre. Hoje nenhuma chamada externa tem esses limites.
- Auditar o adapter do Abacate Pay contra as boas práticas da skill `abacatepay` (chaves só no backend, HMAC do webhook, variáveis de ambiente, LGPD para dados de cliente) e registrar os gaps encontrados — sem necessariamente fechá-los nesta change se exigirem decisão de negócio separada.
- **Não inclui** extrair qualquer módulo para um processo/serviço separado, API gateway ou orquestrador — isso fica fora de escopo até haver necessidade real de escala/time (ver `design.md`).
- **Não inclui** ativar credenciais reais de nenhuma integração — isso continua nas changes já existentes (`abacatepay-sandbox-validation`, `meta-whatsapp-real`, `ingestion-hardening`), que passam a herdar a borda já resiliente construída aqui.

## Capabilities

### New Capabilities
- `external-integration-resilience`: comportamento observável de timeout, circuit breaker e retry nas chamadas a integrações externas (Abacate Pay, Meta, Webmotors, Mercado Livre) — o sistema falha rápido e de forma previsível quando um terceiro está lento ou indisponível, em vez de travar a thread.

### Modified Capabilities
(nenhuma — `billing-abacatepay` e `whatsapp-communication` descrevem regras de negócio que não mudam; a resiliência é um comportamento novo e cross-cutting, coberto pela capability acima)

## Impact

- Backend: nova interface `MetaGateway`/`MetaClientGateway` (nome exato definido no design) para `communication`; adapters de `ingestion` (Webmotors, Mercado Livre) revisados para o mesmo padrão onde ainda não existir; nova dependência de resiliência (Resilience4j, ou equivalente nativo do Spring) configurada por integração; testes com fakes/stubs das portas (hoje alguns testes já usam mocks de `AbacatePayGateway`, o padrão se estende aos demais).
- Nenhuma migration de banco. Nenhuma mudança de contrato de API pública (a mudança é interna, atrás do controller).
- Documentação: novo guia curto de convenção arquitetural (onde registrar uma porta nova, como configurar a resiliência de um adapter) para orientar qualquer integração futura (inclusive uma eventual extração para microsserviço).
