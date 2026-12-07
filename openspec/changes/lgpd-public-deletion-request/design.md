# Design

## Context

Hoje a exclusão de dados de titular existe em dois lugares, nenhum deles público:

- `LeadDeletionService` (`backend/.../crm/service/`): exclusão manual e **física, imediata, irreversível por design** (comentário explícito no código). `delete()` é chamado por um `MANAGER` no card do lead; `deleteBySubject()` é chamado pelo fluxo de solicitação de titular já existente — é exatamente o método que este canal público também vai chamar.
- `DataSubjectRequestService` + `PrivacyController` (`/api/v1/privacy/requests`, `@PreAuthorize("hasRole('MANAGER')")`): registro/execução/rejeição manual de solicitações, escopado por organização, com SLA de 15 dias (`PrivacyProperties.slaDays`) e campo `overdue` calculado on-read.

A entidade `DataSubjectRequest` já guarda `organizationId`, `type`, `status`, `subjectHash`/`subjectHint` (nunca o identificador em claro), `channel` (texto livre), `receivedAt`/`dueAt`/`completedAt`, `handledBy`. `SubjectHasher` normaliza telefone/e-mail e calcula o HMAC.

Já existe um mecanismo de OTP em produção: `TwoFactorService` (`iam/service/`) gera código de 6 dígitos, expira em 10 minutos, envia por e-mail (`JavaMailSender`, hoje MailHog em dev) e por "SMS" — que na prática é WhatsApp via `MetaApiClient.sendTemplate` com um número de sistema (`app.meta.phone-number-id`), não um gateway de SMS de verdade. `EmailService`/`MailHogEmailService` já são a porta mockável de e-mail usada em outro fluxo (aviso de cota de IA).

Nenhuma seção de FAQ ou Contato existe na landing hoje (`LandingPage.tsx` empilha `HeroSection`, `SocialProofBar`, `ProblemSolutionSection`, `FeaturesGrid`, `FeatureHighlight`, `IntegrationsSection`, `PricingSection`, `TestimonialsSection`, `CTASection`). O nav já tem um link `#contato` apontando para `CTASection` (que hoje só tem um `mailto:` de demonstração, não um formulário). Nenhum campo CPF existe em `Lead`.

Ver `proposal.md` para a motivação completa.

## Goals / Non-Goals

**Goals:**
- Canal público de solicitação de exclusão, verificado por OTP (e-mail ou WhatsApp), com execução automática, imediata e definitiva — sem quarentena, sem reversão.
- Reaproveitar ao máximo o que já existe (`DataSubjectRequest`, `SubjectHasher`, `LeadDeletionService.deleteBySubject`, `EmailService`, `MetaApiClient`) em vez de criar mecanismos paralelos.
- Supervisão exclusiva do `ASTRO_ADMIN`: histórico somente leitura, cross-tenant. `MANAGER` e `SELLER` sem acesso nem responsabilidade sobre este canal.

**Non-Goals:**
- Quarentena, soft-delete, reversão ou job de purge — a exclusão é direta no banco, igual ao fluxo manual já existente.
- Gateway de SMS real (carrier) — o canal "WhatsApp" reaproveita `MetaApiClient`, seguindo o precedente do `TwoFactorService`.
- E-mail transacional real (SES) — usa o mesmo `JavaMailSender`/MailHog de hoje; ativação de SES fica para a change `email-ses-prod`.
- Mascaramento de PII em resposta de API para SELLER/MANAGER/ASTRO_ADMIN — permanece como está.
- Suporte a CPF como identificador.
- Alterar o comportamento, assinatura ou testes de `LeadDeletionService` existente.

## Decisions

### 1. Canal "WhatsApp" reaproveita a integração já usada pelo `TwoFactorService`
**Decisão**: o código de verificação por WhatsApp usa o mesmo caminho que `TwoFactorService` já usa para 2FA — `MetaApiClient.sendTemplate` com o número de sistema da Astro. A UI rotula essa opção como "WhatsApp" (nunca "SMS"), já que é exatamente o que é.
**Alternativas consideradas**: integrar um gateway de SMS real (AWS SNS, Zenvia) — rejeitado por não haver conta/fornecedor contratado e por já existir um canal funcional equivalente, usado exatamente para o mesmo propósito (OTP), no mesmo sistema.

### 2. Novo serviço de OTP dedicado, não reutilização direta de `TwoFactorService`
**Decisão**: criar um novo serviço de verificação (ex.: `PublicDeletionOtpService`) em vez de chamar `TwoFactorService` diretamente, porque este último está acoplado a `User` (usuário autenticado da plataforma) — o titular de um lead não é um `User`. O novo serviço replica o padrão (código de 6 dígitos, expiração de 10 minutos, limite de tentativas) sobre a nova solicitação pública, não sobre `User`.
**Alternativas consideradas**: generalizar `TwoFactorService` para aceitar qualquer destinatário — rejeitado por acoplar dois domínios (autenticação de usuário interno vs. verificação de titular externo) com requisitos de segurança e auditoria diferentes.

### 3. Solicitação pública reaproveita `DataSubjectRequest` e executa via `LeadDeletionService.deleteBySubject` existente
**Decisão**: a solicitação criada pelo canal público é um `DataSubjectRequest` comum (`type = DELETION`), com `channel` identificando a origem (`"public-faq"` ou `"public-contact"`) e um campo novo `reason` (motivo, hoje inexistente na entidade). A verificação do OTP, em vez de esperar um `MANAGER` chamar `POST /{id}/execute`, dispara internamente a mesma chamada que esse endpoint já faz — `deletion.deleteBySubject(organizationId, subject, deletedBy = null, reason)` — sem nenhuma mudança em `LeadDeletionService`. `deletedBy = null` (ou um marcador de sistema) identifica no `lead_deletion_log` que foi o próprio titular, via canal público, quem dis parou a exclusão.
**Alternativas consideradas**: entidade totalmente separada para solicitações públicas — rejeitado, duplicaria SLA/status/auditoria sem necessidade; a diferença real está em quem cria (público vs. MANAGER) e no gatilho de execução (OTP vs. ação manual), não no mecanismo de exclusão em si, que já existe e já faz exatamente o que se precisa (DELETE físico e imediato).

