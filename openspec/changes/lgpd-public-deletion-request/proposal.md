# Proposal

## Why

Hoje a única forma de um titular pedir exclusão de dados é via e-mail/telefone/presencial direto com a concessionária, que registra manualmente a solicitação na aba Privacidade (`lgpd-data-subject-requests`, G1/G2). Isso exige que o titular saiba a quem recorrer dentro de cada loja e depende de um MANAGER disponível para agir. Falta um canal público e auto-atendido (formulário na página institucional) com confirmação de identidade do próprio titular antes da execução. Sem isso, a aderência ao art. 18 da LGPD fica dependente inteiramente do processo manual de cada concessionária.

## What Changes

- Novo formulário público de "remoção de dados" na landing institucional (já existente, single-page), acessível por dois pontos de entrada com o mesmo comportamento: uma seção de **FAQ** nova (com uma entrada linkando para o formulário) e uma seção de **Contato** nova (formulário genérico com seletor de assunto; selecionar "Remoção de dados" troca o corpo pelo formulário de remoção). Nenhuma das duas seções existe hoje — ambas entram como novas seções da landing (mesmo padrão de `HeroSection`/`FeaturesGrid`/etc.), não como rotas separadas.
- O formulário coleta: identificador do titular (telefone **ou** e-mail), a loja/organização de origem, data da solicitação e motivo (texto obrigatório). Não coleta CPF (Lead não tem esse campo e não vai ganhar).
- Novo endpoint público (sem autenticação de usuário da plataforma) para registrar a solicitação e disparar uma etapa de verificação por código (OTP) via e-mail ou WhatsApp. O backend decide quais canais oferecer com base no que está cadastrado no lead (só e-mail cadastrado → só oferece e-mail; os dois → deixa o titular escolher). O canal "WhatsApp" reaproveita a mesma integração Meta já usada no 2FA do produto.
- Validado o código, a exclusão é executada **automaticamente, direto no banco (DELETE físico, imediato, sem quarentena nem reversão)** — mesmo mecanismo de exclusão já usado pelo fluxo manual existente (`LeadDeletionService.deleteBySubject`), só que disparado pelo próprio titular em vez de um `MANAGER`.
- Toda solicitação concluída (com sucesso) gera e-mail de confirmação ao titular.
- Nova aba no painel administrativo, **restrita a `ASTRO_ADMIN`**, com o histórico (somente leitura, sem ação de reverter) de todas as solicitações desse canal público, de todas as organizações. `SELLER` não tem nenhum acesso ou responsabilidade sobre este fluxo (já é o caso hoje, continua assim); `MANAGER` também não participa deste canal específico (só do fluxo manual já existente, que não muda).
- Canal de e-mail usado para os códigos e confirmações é construído atrás de uma porta mockável (mesmo padrão já usado para Abacate Pay/chatbot): funciona fim-a-fim em dev/teste sem depender de conta real de SES, que ainda não existe em produção. O canal WhatsApp já existe e é usado diretamente (sem necessidade de mock — mesma integração do 2FA).
- Mascaramento de PII em resposta de API (telefone/e-mail completos para SELLER/MANAGER/ASTRO_ADMIN) fica **fora de escopo** desta change — permanece como está hoje.

## Capabilities

### New Capabilities
- `privacy-public-deletion-request`: canal público e auto-atendido de solicitação de exclusão de dados do titular (formulário na landing, verificação por OTP via e-mail/WhatsApp, execução automática e imediata reaproveitando a exclusão já existente, painel administrativo cross-tenant de acompanhamento restrito ao ASTRO_ADMIN).

### Modified Capabilities
(nenhuma — o fluxo manual MANAGER-only existente não muda de comportamento; RBAC geral não muda, só o novo endpoint público e a nova aba administrativa pertencem à capability acima)

## Impact

- Backend: novo endpoint público de intake e verificação (`shared/modules/privacy`), serviço de OTP dedicado (e-mail mockável + WhatsApp via `MetaApiClient` já existente), reaproveitamento direto de `LeadDeletionService.deleteBySubject` para a execução, e novo endpoint cross-tenant restrito a `ASTRO_ADMIN` para o histórico.
- Banco: nova migration Flyway só para os novos dados de OTP/solicitação pública (reaproveitando `data_subject_requests` com campos novos como `reason` e canal de origem). Nenhuma mudança de schema em `leads` ou tabelas dependentes — a exclusão continua sendo a mesma física já existente.
- Frontend: duas novas seções na landing institucional existente (`FAQSection`, `ContactSection`), o formulário de remoção de dados compartilhado entre as duas, e nova aba no painel ASTRO_ADMIN com histórico (sem reversão).
- E-mail: nenhuma integração real agora — interface mockável, ativação de SES fica para a change futura `email-ses-prod`. WhatsApp já é real (mesma integração do 2FA).
