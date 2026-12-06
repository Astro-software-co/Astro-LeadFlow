package com.astro.leadflow.shared.modules.integrations.webmotors.infra

import com.astro.leadflow.shared.resilience.TransientExternalFailure

/** O client da Webmotors converte o status HTTP em [WebmotorsApiException]; só 5xx é transitório. */
class WebmotorsTransientFailure : TransientExternalFailure() {
    override fun test(error: Throwable): Boolean =
        if (error is WebmotorsApiException) (error.httpStatus ?: 0) >= 500 else super.test(error)
}
