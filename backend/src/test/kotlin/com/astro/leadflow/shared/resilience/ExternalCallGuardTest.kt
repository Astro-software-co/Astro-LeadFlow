package com.astro.leadflow.shared.resilience

import io.github.resilience4j.circuitbreaker.CallNotPermittedException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpHeaders
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.core.publisher.Mono
import java.time.Duration
import java.util.concurrent.TimeoutException

class ExternalCallGuardTest {

    private var calls = 0
    private fun failing(status: Int): () -> Mono<String> = {
        Mono.fromCallable<String> { calls++; throw WebClientResponseException.create(status, "x", HttpHeaders.EMPTY, ByteArray(0), null) }
    }

    @Test
    fun `timeout falha com TimeoutException`() {
        val guard = testGuard(timeout = Duration.ofMillis(50))
        assertThrows<TimeoutException> { guard.call("x", idempotent = false) { Mono.never<String>() } }
    }

    @Test
    fun `leitura e repetida em falha transitoria e escrita nao`() {
        val guard = testGuard(failuresToOpen = 100)

        assertThrows<WebClientResponseException> { guard.call("x", idempotent = true, failing(503)) }
        assertEquals(3, calls)

        calls = 0
        assertThrows<WebClientResponseException> { guard.call("x", idempotent = false, failing(503)) }
        assertEquals(1, calls)
    }

    @Test
    fun `4xx nao e repetido nem abre o circuito`() {
        val guard = testGuard(failuresToOpen = 2)

        repeat(5) { assertThrows<WebClientResponseException> { guard.call("x", idempotent = true, failing(400)) } }

        assertEquals(5, calls)
    }

    @Test
    fun `circuito aberto falha sem chamar a rede`() {
        val guard = testGuard(failuresToOpen = 2)
        repeat(2) { assertThrows<WebClientResponseException> { guard.call("x", idempotent = false, failing(503)) } }

        assertThrows<CallNotPermittedException> { guard.call("x", idempotent = true, failing(503)) }

        assertEquals(2, calls)
    }
}
