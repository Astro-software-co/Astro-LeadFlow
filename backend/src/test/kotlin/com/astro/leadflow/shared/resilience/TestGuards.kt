package com.astro.leadflow.shared.resilience

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import io.github.resilience4j.retry.RetryConfig
import io.github.resilience4j.retry.RetryRegistry
import io.github.resilience4j.timelimiter.TimeLimiterConfig
import io.github.resilience4j.timelimiter.TimeLimiterRegistry
import java.time.Duration

/**
 * Guard de teste com o mesmo formato do application.yaml, mas janelas pequenas: o circuito abre após
 * [failuresToOpen] falhas transitórias e o retry (3 tentativas, espera de 1 ms) vale para qualquer integração,
 * para provar que escrita não é repetida mesmo com retry disponível.
 */
fun testGuard(
    timeout: Duration = Duration.ofSeconds(5),
    failuresToOpen: Int = 4,
    transient: TransientExternalFailure = TransientExternalFailure(),
) = ExternalCallGuard(
    CircuitBreakerRegistry.of(
        CircuitBreakerConfig.custom()
            .slidingWindowSize(failuresToOpen)
            .minimumNumberOfCalls(failuresToOpen)
            .failureRateThreshold(100f)
            .waitDurationInOpenState(Duration.ofMinutes(1))
            .recordException(transient)
            .build()
    ),
    RetryRegistry.of(
        RetryConfig.custom<Any>().maxAttempts(3).waitDuration(Duration.ofMillis(1)).retryOnException(transient).build()
    ),
    TimeLimiterRegistry.of(TimeLimiterConfig.custom().timeoutDuration(timeout).build()),
)