### 4. Acesso cross-tenant restrito ao `ASTRO_ADMIN`, somente leitura
**Decisão**: o novo endpoint/aba administrativa cross-tenant só expõe solicitações com a marca de "canal público" (decisão 3) e é somente leitura — sem ação de reverter, já que a exclusão é definitiva. O `PrivacyController` existente (`/api/v1/privacy/requests`, escopado por organização, MANAGER-only) não muda — preserva a separação controladora/operadora já documentada no runbook para o fluxo manual. `SELLER` não tem acesso a nenhum dos dois caminhos, hoje ou depois desta change.
**Alternativas consideradas**: dar ao `MANAGER` da organização visibilidade sobre solicitações públicas da própria organização — descartado a pedido explícito do Ruy; a supervisão é exclusiva do `ASTRO_ADMIN`.

### 5. FAQ e Contato nascem como seções da landing existente, não como rotas novas
**Decisão**: `FAQSection` e `ContactSection` entram como novos componentes empilhados em `LandingPage.tsx`, no mesmo padrão de `FeaturesGrid`/`TestimonialsSection`/etc., com `id="faq"` e `id="contato"`. O link de nav "Contato" (`LandingNavbar`, hoje `#contato` → `CTASection`) passa a apontar para a nova `ContactSection`; `CTASection` perde o `id="contato"` (deixa de ser alvo de âncora, mantém seu CTA final de demonstração). Um novo link "FAQ" é adicionado ao nav apontando para `#faq`.
**Alternativas consideradas**: páginas separadas (`/faq`, `/contato`) — rejeitado pelo Ruy; a landing já é single-page e as novas seções seguem essa convenção.

### 6. Conteúdo do FAQ é redigido nesta change (não fica em aberto)
**Decisão**: perguntas e respostas do FAQ são escritas como parte da task de frontend, cobrindo dúvidas coerentes com o negócio (o que é o produto, marketplaces integrados, teste grátis, atendimento via WhatsApp, e a pergunta que leva ao formulário de remoção de dados). Rascunho:

1. **O que é o Astro LeadFlow?** CRM feito para concessionárias de veículos: centraliza leads de marketplaces e WhatsApp, organiza o funil de vendas em um Kanban e mostra a performance da equipe em um dashboard.
2. **Quais marketplaces o sistema integra?** Webmotors e Mercado Livre hoje; novos canais entram conforme a demanda dos clientes.
3. **Preciso de cartão de crédito para testar?** Não. O teste gratuito não pede cartão e o setup leva poucos minutos.
4. **Como funciona o atendimento automático via WhatsApp?** O sistema qualifica o lead automaticamente pelo WhatsApp assim que ele chega, e transfere para um vendedor da equipe no momento certo.
5. **Posso usar com mais de uma concessionária?** Cada organização tem seu próprio ambiente isolado; fale com o time comercial para o cenário de múltiplas lojas.
6. **Como solicito a remoção dos meus dados pessoais?** Explica o direito do titular (LGPD art. 18) e linka para o formulário de remoção de dados (mesmo formulário acessível pela seção de Contato).

## Risks / Trade-offs

- [O titular perde acesso ao e-mail/telefone cadastrado antes de concluir a verificação] → Sem código válido, a solicitação não avança; o titular pode tentar pelo canal manual da própria concessionária como alternativa (já existente).
- [Uso indevido/malicioso do formulário público para excluir dados de terceiros] → A etapa de OTP é a proteção central: só quem tem acesso ao e-mail/WhatsApp cadastrado consegue concluir. Rate limit no endpoint de criação (mesmo identificador/IP), reaproveitando `RateLimitFilter` já existente no projeto.
- [Exclusão sendo imediata e irreversível, um erro do titular ou um ataque bem-sucedido de OTP não tem como ser desfeito] → Aceito conscientemente pelo Ruy (simplicidade sobre rede de segurança); mitigado pela própria barreira de OTP, não por reversão.
- [Rotular o canal de verificação como "SMS" quando na verdade é WhatsApp confunde o titular] → UI usa o rótulo "WhatsApp" desde o início (refletido nas tasks de frontend).

## Migration Plan

1. Migration Flyway: `reason` e marcador de canal público (`"public-faq"`/`"public-contact"`) em `data_subject_requests`; tabela nova para o código de verificação (OTP) da solicitação pública. Nenhuma mudança em `leads` ou tabelas dependentes.
2. Backend: serviço de OTP dedicado, adapter de envio (e-mail via `EmailService`/MailHog existente; WhatsApp via `MetaApiClient` existente), endpoint público de intake (sem autenticação de usuário, com rate limit) que dispara `LeadDeletionService.deleteBySubject` após verificação, e-mail de confirmação, endpoint administrativo cross-tenant somente leitura (`ASTRO_ADMIN`).
3. Frontend: `FAQSection` e `ContactSection` na landing existente, link de nav atualizado, formulário de remoção compartilhado com etapa de OTP, nova aba administrativa com histórico (sem ação de reverter).
4. Sem rollback de dado especial além do padrão — a exclusão já é a mesma física e irreversível do fluxo manual existente; desligar a feature é só remover o endpoint público/seções da landing.
