package com.astro.leadflow.shared.resilience

import org.springframework.web.reactive.function.client.WebClientRequestException
import org.springframework.web.reactive.function.client.WebClientResponseException
import java.util.concurrent.TimeoutException
import java.util.function.Predicate

/**
 * Decide o que é falha do terceiro (conta para o circuit breaker e permite retry): timeout, erro de
 * rede e HTTP 5xx. Um 4xx é recusa legítima ou bug nosso e não pode abrir o circuito da integração.
 * Referenciada por nome em `resilience4j.*` no application.yaml; cada integração pode estender.
 */
open class TransientExternalFailure : Predicate<Throwable> {
    override fun test(error: Throwable): Boolean = when (error) {
        is TimeoutException, is WebClientRequestException -> true
        is WebClientResponseException -> error.statusCode.is5xxServerError
        else -> false
    }
}
