# DEPLOY: the API on Azure (Render as the fallback), the dashboard on Vercel, the apps on production

**Status:** prepared in task 31 (7 Dec) and 31b (12 Dec, the Render fallback). **Live since 12 Dec 2026:** the API at
https://stockbridge-api-ur2b.azurewebsites.net (Azure App Service, B1) and the dashboard at https://stockbridge-three.vercel.app
(Vercel). Every command below needs the logins (Azure for Students, Vercel, Supabase, the domain).
Hosting decision: `docs/DECISIONS.md` (API on Azure App Service, Central India; Postgres on Supabase, Mumbai; web on
Vercel) and `docs/ARCHITECTURE.md` §12 (B1 Linux, Always On, WebSockets on, one instance, ADR-010).

Keep-alive: `.github/workflows/keepalive.yml` opens `/v1/healthz` every 5 minutes (and reports `/v1/readyz` as a warning), so the API stays awake even if Always On is off. Run it by hand from the Actions tab with "Run workflow".
**Fallback if Azure is unavailable:** the API on Render's free plan, Singapore, from `render.yaml` (§2b, ADR-040). Steps
§1, §3, §4 and §5 are the same for both hosts; only the API URL changes.

Placeholders: `<app>` is the App Service name (it becomes `https://<app>.azurewebsites.net`), `<acr>` the container
registry name, `<tag>` the image tag (use the short git commit).

## 0. Before you start
- `az` (Azure CLI) and `vercel` installed and signed in on your machine: `az login`, `vercel login`.
- `backend/.env` on your machine has the **Supabase session pooler** URL (see `backend/.env.example`).
- Main is green in CI. The `image` job in `.github/workflows/backend.yml` has built this Dockerfile, migrated an empty
  Postgres with it and answered `/v1/readyz`.

