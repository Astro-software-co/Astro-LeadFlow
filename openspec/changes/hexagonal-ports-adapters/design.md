# Design

## Context

Isso nasceu de uma discussão sobre migrar para microsserviços (API gateway + orquestrador + um serviço por domínio) para isolar falhas. A investigação técnica (registrada na conversa, não repetida aqui) concluiu: um monólito Spring Boot bem construído já isola erro de negócio por request — um bug num módulo não derruba os outros; só falha de recurso compartilhado (memória, pool de conexão) derruba o processo inteiro, e isso também acontece num microsserviço mal escrito. Com um mantenedor único, sem tráfego real e sem o primeiro deploy ainda rodado, o custo operacional de sistema distribuído (deploy por serviço, observabilidade distribuída, consistência entre bancos, versionamento de contrato entre serviços) não se paga. A decisão foi: não migrar para microsserviços agora; em vez disso, endurecer as fronteiras hexagonais **dentro** do monólito, para que uma extração futura (se e quando fizer sentido) seja troca de adapter, não redesenho.

Levantamento do código mostrou que o projeto **já é mais maduro nisso do que parecia**:
- `saas` (billing): `AbacatePayGateway` (porta) + `AbacatePayClient` (adapter WebClient) — padrão correto.
- `chatbot`: `ChatbotEngine` (porta) + `LexEngine`/`BedrockEngine`/`TemplateEngine`/`MockLexEngine`/`MockBedrockEngine` (adapters) + `EngineSelector`/`ChatbotRouter` — padrão correto, com múltiplos adapters reais e mock convivendo.
- `integrations/webmotors`: `CrmLeadIntake` (porta, consumida pelo domínio CRM) + `CrmLeadIntakeAdapter` (adapter Webmotors) + `WebmotorsApi`/`WebmotorsHttpClient` — padrão correto.
- `communication` (Meta WhatsApp): **gap real** — `MetaClient` é uma `@Component` concreta, sem interface; `TwoFactorService` e os controllers de webhook dependem da classe concreta diretamente.
- Nenhuma integração externa (incluindo as que já têm porta) tem timeout explícito, circuit breaker ou retry configurado — todas usam o `WebClient` builder padrão do Spring.
- Mercado Livre ainda não tem um client dedicado — o código vive mais solto dentro de `ingestion`, consistente com o estado "com falhas conhecidas" do `STATUS.md`.

Ver `proposal.md` para a motivação completa.

## Goals / Non-Goals

**Goals:**
- Formalizar o padrão porta+adapter já predominante no projeto como convenção documentada, para que todo código novo (inclusive o Mercado Livre, ainda por vir) nasça assim.
- Fechar o único gap real de porta ausente (`MetaClient`/communication).
- Dar timeout, circuit breaker e retry a toda chamada de integração externa — ganho de resiliência que vale por si só, hoje, independente de qualquer decisão futura de microsserviços.
- Deixar documentado, no design, como seria a extração de um domínio para serviço separado no futuro — sem implementar nada disso agora.

**Non-Goals:**
- Extrair qualquer módulo para processo/serviço separado.
- API gateway, service mesh, orquestrador, service discovery.
- Mudar o contrato de API pública do sistema (tudo aqui é interno, atrás do controller).
- Resolver o Mercado Livre (`ingestion-hardening`) ou ativar credenciais reais de qualquer integração — essas changes continuam separadas e passam a herdar a borda resiliente construída aqui.

## Decisions

### 1. Convenção oficial: toda integração externa é Porta (interface) + Adapter (implementação)
**Decisão**: documentar `AbacatePayGateway`/`AbacatePayClient` como o exemplo-referência no guia de convenção (task de documentação). Regra: o domínio depende só da interface; a implementação concreta (`@Component`) fica em `<modulo>/infra/`, nomeada `<Integração>Client` ou `<Integração>Adapter`; testes do domínio usam um fake/stub da porta, nunca a implementação real.
**Alternativas consideradas**: nenhuma — já é o padrão predominante, só faltava registrar como convenção e aplicar no único módulo que ainda não segue.

### 2. `MetaGateway` como nova porta para `communication`
**Decisão**: extrair uma interface `MetaGateway` com as operações hoje expostas por `MetaClient` (enviar template, etc.), `MetaClient` passa a implementá-la, e os consumidores (`TwoFactorService`, controllers de webhook, o novo serviço de OTP da change `lgpd-public-deletion-request`) passam a depender da interface. Comportamento não muda; só a dependência deixa de ser concreta.
**Alternativas consideradas**: deixar como está e só a nova OTP pública (`lgpd-public-deletion-request`) já nascer contra uma interface — rejeitado, deixaria uma inconsistência nova (duas formas de depender do mesmo client) em vez de uma correção.

