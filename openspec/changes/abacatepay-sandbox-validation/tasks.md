## 1. Conta e chave
- [ ] 1.1 Criar conta e chave sandbox; definir `ABACATEPAY_API_KEY` e `ABACATEPAY_WEBHOOK_SECRET`

## 2. Produtos
- [ ] 2.1 Cadastrar os 9 produtos ou deixar o primeiro checkout criar
- [ ] 2.2 Conferir preco em centavos e ciclo de cada produto

## 3. Ponta a ponta
- [ ] 3.1 Checkout, pagamento de teste e webhook aplicando o plano
- [ ] 3.2 Simular `payment_failed` e `cancelled`

## 4. Interface
- [ ] 4.1 Conferir overflow vertical da barra de abas em notebook

## 5. Gaps de webhook encontrados por auditoria contra a doc oficial (2026-12-06)
Verificado em `docs.abacatepay.com/pages/webhooks` (lista completa de 20 eventos reais). `AbacatePaySubscriptionService.handleWebhook` só trata 4 dos 6 eventos de assinatura.
- [ ] 5.1 Tratar `subscription.trial_started`: a doc diz que `subscription.completed` NÃO dispara quando há trial — sem isso, assinatura com trial nunca vira `ACTIVE`. Teste: evento de trial ativa a assinatura localmente.
- [ ] 5.2 Tratar `subscription.plan_changed` (chega em duas fases: `status="PENDING"` na solicitação, de novo quando aplicado) ou documentar explicitamente por que a troca de plano só é aceita pelo fluxo próprio do LeadFlow (`PATCH /saas/subscription/plan/{id}`) e esse evento pode ser ignorado com segurança.
- [ ] 5.3 **Bug**: `handleCancelledSubscriptionEvent` ignora o campo `cancelPolicy` (`NOW` vs `NEXT_CYCLE`) do payload. Com `NEXT_CYCLE` o cliente já pagou o ciclo e deveria manter acesso até `renewsAt`; hoje o código corta o acesso na hora sempre. Adicionar `cancelPolicy`/`cancelledDueTo` ao `AbacatePayWebhookSubscription` e só zerar `renewsAt`/cortar acesso imediatamente quando `cancelPolicy == "NOW"`. Teste: cancelamento `NEXT_CYCLE` mantém `status`/acesso até a data de renovação; `NOW` corta na hora.

## 6. Configuração antes do primeiro deploy
- [ ] 6.1 Confirmar no painel da Abacate Pay que o default de `ABACATEPAY_WEBHOOK_PUBLIC_KEY` no `application.yaml` é a chave pública publicada por eles para o HMAC do webhook, e não um segredo da conta. Se for segredo, remover o default e exigir a variável de ambiente (auditoria AP-02 no `openspec/STATUS.md`).
