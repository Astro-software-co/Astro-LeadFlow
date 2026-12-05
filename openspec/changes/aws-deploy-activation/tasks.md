## 1. Validacao local
- [x] 1.1 `docker build` do frontend e do backend (2026-12-04, build local OK nas duas imagens)
- [ ] 1.2 Subir o backend com `SPRING_PROFILES_ACTIVE=prod` e variaveis de teste
- [ ] 1.3 Rodar `ci.yml` e `security.yml` em um PR

## 2. Conta AWS (Ruy)
- [x] 2.1 Conta criada (`331001678631`, conta-membro de Organization gerenciada em `676703881534`), Budget `leadflow-staging-monthly` US$ 100/mes com alertas 50/80/100
- [x] 2.2 Provedor OIDC do GitHub, roles `leadflow-staging-gha-ecr`/`-gha-deploy`/`-instance`, EC2 `i-0b779ff7fe3691718` (t3.medium, Elastic IP `3.229.247.199`) com SSM Online, ECR (2 repos, lifecycle 20 imagens), S3 `leadflow-staging-331001678631` (lifecycle 60d backups / 30d artifacts), parametro `/leadflow/staging/ENV_FILE` no Parameter Store, variaveis do GitHub (repo + environment `staging`)

## 3. Staging
- [ ] 3.1 Deploy manual via `deploy.yml` em modo mock
- [ ] 3.2 Smoke test (login, lead, checkout com erro claro sem chave)

## 4. Pendencias remanescentes
- [ ] 4.1 Branch ruleset da `master`: falta marcar "Require status checks to pass" (CI, Security) — os checks so aparecem na lista depois do primeiro PR rodar contra a `master`. Voltar nisso apos o primeiro PR.
