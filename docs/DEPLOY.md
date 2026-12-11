# DEPLOY: the API on Azure, the dashboard on Vercel, the apps on production

**Status:** prepared in task 31 (7 Dec), **not run**. Every command below is for a person with the logins
(Azure for Students, Vercel, Supabase, the domain). Nothing here was run by an agent.
Hosting decision: `docs/DECISIONS.md` (API on Azure App Service, Central India; Postgres on Supabase, Mumbai; web on
Vercel) and `docs/ARCHITECTURE.md` §12 (B1 Linux, Always On, WebSockets on, one instance, ADR-010).

Placeholders: `<app>` is the App Service name (it becomes `https://<app>.azurewebsites.net`), `<acr>` the container
registry name, `<tag>` the image tag (use the short git commit).

## 0. Before you start
- `az` (Azure CLI) and `vercel` installed and signed in on your machine: `az login`, `vercel login`.
- `backend/.env` on your machine has the **Supabase session pooler** URL (see `backend/.env.example`).
- Main is green in CI. The `image` job in `.github/workflows/backend.yml` has built this Dockerfile, migrated an empty
  Postgres with it and answered `/v1/readyz`.

## 1. Database: apply the pending migrations to Supabase (shared; do this once, by hand)
The shared database (project `jyudogpfxynfzfxnwflk`) is behind main: migrations **0006 to 0010** are not applied.
Apply them before the new API starts, or it will fail on missing columns.

```bash
cd backend
uv run alembic current            # expect 0005 (or whatever the database is at); read it before going on
uv run alembic upgrade head       # 0006 … 0010
uv run alembic current            # expect 0010 (head)
```
Then load the demo route (synthetic). **First time only, into a database with no real tenant:** the seed refuses
unless `DEMO_MODE=true` is set for the run, refuses any database whose demo distributor is not marked synthetic, and
refuses a first seed where a real (non-synthetic) distributor exists. Nothing is deleted when it refuses.
```bash
DEMO_MODE=true uv run python -m app.seed.load --today 2026-12-27
```
Every later reset goes through the API with `scripts/demo-reset.sh` (step 5): it takes the route locks, and the
server must have `DEMO_MODE=true` **and** `DEMO_RESET_ENABLED=true`. `scripts/demo-reset.sh --db` refuses Supabase.

