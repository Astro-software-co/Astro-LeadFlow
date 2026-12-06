package com.astro.leadflow.shared.modules.saas.infra

import com.astro.leadflow.shared.exception.ExternalServiceException
import com.astro.leadflow.shared.resilience.testGuard
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpStatus
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.ExchangeFunction
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import java.time.Duration

/** T4.1/T4.4: timeout, circuit breaker e nenhuma repetição de escrita na Abacate Pay. */
class AbacatePayClientTest {

    private var networkCalls = 0
    private val checkout = AbacateCreateSubscriptionCheckoutRequest(items = listOf(AbacateCheckoutItem("prod-1", 1)))

    private fun client(timeout: Duration = Duration.ofSeconds(5), response: () -> Mono<ClientResponse>) =
        AbacatePayClient(
            "https://abacate.test",
            "key",
            WebClient.builder().exchangeFunction(ExchangeFunction { networkCalls++; response() }),
            testGuard(timeout = timeout, failuresToOpen = 4),
        )

    private fun status(code: HttpStatus) = Mono.just(ClientResponse.create(code).build())

    @Test
    fun `chamada que excede o timeout falha de forma explicita`() {
        val c = client(timeout = Duration.ofMillis(100)) { Mono.never() }

        val started = System.nanoTime()
        val e = assertThrows<ExternalServiceException> { c.cancelSubscription("sub-1") }

        assertTrue(Duration.ofNanos(System.nanoTime() - started) < Duration.ofSeconds(2))
        assertTrue(e.message!!.contains("AbacatePay"))
    }

    @Test
    fun `falhas seguidas abrem o circuito e a proxima chamada nao vai a rede`() {
        val c = client { status(HttpStatus.SERVICE_UNAVAILABLE) }
        repeat(4) { assertThrows<ExternalServiceException> { c.cancelSubscription("sub-1") } }

        assertThrows<ExternalServiceException> { c.cancelSubscription("sub-1") }

        assertEquals(4, networkCalls)
    }

    @Test
    fun `checkout com falha transitoria nao e reenviado`() {
        val c = client { status(HttpStatus.BAD_GATEWAY) }

        assertThrows<ExternalServiceException> { c.createSubscriptionCheckout(checkout) }

        assertEquals(1, networkCalls)
    }

    @Test
    fun `checkout com timeout nao e reenviado`() {
        val c = client(timeout = Duration.ofMillis(50)) { Mono.never() }

        assertThrows<ExternalServiceException> { c.createSubscriptionCheckout(checkout) }

        assertEquals(1, networkCalls)
    }
}
