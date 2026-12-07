# Tasks

## 1. Banco de dados

- [ ] 1.1 Migration Flyway (`V10__...`): adiciona `reason` (texto) e um marcador de canal público (texto/enum nullable, ex.: `"public-faq"`/`"public-contact"`) em `data_subject_requests`. Nenhuma mudança em `leads` ou tabelas dependentes. Verificar rodando a suíte de migrations/testes de contexto contra Postgres limpo sem erro.
- [ ] 1.2 Nova tabela para o código de verificação (OTP) da solicitação pública (código hasheado, canal escolhido, expiração, tentativas), vinculada por `data_subject_requests.id`, não acoplada a `User`. Verificar com teste de repositório salvando e lendo um registro.

## 2. Verificação por OTP (e-mail / WhatsApp)

- [ ] 2.1 Serviço dedicado de OTP para a solicitação pública (código de 6 dígitos, expiração de 10 minutos, limite de tentativas), separado de `TwoFactorService` (acoplado a `User`). Teste: código correto dentro da validade aprova; código incorreto ou expirado rejeita; limite de tentativas excedido bloqueia novas tentativas da mesma solicitação.
- [ ] 2.2 Método que determina os canais disponíveis para um identificador (e-mail cadastrado no lead / telefone cadastrado no lead) e retorna as opções oferecidas ao titular, rotuladas como "e-mail" e "WhatsApp". Teste: só e-mail cadastrado oferece só e-mail; e-mail e telefone cadastrados oferecem os dois; nenhum dos dois retorna erro claro (sem lead encontrado).
- [ ] 2.3 Envio do código por e-mail reaproveitando `EmailService`/`MailHogEmailService` (novo método na interface, ex. `sendPublicDeletionOtp`), com template dedicado. Teste: e-mail chega no MailHog em ambiente de teste com o código correto.
- [ ] 2.4 Envio do código por WhatsApp reaproveitando `MetaApiClient.sendTemplate` com o número de sistema (mesmo padrão de `TwoFactorService`), com template dedicado (ex. `public_deletion_otp`). Teste: chamada ao `MetaApiClient` é feita com o template e o telefone corretos (mock/stub do cliente).

## 3. Endpoint público de intake e execução automática

- [ ] 3.1 Endpoint público (sem autenticação de usuário da plataforma) para criar a solicitação: identificador (telefone ou e-mail), organização/loja de origem, motivo. Cria um `DataSubjectRequest` (`type=DELETION`, `channel="public-faq"` ou `"public-contact"`, `reason` preenchido). Teste: envio sem motivo é rejeitado; envio válido cria a solicitação e dispara a etapa de seleção de canal (task 2.2).
- [ ] 3.2 Rate limiting no endpoint de criação por identificador/IP (reaproveitar `RateLimitFilter` já existente no projeto). Teste: exceder o limite retorna 429 (ou equivalente) sem criar nova solicitação.
- [ ] 3.3 Endpoint de verificação do código que, ao validar, chama diretamente `LeadDeletionService.deleteBySubject` (sem alterar esse serviço) e marca a solicitação como `COMPLETED` com `completedAt`. Teste: código correto exclui fisicamente o(s) lead(s) do identificador, de forma imediata; código incorreto não altera nenhum dado.
- [ ] 3.4 E-mail de confirmação ao titular após a execução, informando que a exclusão foi definitiva. Teste: e-mail é enviado após a execução com sucesso.

## 4. Painel administrativo cross-tenant (ASTRO_ADMIN, somente leitura)

- [ ] 4.1 Endpoint `GET` cross-tenant (`@PreAuthorize("hasRole('ASTRO_ADMIN')")`) listando apenas solicitações com canal público (`channel` em `"public-faq"`/`"public-contact"`), de todas as organizações, com status e datas. Teste: `MANAGER`/`SELLER` recebem 403; `ASTRO_ADMIN` recebe solicitações de mais de uma organização.

## 5. Frontend: seções FAQ e Contato na landing existente

- [ ] 5.1 `FAQSection` (novo componente, empilhado em `LandingPage.tsx` como as demais seções, `id="faq"`), com as 6 perguntas/respostas do design.md (incluindo a de remoção de dados, linkando para o formulário). Adicionar link "FAQ" ao `LandingNavbar`. Teste: renderiza em 375/768/1024/1440; o link de remoção navega até o formulário.
- [ ] 5.2 `ContactSection` (novo componente, `id="contato"`) com formulário genérico de contato e seletor de assunto incluindo "Remoção de dados". Ao selecionar esse assunto, troca o corpo do formulário pelo formulário de remoção (task 6.1). Atualizar `LandingNavbar` para o link "Contato" apontar para esta seção (em vez de `CTASection`) e remover o `id="contato"` de `CTASection`. Teste: selecionar o assunto troca o formulário exibido; outros assuntos mantêm o formulário de contato padrão; `CTASection` continua funcionando sem o id duplicado.

## 6. Frontend: formulário de remoção de dados e verificação

- [ ] 6.1 Componente de formulário compartilhado entre `FAQSection` e `ContactSection`: identificador (telefone ou e-mail), seleção da loja/organização de origem, motivo. Validação client-side com Zod. Teste: envio sem motivo mostra erro; envio válido avança para a etapa de verificação.
- [ ] 6.2 Etapa de verificação: exibe as opções de canal retornadas pelo backend (task 2.2), rotulando a opção não-e-mail como "WhatsApp"; campo de código com reenvio. Teste: só e-mail disponível não mostra opção de WhatsApp; código incorreto mostra erro sem avançar; código correto mostra confirmação de exclusão definitiva.
- [ ] 6.3 Responsividade 375/768/1024/1440 e estados de carregamento/erro de rede do fluxo completo (formulário → escolha de canal → código → confirmação).

## 7. Frontend: aba administrativa (ASTRO_ADMIN)

- [ ] 7.1 Nova aba no painel ASTRO_ADMIN com a listagem cross-tenant somente leitura (task 4.1): organização, identificador mascarado, data, status. Teste: `SELLER`/`MANAGER` não veem a aba (RoleGate); `ASTRO_ADMIN` vê e lista mais de uma organização.

## 8. Documentação

- [ ] 8.1 Atualizar `docs/RUNBOOK-PRIVACIDADE.md` com o novo canal público (diferenciando do fluxo manual existente: execução automática e imediata, sem revisão nem reversão) e `openspec/STATUS.md` com o estado da capability. Verificar que o runbook descreve claramente que o canal "WhatsApp" é a via real para o segundo fator (não um SMS de verdade).

## Workflow follow-up

- Arquivar a change (`/openspec-archive-change`) depois que os testes desta lista passarem e o Ruy revisar o fluxo ponta a ponta.
- Ativar SES/produção de e-mail (`email-ses-prod`) fica fora desta change, como item separado.