## 2. API: Azure App Service (Linux container, Central India)
```bash
RG=stockbridge-rg
az group create -n $RG -l centralindia
az acr create -g $RG -n <acr> --sku Basic
# Build from a clean export of one commit (tracked files only: no .env, no service-account JSON can ride along),
# in Azure (no Docker needed on the laptop). <tag> = that commit's short hash.
SRC=$(mktemp -d)
git archive <tag> backend | tar -x -C "$SRC"
az acr build -r <acr> -t stockbridge-api:<tag> "$SRC/backend"
az appservice plan create -g $RG -n stockbridge-plan -l centralindia --is-linux --sku B1
az webapp create -g $RG -p stockbridge-plan -n <app> \
  --container-image-name <acr>.azurecr.io/stockbridge-api:<tag>
```
Let the app pull from the registry with its own identity (no registry passwords):
```bash
PRINCIPAL=$(az webapp identity assign -g $RG -n <app> --query principalId -o tsv)
ACR_ID=$(az acr show -n <acr> --query id -o tsv)
az role assignment create --assignee $PRINCIPAL --role AcrPull --scope $ACR_ID
az resource update -g $RG --namespace Microsoft.Web --resource-type config -n web \
  --parent sites/<app> --set properties.acrUseManagedIdentityCreds=true
```
Warm, one instance, sockets on, health check:
```bash
az webapp config set -g $RG -n <app> --always-on true --web-sockets-enabled true --http20-enabled true \
  --min-tls-version 1.2 --generic-configurations '{"healthCheckPath": "/v1/healthz"}'
az webapp update -g $RG -n <app> --https-only true --client-affinity-enabled false
```
`/v1/healthz` is the liveness check (200 while the process runs, so a short Supabase blip doesn't restart it).
`/v1/readyz` is 503 when the database can't be reached: use it before a demo (step 5).
Keep **one** instance: route locks, the event hub and the agent worker live in the process (ADR-010).

### App settings (environment variables)
Set each with `az webapp config appsettings set -g $RG -n <app> --settings NAME=value` (type secrets in your own
shell; never paste them into a chat, an issue or a commit).

| Name | Value | Notes |
|---|---|---|
| `WEBSITES_PORT` | `8000` | the container listens on `$PORT` (8000) |
| `DATABASE_URL` | Supabase session pooler URL | port 5432, not the transaction pooler |
| `JWT_SECRET` | 48 random characters | `python3 -c "import secrets; print(secrets.token_urlsafe(48))"` |
| `DEMO_MODE` | `true` for the demo server | turns on the Simulated OTP and `/v1/demo/reset` |
| `DEMO_RESET_ENABLED` | `true` only on the demo server | the second switch for `/v1/demo/reset`; default off |
| `DEMO_OTP` | your own 6 digits | anyone with a seeded phone number and this code can sign in |
| `NVIDIA_API_KEY` | NIM key | empty = the rule parser (labelled in the trace) |
| `STOCKBRIDGE_MODEL` | as in `backend/.env.example` | |
| `SARVAM_API_KEY` | Sarvam key | empty = the phone's own recogniser |
| `LYZR_API_KEY`, `LYZR_AGENT_ID` | when the credits arrive | empty = NIM, then a template |
| `FCM_CREDENTIALS_FILE` | `/home/secrets/firebase-adminsdk.json` | only with push; see below |
| `WEBSITES_ENABLE_APP_SERVICE_STORAGE` | `true` | only with push: mounts `/home` |

Push (optional; the demo works without it, ADR-009): upload the Firebase service-account JSON to `/home/secrets/`
with the Kudu file manager (`https://<app>.scm.azurewebsites.net/newui`). Never put it in the image or the repo.

Restart and check:
```bash
az webapp restart -g $RG -n <app>
curl -fsS https://<app>.azurewebsites.net/v1/readyz      # {"status":"ok","database":true}
az webapp log tail -g $RG -n <app>                       # if it doesn't answer
```

## 3. Dashboard: Vercel
Project root is `web/` (framework Next.js; `web/vercel.json` pins functions to Mumbai, `bom1`).
```bash
cd web
vercel link                                  # pick or create the project; root directory web/
vercel env add BACKEND_URL production        # https://<app>.azurewebsites.net
vercel env add NEXT_PUBLIC_WS_URL production # wss://<app>.azurewebsites.net
vercel env add NEXT_PUBLIC_SITE_URL production   # https://<the .tech domain>, once it exists
vercel --prod
vercel domains add <the .tech domain>        # then set the DNS records Vercel prints, at the registrar
```
REST goes through the Next rewrite (`/api/v1/*` to `BACKEND_URL`), so the API needs no CORS. The live socket goes
straight to `NEXT_PUBLIC_WS_URL`. Both are read at **build** time: after changing one, deploy again. If the socket can't
open, the dashboard falls back to the event stream through the rewrite after about 15 s.

**The demo code:** the sign-in page prints "code 123456" (`login.demoHint` in `web/messages/en.json` and `hi.json`). If you set
another `DEMO_OTP` on the API, change or remove that text before building. Otherwise a judge types a wrong code, and five
wrong tries lock that phone number out for up to 10 minutes.

## 4. Apps: point the demo builds at production
The release and demo builds start on the server given by `-Pstockbridge.azureUrl` (empty = Local, the emulator's
host). The demo build keeps the debug menu (environment switch, Simulated demo mode) and is signed with the debug key.
```bash
cd android
./gradlew :app-shop:assembleDemo :app-delivery:assembleDemo -Pstockbridge.azureUrl=https://<app>.azurewebsites.net
adb -s <device> install -r app-shop/build/outputs/apk/demo/app-shop-demo.apk
adb -s <device> install -r app-delivery/build/outputs/apk/demo/app-delivery-demo.apk
```
Or put `stockbridge.azureUrl=https://<app>.azurewebsites.net` in `~/.gradle/gradle.properties` (not the repo's).
Push needs `google-services.json` in `app-shop/` and `app-delivery/` (git-ignored).

## 5. Before the judges arrive (every run)
```bash
API=https://<app>.azurewebsites.net DEMO_OTP=<code> scripts/demo-reset.sh --today 2026-12-27
```
It checks `/v1/readyz`, signs in as the demo admin and resets the route; every connected phone and the dashboard get
`demo.reset` and re-fetch. Then: dashboard shows Live; each phone signed in (Sri Sai, Manjunatha, driver); the owner (Daivik) checks the shop's
consents in Settings on the S24; the laptop signed in again that day (a sign-in lasts 12 hours, then the dashboard goes back
to the sign-in page); the S24 counter in **Manual** with the mic off. Auto starts only when Daivik taps
Start after the customer agrees, and he taps Stop right after the counter beat (DEMO_SCRIPT
"Before the judges arrive").

## 6. Roll back
```bash
az webapp config container set -g $RG -n <app> --container-image-name <acr>.azurecr.io/stockbridge-api:<previous tag>
cd web && vercel rollback
```
A migration is not rolled back on the shared database during the demo week; fix forward.