**Atualização na implementação (2026-12-06)**: o levantamento estava incompleto — `communication` já tinha a porta `MetaApiClient` (`RealMetaApiClient`/`MockMetaApiClient`, selecionados por `meta.api.mode`), usada pelo `MessageSenderService`. `MetaClient` era um client duplicado usado só pelo `TwoFactorService`. Para não criar duas portas para a mesma API, `TwoFactorService` passou a usar `MetaApiClient` e `MetaClient` foi removido; `MetaGateway` não existe. Consequência aceita: o 2FA por WhatsApp segue `meta.api.mode` como o resto do envio.

### 3. Resiliência via Resilience4j, configurada por integração (não um default global único)
**Decisão**: adicionar a dependência `resilience4j-spring-boot3` e configurar timeout/circuit breaker/retry por integração (`abacatepay`, `meta`, `webmotors`), não um valor global — cada uma tem perfil de latência e criticidade diferente (ex.: webhook de pagamento não pode ter retry automático sem idempotência; consulta de status pode). Os valores iniciais (timeout, limiar de falha, janela do circuito) ficam documentados na task correspondente e ajustáveis por configuração, não hardcoded.
**Alternativas consideradas**: usar só `WebClient` com timeout manual (`Duration`) sem circuit breaker — mais simples, mas não resolve o caso de uma integração ficando degradada por minutos (sem CB, cada chamada nova paga o timeout inteiro de novo); Resilience4j já é o padrão de fato do ecossistema Spring Boot para isso, baixo custo de adoção.

### 4. Caminho de extração futura (documentado, não implementado)
**Decisão**: registrar aqui, para quando (se) fizer sentido extrair um domínio: a porta já definida (ex.: `MetaApiClient`, `ChatbotEngine`, `CrmLeadIntake`) vira o contrato do serviço extraído; o adapter que hoje chama `WebClient` in-process passa a chamar o novo serviço via HTTP/gRPC, implementando a mesma interface — o resto do monólito não muda uma linha, porque já dependia só da porta. Pré-requisito antes de cogitar isso de verdade: tráfego real, mais de um mantenedor, e um domínio com perfil de escala claramente diferente dos demais (candidato mais provável: `chatbot`, pelo custo/latência de IA ser muito diferente do resto).
**Alternativas consideradas**: nenhuma — é documentação de intenção, não uma decisão técnica a comparar agora.

### 5. Auditoria do adapter Abacate Pay contra a skill `abacatepay`
**Decisão**: usar o checklist de `rules/*/security.md` da skill recém-adicionada (chaves só no backend, nunca expostas ao frontend; variáveis de ambiente; HMAC do webhook; LGPD para dados de cliente) como roteiro de revisão do `AbacatePayClient`/`AbacatePayWebhookController` já existentes. Já confirmado por código: `app.abacatepay.api-key` só é lida no backend (`@Value` no `@Component`, nunca exposta a controller público) e o webhook já exige HMAC-SHA256 (`billing-abacatepay` spec, requirement "Autenticidade do webhook"). A auditoria é só conferência pontual, não reescrita.

## Risks / Trade-offs

- [Configurar circuit breaker errado pode mascarar uma falha real como "integração fora do ar" quando é bug local] → Logar a abertura do circuito com o motivo (threshold, última falha), igual ao padrão de log já usado em outros jobs do projeto (`PrivacyRetentionJob`, etc.).
- [Retry automático em cima de uma operação não-idempotente poderia duplicar uma cobrança] → Requisito explícito na spec: retry só para leitura/consulta; criação (checkout, template) nunca é repetida automaticamente sem chave de idempotência.
- [Dependência nova (Resilience4j) para um projeto que já tem bastante superfície] → Biblioteca padrão do ecossistema Spring Boot, baixo risco de manutenção, usada amplamente.
- [Mudar `MetaClient` para trás de uma interface sem querer alterar comportamento] → Nenhuma lógica muda, só a assinatura de dependência; testes existentes de `TwoFactorService`/webhook continuam cobrindo o comportamento.

## Migration Plan

1. Dependência Resilience4j no `build.gradle.kts`; configuração base por integração (`application.yaml`/profiles).
2. `MetaGateway` extraída; `MetaClient` implementa; consumidores atualizados para depender da interface.
3. Timeout + circuit breaker + retry aplicados a `AbacatePayClient`, `MetaClient`, `WebmotorsHttpClient` (demais integrações seguem a mesma convenção quando forem criadas, ex. Mercado Livre em `ingestion-hardening`).
4. Guia curto de convenção (`docs/` ou `openspec/specs` conforme já organizado) documentando o padrão porta+adapter e o caminho de extração futura.
5. Sem rollback especial — mudança é aditiva e não muda contrato de API; reverter é só não aplicar a resiliência (a porta/adapter em si não quebra nada ao ficar).
