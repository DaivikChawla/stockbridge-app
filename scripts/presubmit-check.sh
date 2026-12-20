#!/usr/bin/env bash
# Pre-submit check for the prototype round. Run it from the repo root on a laptop, just before submitting:
#   scripts/presubmit-check.sh [--youtube <url>] [--apk-dir <folder with the two Drive APKs>] [--reset]
# Each line prints PASS, FAIL or CHECK BY HAND, and what to do on a fail. It changes nothing unless you pass --reset,
# which reloads the Bengaluru demo data on the live server (POST /v1/demo/reset).
# Needs: git, curl, python3. Optional: az (signed in), apksigner (Android build-tools), keytool.
set -u
API="${API:-https://stockbridge-api-ur2b.azurewebsites.net}"
WEB="${WEB:-https://stockbridge-three.vercel.app}"
REPO_URL="https://github.com/DaivikChawla/stockbridge-app"
AZ_APP="${AZ_APP:-stockbridge-api-ur2b}"
DEMO_PHONE="+919000000001"; DEMO_CODE="123456"; CATALOGUE_ITEMS=31  # p70: 18 fixed + 13 at checked real MRPs
YOUTUBE=""; APK_DIR=""; RESET=0
while [ $# -gt 0 ]; do
  case "$1" in
    --youtube) YOUTUBE="$2"; shift 2 ;;
    --apk-dir) APK_DIR="$2"; shift 2 ;;
    --reset) RESET=1; shift ;;
    *) echo "unknown option $1"; exit 2 ;;
  esac
done
fails=0
pass() { printf 'PASS  %s\n' "$1"; }
fail() { printf 'FAIL  %s\n      fix: %s\n' "$1" "$2"; fails=$((fails+1)); }
hand() { printf 'CHECK BY HAND  %s\n      how: %s\n' "$1" "$2"; }
json() { python3 -c "import json,sys; d=json.load(sys.stdin); print($1)" 2>/dev/null; }

echo "== 1. main is the latest code"
git fetch -q origin main 2>/dev/null
MAIN=$(git rev-parse --short origin/main)
if git log origin/main --oneline | grep -q "ping Sarvam while the counter is quiet"; then
  pass "PR 117 (phone speech default, Sarvam and cancel fixes) is on main ($MAIN)"
else
  fail "PR 117 is not merged into main ($MAIN)" "merge PR 117 on GitHub, then redeploy Azure and rebuild both APKs from the new main"
fi

echo "== 2. Azure API"
READY=$(curl -s -m 20 "$API/v1/readyz")
if [ "$(echo "$READY" | json "d['status']")" = "ok" ] && [ "$(echo "$READY" | json "d['schema_current']")" = "True" ]; then
  pass "API is up and its database is at the latest migration"
else
  fail "API not ready: $READY" "az webapp restart -n $AZ_APP -g <resource group>; if schema_current is false, run 'alembic upgrade head' against the Supabase URL (docs/DEPLOY.md section 1)"
