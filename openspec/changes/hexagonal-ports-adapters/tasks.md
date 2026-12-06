# Tasks

## 1. Convenção e documentação

- [ ] 1.1 Escrever o guia curto de convenção arquitetural (porta+adapter, onde cada peça mora, exemplo de referência `AbacatePayGateway`/`AbacatePayClient`, e a seção de "caminho de extração futura" do design.md). Verificar que o guia existe e referencia pelo menos um exemplo real do código.

## 2. Dependência de resiliência

- [x] 2.1 Adicionar `resilience4j-spring-boot3` (e `resilience4j-kotlin` se aplicável) ao `backend/build.gradle.kts`. Verificar `./gradlew build` sem erro de dependência.
- [x] 2.2 Configuração base por integração (`abacatepay`, `meta`, `webmotors`) em `application.yaml`: timeout, limiar de falha do circuit breaker, janela de espera, número de tentativas de retry. Verificar com teste de contexto que a configuração carrega sem erro.

## 3. Fechar o gap de porta em `communication` (Meta)

- [x] 3.1 ~~Extrair interface `MetaGateway`~~ — a porta já existia: `MetaApiClient` (adapters `RealMetaApiClient`/`MockMetaApiClient`, usada por `MessageSenderService`). `MetaClient` era um client HTTP duplicado, usado só por `TwoFactorService`; nenhum controller de webhook dependia dele. Decisão do Ruy (2026-12-06): unificar em `MetaApiClient` em vez de criar uma segunda porta para a mesma API (alternativa rejeitada na decisão 2 do design). `MetaClient` e `app.meta.api-url` removidos.
- [x] 3.2 `TwoFactorService` passa a depender de `MetaApiClient.sendTemplate`. Efeito: o 2FA por WhatsApp segue `meta.api.mode` (em `mock` é só logado). Testes de `AuthService`, `MessageSender*` e `LeadIngestion*` passam sem alteração; `TwoFactorServiceTest` novo cobre o envio pela porta.

## 4. Resiliência na borda de cada adapter

- [x] 4.1 Timeout, circuit breaker e retry (só para operações de leitura/consulta) em `AbacatePayClient`. Teste: chamada que excede o timeout falha de forma explícita; sequência de falhas abre o circuito e novas chamadas falham imediatamente sem nova tentativa de rede.
- [ ] 4.2 Mesma coisa em `RealMetaApiClient` (porta `MetaApiClient`). Teste equivalente ao 4.1.
- [ ] 4.3 Mesma coisa em `WebmotorsHttpClient`. Teste equivalente ao 4.1.
- [ ] 4.4 Confirmar que nenhuma operação de escrita (checkout, criação de cobrança, envio de template) ganhou retry automático sem chave de idempotência — teste explícito garantindo que uma falha transitória nessas operações não gera chamada duplicada.

## 5. Auditoria do adapter Abacate Pay (skill `abacatepay`)

- [ ] 5.1 Revisar `AbacatePayClient`/`AbacatePayWebhookController`/`AbacatePayWebhookSignatureFilter` contra o checklist de `rules/go/security.md` (ou `rules/ts/security.md`) da skill: chave só no backend, HMAC do webhook, variáveis de ambiente, LGPD para dados de cliente. Registrar no `openspec/STATUS.md` qualquer gap encontrado que exija decisão de negócio (sem corrigir aqui se for esse o caso).

## Workflow follow-up

- Arquivar a change (`/openspec-archive-change`) depois que os testes desta lista passarem.
- Aplicar a mesma convenção ao Mercado Livre quando a change `ingestion-hardening` for implementada.
