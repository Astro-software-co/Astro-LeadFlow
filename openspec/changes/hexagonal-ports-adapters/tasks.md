# Tasks

## 1. Convenção e documentação

- [ ] 1.1 Escrever o guia curto de convenção arquitetural (porta+adapter, onde cada peça mora, exemplo de referência `AbacatePayGateway`/`AbacatePayClient`, e a seção de "caminho de extração futura" do design.md). Verificar que o guia existe e referencia pelo menos um exemplo real do código.

## 2. Dependência de resiliência

- [x] 2.1 Adicionar `resilience4j-spring-boot3` (e `resilience4j-kotlin` se aplicável) ao `backend/build.gradle.kts`. Verificar `./gradlew build` sem erro de dependência.
- [x] 2.2 Configuração base por integração (`abacatepay`, `meta`, `webmotors`) em `application.yaml`: timeout, limiar de falha do circuit breaker, janela de espera, número de tentativas de retry. Verificar com teste de contexto que a configuração carrega sem erro.

## 3. Fechar o gap de porta em `communication` (Meta)

- [ ] 3.1 Extrair interface `MetaGateway` com as operações hoje expostas por `MetaClient`; `MetaClient` passa a implementá-la. Verificar que `./gradlew compileKotlin` passa sem erro e que a interface cobre toda operação hoje usada por `TwoFactorService` e pelos controllers de webhook.
- [ ] 3.2 Atualizar `TwoFactorService` e demais consumidores para depender de `MetaGateway`, não de `MetaClient` diretamente. Verificar que os testes existentes desses consumidores continuam passando sem alteração de asserção (comportamento idêntico).

## 4. Resiliência na borda de cada adapter

- [ ] 4.1 Timeout, circuit breaker e retry (só para operações de leitura/consulta) em `AbacatePayClient`. Teste: chamada que excede o timeout falha de forma explícita; sequência de falhas abre o circuito e novas chamadas falham imediatamente sem nova tentativa de rede.
- [ ] 4.2 Mesma coisa em `MetaClient` (via `MetaGateway`). Teste equivalente ao 4.1.
- [ ] 4.3 Mesma coisa em `WebmotorsHttpClient`. Teste equivalente ao 4.1.
- [ ] 4.4 Confirmar que nenhuma operação de escrita (checkout, criação de cobrança, envio de template) ganhou retry automático sem chave de idempotência — teste explícito garantindo que uma falha transitória nessas operações não gera chamada duplicada.

## 5. Auditoria do adapter Abacate Pay (skill `abacatepay`)

- [ ] 5.1 Revisar `AbacatePayClient`/`AbacatePayWebhookController`/`AbacatePayWebhookSignatureFilter` contra o checklist de `rules/go/security.md` (ou `rules/ts/security.md`) da skill: chave só no backend, HMAC do webhook, variáveis de ambiente, LGPD para dados de cliente. Registrar no `openspec/STATUS.md` qualquer gap encontrado que exija decisão de negócio (sem corrigir aqui se for esse o caso).

## Workflow follow-up

- Arquivar a change (`/openspec-archive-change`) depois que os testes desta lista passarem.
- Aplicar a mesma convenção ao Mercado Livre quando a change `ingestion-hardening` for implementada.
