## Why
O CI/CD esta pronto em standby (workflows, Dockerfile do frontend, compose de producao, README da AWS), mas nada rodou: faltam a conta AWS, a validacao dos workflows e o teste do perfil `prod`.

## What Changes
- Validar `docker build` do frontend e do backend.
- Rodar os workflows em um PR e corrigir o que falhar (inclusive o job e2e, hoje manual).
- Subir o backend com o perfil `prod` localmente para validar o fail-fast das variaveis.
- Com a conta AWS: Budget com alertas, OIDC, EC2, SSM Parameter Store; `DOMAIN` = IP publico da EC2, sem TLS/DNS; um unico ambiente (dev), sem staging separado.

## Impact
`.github/`, `infra/prod/`, `infra/aws/`, `backend/src/main/resources/application-prod.yml`. Orcamento de teste: US$ 100.

## Decisoes (2026-12-04)
- Dominio/DNS: nenhum registrado. Usa o truque ja suportado por `infra/aws/make-env-file.sh` (`<ip-com-hifens>.sslip.io`), que resolve pro IP elastico da EC2 e deixa o Caddy emitir TLS real via Let's Encrypt sem comprar dominio.
- Banco: Postgres no proprio Compose. `COMPOSE_PROFILES=local-db` ja vem fixo em `infra/prod/staging.params.template`; nao precisa de RDS. Backup via `infra/prod/backup-postgres.sh` para o S3.
- Ambientes: mesma conta AWS, um unico ambiente (continua nomeado `staging` nos scripts/README por nao ter sido renomeado, mas e o unico ambiente real) — sem producao separada, para otimizar tempo e custo.
