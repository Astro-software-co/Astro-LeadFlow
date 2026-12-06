package com.astro.leadflow.shared.modules.iam.service

import com.astro.leadflow.shared.exception.ExternalServiceException
import com.astro.leadflow.shared.modules.communication.meta.MetaApiClient
import com.astro.leadflow.shared.modules.iam.domain.User
import com.astro.leadflow.shared.modules.iam.domain.UserRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.mail.javamail.JavaMailSender

/** O 2FA por WhatsApp sai pela porta [MetaApiClient] (mock ou real conforme `meta.api.mode`). */
class TwoFactorServiceTest {

    private val repo = mockk<UserRepository> { every { save(any()) } answers { firstArg() } }
    private val mail = mockk<JavaMailSender>(relaxed = true)
    private val meta = mockk<MetaApiClient>()

    private fun user() = User(name = "U", email = "u@test.local", passwordHash = "x", phoneNumber = "+5511999990000")
        .apply { twoFactorEmailEnabled = false; twoFactorSmsEnabled = true }

    @Test
    fun `envia o template two_factor_code pela porta Meta`() {
        every { meta.sendTemplate(any(), any(), any(), any(), any(), any()) } returns "wamid-1"

        TwoFactorService(repo, mail, meta, "phone-id", "token").sendCode(user())

        verify(exactly = 1) {
            meta.sendTemplate("phone-id", "token", "5511999990000", "two_factor_code", "pt_BR", any())
        }
    }

    @Test
    fun `falha da Meta nao derruba o envio do codigo`() {
        every { meta.sendTemplate(any(), any(), any(), any(), any(), any()) } throws
            ExternalServiceException("Meta/WhatsApp", "fora do ar")

        TwoFactorService(repo, mail, meta, "phone-id", "token").sendCode(user())

        verify(exactly = 1) { repo.save(any()) }
    }

    @Test
    fun `sem credenciais de sistema nao chama a Meta`() {
        TwoFactorService(repo, mail, meta, "", "").sendCode(user())

        verify(exactly = 0) { meta.sendTemplate(any(), any(), any(), any(), any(), any()) }
    }
}
