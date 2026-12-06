package com.astro.leadflow.shared.resilience

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import io.github.resilience4j.retry.RetryRegistry
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration
import io.github.resilience4j.springboot3.timelimiter.autoconfigure.TimeLimiterAutoConfiguration
import io.github.resilience4j.timelimiter.TimeLimiterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.ImportAutoConfiguration
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.core.publisher.Mono
import java.time.Duration

/** T2.2: a configuração `resilience4j.*` do application.yaml carrega com valores por integração. */
@SpringBootTest(classes = [ResilienceConfigTest.Boot::class], webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ResilienceConfigTest {

    @Configuration
    @Import(ExternalCallGuard::class)
    @ImportAutoConfiguration(
        CircuitBreakerAutoConfiguration::class,
        RetryAutoConfiguration::class,
        TimeLimiterAutoConfiguration::class,
    )
    class Boot

    @Autowired lateinit var circuitBreakers: CircuitBreakerRegistry
    @Autowired lateinit var retries: RetryRegistry
    @Autowired lateinit var timeLimiters: TimeLimiterRegistry
    @Autowired lateinit var guard: ExternalCallGuard

    @Test
    fun `cada integracao tem timeout e circuit breaker proprios`() {
        assertEquals(Duration.ofSeconds(10), timeLimiters.timeLimiter("abacatepay").timeLimiterConfig.timeoutDuration)
        assertEquals(Duration.ofSeconds(10), timeLimiters.timeLimiter("meta").timeLimiterConfig.timeoutDuration)
        assertEquals(Duration.ofSeconds(20), timeLimiters.timeLimiter("webmotors").timeLimiterConfig.timeoutDuration)

        listOf("abacatepay", "meta", "webmotors").forEach { name ->
            val config = circuitBreakers.circuitBreaker(name).circuitBreakerConfig
            assertEquals(50f, config.failureRateThreshold, name)
            assertEquals(5, config.minimumNumberOfCalls, name)
        }
    }

    @Test
    fun `4xx nao conta como falha do circuito e 5xx conta`() {
        val record = circuitBreakers.circuitBreaker("abacatepay").circuitBreakerConfig.recordExceptionPredicate
        assertTrue(record.test(WebClientResponseException.create(503, "x", HttpHeaders.EMPTY, ByteArray(0), null)))
        assertFalse(record.test(WebClientResponseException.create(400, "x", HttpHeaders.EMPTY, ByteArray(0), null)))
    }

    @Test
    fun `so webmotors tem retry configurado`() {
        val names = retries.allRetries.map { it.name }.toSet()
        assertEquals(setOf("webmotors"), names)
        assertEquals(3, retries.retry("webmotors").retryConfig.maxAttempts)
    }

    @Test
    fun `ExternalCallGuard sobe com os registries autoconfigurados`() {
        assertEquals("ok", guard.call("meta", idempotent = false) { Mono.just("ok") })
    }
}