## 1. Database: apply the pending migrations to Supabase (shared; do this once, by hand)
The shared database (the team's Supabase project; its ref is in `backend/.env`) is behind main: migrations **0006 to 0010** are not applied.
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
| `DEMO_OTP` | `123456` | Daivik's choice (ADR-040); the sign-in page prints it. Anyone with a seeded number and this code can sign in to the synthetic tenant |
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

## 2b. API fallback: Render free plan (Singapore), only if Azure is unavailable
Prepared in task 31b (12 Dec), **not run**. Needs a Render account (GitHub sign-in, no card) with access to this repo.
`render.yaml` (repo root) declares one free web service from `backend/Dockerfile`:

- **Region `singapore`**, the closest Render offers to India. It can't be changed later.
- **One process:** the image runs one Uvicorn worker on `$PORT` (Render sets 10000). The agent worker, its sweep, the
  live sockets and the route locks share it (ADR-010). Don't add instances or workers.
- **No migrations on start:** nothing in the image or the Blueprint runs Alembic. Do §1 by hand first. `/v1/readyz` is
  the health check and stays 503 until Supabase is at the code's head, so a deploy ahead of the database never goes live.
- **No auto-deploy** (`autoDeployTrigger: off`). Render starts the new instance before stopping the old one; for that
  overlap two processes each have their own event hub and agent worker (ADR-010), so a client can miss an update while
  it still shows Live. Deploy by hand (**Manual Deploy → Deploy latest commit**), never during the demo, then reload the
  dashboard and restart both apps.

**Free plan limits (Render docs, Dec 2026):** 0.1 CPU and 512 MB; sleeps after 15 minutes with no HTTP request or
WebSocket message and takes about a minute to wake; may restart at any time; 750 instance hours a month per workspace.

### Steps
1. Do §1 (Supabase migrated, demo seeded) if it isn't done.
2. Render dashboard → **New → Blueprint** → connect GitHub and pick `DaivikChawla/stockbridge-app`, branch `main`. Render
   reads `render.yaml` and shows the service `stockbridge-api`.
3. Fill the variables it asks for (table below). Type secrets in the browser only. Render asks **only on this first
   creation**; later changes are made in the service's **Environment** tab, then **Manual Deploy**. A later deploy:
   **Manual Deploy → Deploy latest commit**, outside the demo, then reload the dashboard and restart both apps.
4. **Apply.** The first build takes a few minutes. It's live when the deploy log shows the health check passing.
5. Check, with the URL Render shows (`https://<service>.onrender.com`; the name may get a suffix):
   ```bash
   API=https://<service>.onrender.com
   curl -fsS $API/v1/readyz        # {"status":"ok","database":true,"schema_current":true}
   for i in 1 2 3; do curl -s -o /dev/null -w '%{time_total}s\n' $API/v1/healthz; done   # Singapore to you
   ```
   A 503 with `"schema_current":false` means §1 isn't done. Logs: the service's **Logs** tab.
6. Memory: the service's **Metrics** tab after one `Run agent` from the dashboard. Task 31b did not measure it locally;
   If it nears 512 MB, tell Daivik: Render's next plan (`0.5c-512mb`) has the same RAM; Azure B1 has 1.75 GB.

### Variables (all `sync: false` in `render.yaml`; none has a value in git)
A variable left blank takes the code's default (`app/config.py`).

| Name | Type | Where the value comes from |
|---|---|---|
| `DATABASE_URL` | required | Supabase dashboard → Connect → **Session pooler** (port 5432), as in `backend/.env.example` |
| `JWT_SECRET` | required | new: `python3 -c "import secrets; print(secrets.token_urlsafe(48))"` |
| `DEMO_MODE` | `true` | turns on the Simulated OTP and `/v1/demo/reset` |
| `DEMO_OTP` | `123456` | Daivik's choice (ADR-040); matches the sign-in page's hint |
| `DEMO_RESET_ENABLED` | `true` | the second switch for `scripts/demo-reset.sh` |
| `NVIDIA_API_KEY` | optional | build.nvidia.com API key; blank = the rule parser |
| `STOCKBRIDGE_MODEL` | blank | blank = the default in `backend/.env.example` |
| `LLM_TIMEOUT_S` | blank | blank = 4.0 s |
| `SARVAM_API_KEY` | optional | dashboard.sarvam.ai → API keys; blank = the phone's own recogniser |
| `SARVAM_DIARIZATION` | blank | `true` asks Sarvam for speaker labels (p71); needs `SARVAM_API_KEY`. Sarvam's realtime docs describe diarized words on each final but don't list `with_diarization` among the realtime connection parameters, so check with a live key: if Sarvam refuses it, the socket reopens without it; if it ignores it, nothing changes. Keep it off for a demo until two people have been tried at the counter |
| `SARVAM_TTS_MODEL`, `SARVAM_TTS_SPEAKER`, `TTS_CACHE_DIR` | blank | defaults; the TTS cache is lost on each restart, which is fine |
| `LYZR_API_KEY`, `LYZR_AGENT_ID` | optional | Lyzr Agent Studio (studio.lyzr.ai); blank = NIM, then a template |
| `LYZR_BASE_URL` | blank | default |
| `FCM_CREDENTIALS_FILE` | optional | only with push: add the Firebase service-account JSON as a **Secret File** named `firebase-adminsdk.json` (Environment tab), then `/etc/secrets/firebase-adminsdk.json`. Never in the image or the repo |
| `SPEECH_CLIPS_DIR` | blank | the local speech eval only |

**CORS and hosts:** the API sets no CORS and no allowed-hosts list. REST goes through the Vercel rewrite; the phones and
the dashboard's socket connect straight to the `onrender.com` URL. Nothing to configure.

### Then
- **Vercel (§3)** with the Render URL: `BACKEND_URL=https://<service>.onrender.com` and
  `NEXT_PUBLIC_WS_URL=wss://<service>.onrender.com`, then deploy again (both are read at build time).
- **Apps (§4):** `-Pstockbridge.azureUrl=https://<service>.onrender.com` (the property name stays; it takes any URL).
- **Demo reset (§5):** `API=https://<service>.onrender.com DEMO_OTP=123456 scripts/demo-reset.sh --today 2026-12-27`,
  after the wake below.
- **Roll back:** the service's **Events** tab → an earlier deploy → **Rollback**.

### Demo day on Render
The free service sleeps. **2 minutes before judging:**
1. Wake it: `until curl -fsS https://<service>.onrender.com/v1/readyz; do sleep 5; done` (about a minute from asleep).
2. Open the dashboard and sign in; leave the tab open. Its live socket pings every 15 s, which keeps the service awake.
3. Then the §5 checklist. If the API restarts mid-demo, the dashboard and the phones reconnect and catch up by themselves.

## 3. Dashboard: Vercel
Project root is `web/` (framework Next.js; `web/vercel.json` pins functions to Mumbai, `bom1`).
```bash
cd web
vercel link                                  # pick or create the project; root directory web/
vercel env add BACKEND_URL production        # https://<app>.azurewebsites.net (Render: https://<service>.onrender.com)
vercel env add NEXT_PUBLIC_WS_URL production # wss://<app>.azurewebsites.net (Render: wss://<service>.onrender.com)
vercel env add NEXT_PUBLIC_SITE_URL production   # https://<the .tech domain>, once it exists
vercel --prod
vercel domains add <the .tech domain>        # then set the DNS records Vercel prints, at the registrar
```
REST goes through the Next rewrite (`/api/v1/*` to `BACKEND_URL`), so the API needs no CORS. The live socket goes
straight to `NEXT_PUBLIC_WS_URL`. Both are read at **build** time: after changing one, deploy again. If the socket can't
open, the dashboard falls back to the event stream through the rewrite after about 15 s.

**The demo code is `123456`** (Daivik's choice, ADR-040): set `DEMO_OTP=123456` on the API, whichever host. The sign-in page
prints "code 123456" (`login.demoHint` in `web/messages/en.json` and `hi.json`), so the two match. If the code ever
changes, change that text too before building: otherwise a judge types a wrong code, and five wrong tries lock that phone
number out for up to 10 minutes.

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
