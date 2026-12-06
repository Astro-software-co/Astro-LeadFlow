package com.astro.leadflow.shared.resilience

import io.github.resilience4j.circuitbreaker.CircuitBreaker
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import io.github.resilience4j.retry.Retry
import io.github.resilience4j.retry.RetryRegistry
import io.github.resilience4j.timelimiter.TimeLimiterRegistry
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import reactor.core.Exceptions
import reactor.core.publisher.Mono

/**
 * Borda de resiliência de toda chamada HTTP a terceiro: timeout, circuit breaker e, só em leitura, retry.
 * A configuração é por integração (`resilience4j.*.instances.<integration>` no application.yaml).
 * Ver docs/ARQUITETURA-PORTAS-ADAPTERS.md.
 */
@Component
class ExternalCallGuard(
    private val circuitBreakers: CircuitBreakerRegistry,
    private val retries: RetryRegistry,
    private val timeLimiters: TimeLimiterRegistry,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    init {
        circuitBreakers.allCircuitBreakers.forEach(::logTransitions)
        circuitBreakers.eventPublisher.onEntryAdded { logTransitions(it.addedEntry) }
    }

    /**
     * Executa [request] com o timeout e o circuito de [integration]. `idempotent = true` só para leitura:
     * escrita (cobrança, checkout, envio de mensagem) nunca é repetida automaticamente.
     * O erro sai desembrulhado (ex.: `TimeoutException`, `CallNotPermittedException`) para o adapter traduzir.
     */
    fun <T> call(integration: String, idempotent: Boolean, request: () -> Mono<T>): T? {
        val timeout = timeLimiters.timeLimiter(integration).timeLimiterConfig.timeoutDuration
        val attempt = CircuitBreaker.decorateSupplier(circuitBreakers.circuitBreaker(integration)) {
            try {
                request().timeout(timeout).block()
            } catch (e: RuntimeException) {
                throw Exceptions.unwrap(e)
            }
        }
        return if (idempotent) Retry.decorateSupplier(retries.retry(integration), attempt).get() else attempt.get()
    }

    private fun logTransitions(circuit: CircuitBreaker) {
        circuit.eventPublisher.onStateTransition { event ->
            log.warn(
                "Circuito da integração {}: {} (taxa de falha {}%, limiar {}%, {} chamadas na janela)",
                event.circuitBreakerName,
                event.stateTransition,
                circuit.metrics.failureRate,
                circuit.circuitBreakerConfig.failureRateThreshold,
                circuit.metrics.numberOfBufferedCalls,
            )
        }
    }
}
