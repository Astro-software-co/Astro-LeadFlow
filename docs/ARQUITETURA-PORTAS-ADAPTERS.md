# Portas e adapters para integrações externas

Convenção oficial do backend para qualquer chamada a terceiro (pagamento, WhatsApp, marketplace, IA).
Origem: change OpenSpec `hexagonal-ports-adapters`.

## A regra

1. **Porta** = interface Kotlin com as operações que o domínio precisa, nos termos do domínio.
2. **Adapter** = `@Component` que implementa a porta e fala HTTP/SDK com o terceiro. Fica em `<modulo>/infra/`
   (ou num subpacote do módulo, como `communication/meta/`), nomeado `<Integração>Client`,
   `<Integração>HttpClient` ou `<Integração>Adapter`.
3. O domínio (services, controllers, jobs) depende **só da porta**. Nunca injete a classe concreta.
4. Testes do domínio usam um mock/fake da porta (`mockk<AbacatePayGateway>()`), nunca o adapter real.
5. Uma API externa tem **uma** porta. Antes de criar outra, procure a existente: foi assim que o `MetaClient`
   duplicado (2FA) acabou removido em favor do `MetaApiClient`.
6. Quando há modo mock e real, os dois adapters implementam a mesma porta e uma propriedade escolhe
   (`@ConditionalOnProperty`), como em `meta.api.mode`.

## Exemplos reais no código

| Integração | Porta | Adapter(s) |
|---|---|---|
| Abacate Pay (referência) | `saas/infra/AbacatePayGateway` | `saas/infra/AbacatePayClient` |
| Meta WhatsApp | `communication/meta/MetaApiClient` | `RealMetaApiClient`, `MockMetaApiClient` (`meta.api.mode`) |
| Webmotors (API de leads) | `integrations/webmotors/infra/WebmotorsApi` | `WebmotorsHttpClient` |
| Webmotors → CRM | `CrmLeadIntake` (consumida pela integração) | `CrmLeadIntakeAdapter` |
| Chatbot | `chatbot/engine/ChatbotEngine` | `LexEngine`, `BedrockEngine`, `TemplateEngine` e mocks (`EngineSelector`) |

Todos os caminhos partem de `backend/src/main/kotlin/com/astro/leadflow/shared/modules/`.

## Resiliência na borda do adapter

Toda chamada HTTP a terceiro passa por `shared/resilience/ExternalCallGuard`:

```kotlin
val response = guard.call("abacatepay", idempotent = false) {
    webClient.post().uri(path).bodyValue(payload).retrieve().bodyToMono(type)
}
```

- **Timeout** explícito por integração: `resilience4j.timelimiter.instances.<nome>.timeout-duration`.
- **Circuit breaker** por integração: `resilience4j.circuitbreaker.instances.<nome>`. Abre com falhas seguidas e,
  enquanto aberto, falha na hora sem ir à rede. A transição é logada em WARN com a taxa de falha.
- **Retry com backoff só em leitura** (`idempotent = true`): `resilience4j.retry.instances.<nome>`.
  Escrita (cobrança, checkout, envio de mensagem, aceite de lead) **nunca** é repetida automaticamente sem chave
  de idempotência.
- Só falha transitória conta: timeout, erro de rede e HTTP 5xx (`TransientExternalFailure`). Um 4xx é recusa
  legítima ou bug nosso e não abre o circuito. Se o adapter traduz o status para uma exceção própria, estenda o
  predicado (ex.: `WebmotorsTransientFailure`).
- O guard devolve o erro desembrulhado (`TimeoutException`, `CallNotPermittedException`, `WebClientResponseException`);
  o `catch` do adapter continua traduzindo para a exceção do módulo (`ExternalServiceException`, `WebmotorsApiException`).

### Checklist para uma integração nova (ex.: Mercado Livre em `ingestion-hardening`)

1. Porta + adapter conforme a regra acima.
2. Instâncias `timelimiter` e `circuitbreaker` com o nome da integração no `application.yaml`; `retry` só se houver
   leitura.
3. Chamadas do adapter dentro de `guard.call(nome, idempotent = <só GET/consulta>)`.
4. Testes do adapter com `testGuard(...)` (em `src/test/.../shared/resilience/TestGuards.kt`): timeout falha
   explícito, circuito aberto não chama a rede, escrita com 5xx gera uma única chamada.

## Caminho de extração futura (documentado, não implementado)

Não há plano de microsserviços agora: o monólito já isola erro de negócio por request, e o custo operacional de um
sistema distribuído não se paga com um mantenedor e sem tráfego real.

Se um dia fizer sentido extrair um domínio, a porta vira o contrato do serviço extraído. O adapter que hoje chama o
terceiro in-process passa a chamar o novo serviço por HTTP/gRPC, implementando a mesma interface, e o resto do
monólito não muda uma linha, porque já depende só da porta. A borda de resiliência continua no adapter.

Pré-requisitos antes de cogitar: tráfego real, mais de um mantenedor e um domínio com perfil de escala claramente
diferente dos demais. O candidato mais provável é o `chatbot`, pelo custo e pela latência de IA.
