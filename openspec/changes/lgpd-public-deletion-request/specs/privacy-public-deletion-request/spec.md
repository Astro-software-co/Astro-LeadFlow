# Spec Delta

## Purpose

Canal público, auto-atendido e verificado de solicitação de exclusão de dados do titular (LGPD art. 18), acessível a partir da landing institucional, sem depender de um atendente da concessionária estar disponível.

## ADDED Requirements

### Requirement: Pontos de entrada públicos do formulário
O sistema SHALL oferecer o formulário de remoção de dados a partir de dois pontos de entrada na landing institucional — um link dedicado na seção de FAQ e o assunto "Remoção de dados" na seção de Contato — ambos abrindo o mesmo formulário com o mesmo comportamento.

#### Scenario: Acesso pelo FAQ
- **WHEN** o visitante clica no link de remoção de dados na seção de FAQ
- **THEN** o formulário de remoção de dados é exibido

#### Scenario: Acesso pelo Contato
- **WHEN** o visitante seleciona o assunto "Remoção de dados" na seção de Contato
- **THEN** o mesmo formulário de remoção de dados é exibido em vez do formulário genérico de contato

### Requirement: Dados coletados na solicitação pública
O formulário público SHALL coletar um identificador do titular (telefone **ou** e-mail), a loja/organização de origem, a data da solicitação e um motivo em texto, todos obrigatórios exceto quando o motivo não se aplicar ao tipo de solicitação. O formulário SHALL NOT coletar CPF.

#### Scenario: Envio sem motivo
- **WHEN** o titular envia o formulário sem preencher o motivo
- **THEN** o sistema rejeita o envio e pede o preenchimento do motivo

### Requirement: Seleção do canal de verificação conforme cadastro do titular
Após o envio do formulário, o sistema SHALL determinar quais canais de verificação (e-mail, WhatsApp) estão disponíveis checando o que está cadastrado para o identificador informado, e SHALL oferecer ao titular a escolha apenas entre os canais disponíveis.

#### Scenario: Só um canal cadastrado
- **WHEN** o titular informa um identificador que tem apenas e-mail cadastrado (sem telefone válido para WhatsApp)
- **THEN** o sistema oferece a verificação apenas por e-mail, sem exibir a opção de WhatsApp

#### Scenario: Os dois canais cadastrados
- **WHEN** o titular informa um identificador com e-mail e telefone cadastrados
- **THEN** o sistema permite ao titular escolher entre e-mail e WhatsApp para receber o código de verificação

### Requirement: Verificação por código antes da execução
O sistema SHALL exigir um código de verificação (OTP) enviado ao canal escolhido antes de processar a solicitação, e SHALL rejeitar a execução se o código informado não corresponder ao gerado para aquela solicitação ou estiver expirado.

#### Scenario: Código correto
- **WHEN** o titular informa o código de verificação correto e dentro da validade
- **THEN** a solicitação avança para execução automática

#### Scenario: Código incorreto ou expirado
- **WHEN** o titular informa um código inválido ou expirado
- **THEN** o sistema rejeita a verificação e a solicitação não é executada

### Requirement: Execução automática, imediata e direta no banco
Uma vez verificado o código, o sistema SHALL executar a exclusão automaticamente — sem exigir ação de um `MANAGER` ou `ASTRO_ADMIN` — como uma remoção física e imediata dos dados (mesmo mecanismo de exclusão já usado pelo fluxo manual existente), sem quarentena e sem possibilidade de reversão.

#### Scenario: Execução disparada pelo próprio titular
- **WHEN** a verificação por código é concluída com sucesso
- **THEN** a exclusão dos dados do titular é iniciada automaticamente e de forma definitiva, sem esperar aprovação humana e sem opção de desfazer

### Requirement: Confirmação por e-mail ao titular
Ao concluir a execução de uma solicitação pública com sucesso, o sistema SHALL enviar ao titular um e-mail de confirmação informando que a exclusão foi realizada de forma definitiva.

#### Scenario: Execução concluída
- **WHEN** a exclusão automática termina com sucesso
- **THEN** o titular recebe um e-mail de confirmação da exclusão definitiva

### Requirement: Painel administrativo cross-tenant restrito ao ASTRO_ADMIN
O sistema SHALL disponibilizar, somente ao `ASTRO_ADMIN`, uma visão de histórico (somente leitura) de todas as solicitações recebidas pelo canal público, de todas as organizações, incluindo status e datas. Papéis `MANAGER` e `SELLER` SHALL NOT acessar essa visão nem ter qualquer responsabilidade sobre este canal.

#### Scenario: Acesso negado para MANAGER
- **WHEN** um usuário com papel `MANAGER` tenta acessar o histórico de solicitações públicas
- **THEN** o acesso é negado

#### Scenario: Acesso negado para SELLER
- **WHEN** um usuário com papel `SELLER` tenta acessar o histórico de solicitações públicas
- **THEN** o acesso é negado

#### Scenario: ASTRO_ADMIN vê solicitações de qualquer organização
- **WHEN** um `ASTRO_ADMIN` abre o histórico de solicitações públicas
- **THEN** ele vê solicitações de todas as organizações, não apenas de uma
