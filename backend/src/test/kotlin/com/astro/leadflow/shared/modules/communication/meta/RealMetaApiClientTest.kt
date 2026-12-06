package com.astro.leadflow.shared.modules.communication.meta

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

/** T4.2/T4.4: timeout, circuit breaker e nenhum reenvio automático de mensagem pela Meta. */
class RealMetaApiClientTest {

    private var networkCalls = 0

    private fun client(timeout: Duration = Duration.ofSeconds(5), response: () -> Mono<ClientResponse>) =
        RealMetaApiClient(
            "https://graph.test",
            WebClient.builder().exchangeFunction(ExchangeFunction { networkCalls++; response() }),
            testGuard(timeout = timeout, failuresToOpen = 4),
        )

    private fun status(code: HttpStatus) = Mono.just(ClientResponse.create(code).build())
    private fun MetaApiClient.send() = sendText("phone-id", "token", "5511999990000", "oi")
    private fun MetaApiClient.sendTemplate() = sendTemplate("phone-id", "token", "5511999990000", "two_factor_code")

    @Test
    fun `chamada que excede o timeout falha de forma explicita`() {
        val c = client(timeout = Duration.ofMillis(100)) { Mono.never() }

        val started = System.nanoTime()
        assertThrows<ExternalServiceException> { c.send() }

        assertTrue(Duration.ofNanos(System.nanoTime() - started) < Duration.ofSeconds(2))
    }

    @Test
    fun `falhas seguidas abrem o circuito e a proxima chamada nao vai a rede`() {
        val c = client { status(HttpStatus.SERVICE_UNAVAILABLE) }
        repeat(4) { assertThrows<ExternalServiceException> { c.send() } }

        assertThrows<ExternalServiceException> { c.send() }

        assertEquals(4, networkCalls)
    }

    @Test
    fun `template com falha transitoria nao e reenviado`() {
        val c = client { status(HttpStatus.INTERNAL_SERVER_ERROR) }

        assertThrows<ExternalServiceException> { c.sendTemplate() }

        assertEquals(1, networkCalls)
    }

    @Test
    fun `envio de sucesso devolve o messageId`() {
        val c = client {
            Mono.just(
                ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json")
                    .body("""{"messages":[{"id":"wamid-1"}]}""").build()
            )
        }

        assertEquals("wamid-1", c.send())
    }
}