fi
TOKEN=$(curl -s -m 20 -H 'Content-Type: application/json' -d "{\"phone\":\"$DEMO_PHONE\",\"code\":\"$DEMO_CODE\"}" "$API/v1/auth/otp/verify" | json "d['token']")
if [ -n "$TOKEN" ]; then
  pass "demo sign-in works on the API (Nanda Kumar, $DEMO_PHONE)"
  N=$(curl -s -m 20 -H "Authorization: Bearer $TOKEN" "$API/v1/catalogue" | json "len(d)")
  if [ "$N" = "$CATALOGUE_ITEMS" ]; then pass "catalogue has $N active items"
  else fail "catalogue has ${N:-no} active items, expected $CATALOGUE_ITEMS" "the server runs old code or old data: redeploy from main (item 3), then run this script with --reset"; fi
  if [ "$RESET" = 1 ]; then
    SECRET_HEADER=()  # p88: sent only when DEMO_RESET_SECRET is exported, matching the server's setting
    [ -n "${DEMO_RESET_SECRET:-}" ] && SECRET_HEADER=(-H "X-Demo-Reset-Secret: $DEMO_RESET_SECRET")
    R=$(curl -s -m 60 -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer $TOKEN" ${SECRET_HEADER[@]+"${SECRET_HEADER[@]}"} \
      -H "Idempotency-Key: $(python3 -c 'import uuid; print(uuid.uuid4())')" "$API/v1/demo/reset")
    if [ "$R" = 200 ]; then pass "demo data reset to the Bengaluru seed; sign in again on the dashboard and both phones"
    else fail "demo reset answered HTTP $R" "check DEMO_MODE and DEMO_RESET_ENABLED are on in the Azure app settings (403: export DEMO_RESET_SECRET; 429: wait for the reset cooldown)"; fi
  else
    hand "demo reset" "run this script again with --reset once nobody is mid-demo, then sign in again on the dashboard and both phones"
  fi
else
  fail "demo sign-in failed on the API" "check DEMO_MODE is on and the demo OTP is $DEMO_CODE in the Azure app settings; run --reset if the demo user was deleted"
fi

echo "== 3. Azure runs the same commit as main, with its keys set"
if command -v az >/dev/null && az account show >/dev/null 2>&1; then
  RG=$(az webapp list --query "[?name=='$AZ_APP'].resourceGroup | [0]" -o tsv)
  IMG=$(az webapp config container show -n "$AZ_APP" -g "$RG" --query "[?name=='DOCKER_CUSTOM_IMAGE_NAME'].value | [0]" -o tsv 2>/dev/null)
  [ -z "$IMG" ] && IMG=$(az webapp show -n "$AZ_APP" -g "$RG" --query siteConfig.linuxFxVersion -o tsv)
  TAG="${IMG##*:}"
  if [ "${TAG:0:7}" = "${MAIN:0:7}" ]; then pass "Azure image tag $TAG matches main"
  else fail "Azure runs image tag '$TAG', main is $MAIN" "az acr build -r <acr> -t stockbridge-api:$MAIN backend, then point the web app at that tag and restart (docs/DEPLOY.md)"; fi
  NAMES=$(az webapp config appsettings list -n "$AZ_APP" -g "$RG" --query "[].name" -o tsv)
  for k in DATABASE_URL JWT_SECRET NVIDIA_API_KEY SARVAM_API_KEY DEMO_MODE; do
    if echo "$NAMES" | grep -qx "$k"; then pass "Azure setting $k is set"
    else fail "Azure setting $k is missing" "az webapp config appsettings set -n $AZ_APP -g $RG --settings $k=<value> (type the value yourself; never commit it)"; fi
  done
else
  hand "Azure image tag and app settings" "run 'az login' and run this script again; or in the Azure portal, open $AZ_APP > Deployment Center and check the image tag is $MAIN, and Configuration lists DATABASE_URL, JWT_SECRET, NVIDIA_API_KEY, SARVAM_API_KEY"
fi

echo "== 4. Dashboard"
W=$(curl -s -m 20 -o /dev/null -w '%{http_code}' "$WEB")
if [ "$W" = 200 ]; then pass "dashboard loads ($WEB)"
else fail "dashboard answered HTTP $W" "open the Vercel project, redeploy the latest main, then check again"; fi
hand "dashboard sign-in and Vercel commit" "open $WEB in a private window, sign in with $DEMO_PHONE and code $DEMO_CODE, open the route and the Agent log. In Vercel, the Production deployment's commit should be $MAIN"

echo "== 5. No keys in the repo"
python3 - <<'PY'
import re, subprocess, sys
pats = {"NVIDIA key": r"nvapi-[A-Za-z0-9_-]{20,}", "OpenAI-style key": r"\bsk-[A-Za-z0-9]{20,}",
        "private key": r"-----BEGIN [A-Z ]*PRIVATE KEY", "GitHub token": r"gh[pous]_[A-Za-z0-9]{30,}",
        "database password": r"postgres(?:ql)?://[^:/\s\"]+:[^@\s\"]{6,}@[^\s\"]*(?:supabase|azure|pooler)",
        "Sarvam key": r"(?i)sarvam[^\n]{0,40}(?:key|subscription)[^\n]{0,10}[:=]\s*[\"']?[A-Za-z0-9_-]{24,}"}
log = subprocess.run(["git", "log", "--all", "-p"], capture_output=True, text=True, errors="ignore").stdout
hits = [(k, m.group(0)[:10]) for k, p in pats.items() for m in re.finditer(p, log)
        if not any(x in m.group(0).lower() for x in ("example", "xxxx", "your", "placeholder", "<"))]
files = subprocess.run(["git", "log", "--all", "--name-only", "--pretty=format:"], capture_output=True, text=True).stdout
bad = sorted({f for f in files.split() if re.search(r"(\.jks|\.keystore|\.p12|\.pem|(^|/)\.env|service-account.*\.json|keystore\.properties)$", f)})
if hits or bad:
    print("FAIL  possible secrets in git history:", hits[:5], bad[:5])
    print("      fix: rotate that key now, then remove it from history before making the repo public")
    sys.exit(1)
print("PASS  no keys or key files anywhere in the git history")
PY
[ $? -ne 0 ] && fails=$((fails+1))

echo "== 6. The two APKs from Drive"
if [ -n "$APK_DIR" ] && command -v apksigner >/dev/null; then
  for apk in "$APK_DIR"/*.apk; do
    CERT=$(apksigner verify --print-certs "$apk" 2>/dev/null | grep -m1 "SHA-256 digest" | awk '{print $NF}')
    if [ -n "$CERT" ]; then
      echo "      $(basename "$apk") signer SHA-256: $CERT"
      [ -n "${ORIGINAL_CERT:-}" ] && { [ "$CERT" = "$ORIGINAL_CERT" ] && pass "$(basename "$apk") is signed with the original key" || fail "$(basename "$apk") is signed with a different key" "rebuild with the original demo keystore, or judges with the old build must uninstall first"; }
    else fail "$(basename "$apk") does not verify" "rebuild and re-upload it"; fi
    if unzip -p "$apk" 'classes*.dex' 2>/dev/null | LC_ALL=C grep -aq "stockbridge-api-ur2b.azurewebsites.net"; then
      pass "$(basename "$apk") starts on the live Azure API"
    else fail "$(basename "$apk") was built without the Azure URL, so it opens on localhost" "rebuild with -Pstockbridge.azureUrl=https://stockbridge-api-ur2b.azurewebsites.net"; fi
    if unzip -p "$apk" 2>/dev/null | LC_ALL=C grep -aqE "nvapi-[A-Za-z0-9_-]{20,}|sk-[A-Za-z0-9]{20,}"; then
      fail "$(basename "$apk") contains an API key" "remove it from the build config, rotate the key, rebuild"
    else pass "$(basename "$apk") contains no NVIDIA or OpenAI-style key"; fi
  done
  [ -z "${ORIGINAL_CERT:-}" ] && hand "APK signer matches the original key" "set ORIGINAL_CERT to the SHA-256 from 'keytool -list -v -keystore <original keystore>' and run again"
else
  hand "APK signer and contents" "download both APKs from the Drive links into a folder and run again with --apk-dir <folder> (needs apksigner from Android build-tools)"
fi
hand "APKs are built from main $MAIN and default to the phone's speech" "install the Drive Shop APK fresh on a phone (uninstall first), sign in as a shop, open Settings: speech should say the phone's own recognizer. Start Auto, say 'teen Parle-G ek Surf', and check the bill fills in"

echo "== 7. Public links, signed out"
G=$(curl -s -m 20 -o /dev/null -w '%{http_code}' "$REPO_URL")
if [ "$G" = 200 ]; then pass "repo opens signed out"
else fail "repo answered HTTP $G signed out (it is private)" "GitHub > Settings > Danger Zone > Change visibility > Public, after the email review in docs/submission/CHECKLIST.md"; fi
if [ -n "$YOUTUBE" ]; then
  Y=$(curl -s -m 20 -o /dev/null -w '%{http_code}' "https://www.youtube.com/oembed?format=json&url=$YOUTUBE")
  if [ "$Y" = 200 ]; then pass "YouTube video is viewable by link"
  else fail "YouTube answered HTTP $Y for the video" "set the video to Unlisted or Public in YouTube Studio"; fi
  if grep -rq "<YOUTUBE_URL>" README.md docs/submission/deck/deck.html docs/submission/CHECKLIST.md; then
    fail "<YOUTUBE_URL> is still in the README, deck or checklist" "paste the link in all three, rebuild the deck PDF (docs/submission/deck/README.md)"
  else pass "the YouTube link is pasted everywhere"; fi
else
  hand "YouTube link" "run again with --youtube <url>; also open it in a private window and press play"
fi

echo
if [ "$fails" = 0 ]; then echo "No failures. Finish the CHECK BY HAND lines, then submit."; else echo "$fails failure(s). Fix them before submitting."; fi
exit "$fails"
