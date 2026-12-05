#!/usr/bin/env bash
# Sets up a Mac for Stockbridge autopilot, with no questions asked. Safe to re-run.
#
#   bash scripts/bootstrap-mac.sh W           web, backend and docs track (Daivik)
#   bash scripts/bootstrap-mac.sh A           Android track (Parv): adds JDK 21, the Android SDK, an emulator and Firebase CLI
#   bash scripts/bootstrap-mac.sh A --studio  also installs the Android Studio app (optional; the SDK alone is enough)
#
# Claude Code runs this itself (playbook/NEW_MACHINE.md). Logins (gh, codex, agy, firebase) are not
# done here: the script lists them at the end, and Claude asks for each one.
set -uo pipefail
TRACK="${1:-W}"
STUDIO="${2:-}"
cd "$(dirname "$0")/.."

ok()   { printf '  \033[32mok\033[0m    %s\n' "$1"; }
warn() { printf '  \033[33mtodo\033[0m  %s\n' "$1"; TODO+=("$1"); }
step() { printf '\n\033[1m%s\033[0m\n' "$1"; }
need() { command -v "$1" >/dev/null 2>&1; }
TODO=()

step "1. Homebrew and command-line tools"
if ! need brew; then
  echo 'Homebrew is missing. A person must run this once (it asks for the Mac password):'
  echo '  /bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"'
  exit 1
fi
brew install git gh node uv jq >/dev/null && ok "git gh node uv jq"
need pnpm  || npm install -g pnpm@12.23.0 >/dev/null; need pnpm && ok "pnpm $(pnpm --version)"
need codex || npm install -g @openai/codex >/dev/null; need codex && ok "codex"
if ! need agy; then curl -fsSL https://antigravity.google/cli/install.sh | bash >/dev/null; export PATH="$HOME/.local/bin:$PATH"; fi
need agy && ok "agy" || warn "agy did not install: see https://antigravity.google/docs/cli"

if [ "$TRACK" = "A" ]; then
  step "2. Android (track A)"
  brew install --cask temurin@21 >/dev/null && ok "JDK 21"
  brew install --cask android-commandlinetools >/dev/null && ok "Android command-line tools"
  export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
  export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
  grep -q "android-commandlinetools" "$HOME/.zshrc" 2>/dev/null || cat >> "$HOME/.zshrc" <<'EOF'
# Stockbridge: Android SDK (installed by scripts/bootstrap-mac.sh)
export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
EOF
  yes | sdkmanager --licenses >/dev/null 2>&1
  LIST="$(sdkmanager --list 2>/dev/null)"
  # compileSdk is 37.1 (android/gradle/libs.versions.toml); pick the newest matching packages the SDK offers.
  PLAT="$(grep -o 'platforms;android-37[.0-9]*' <<<"$LIST" | sort -V | tail -1)"
  IMG="$(grep -o 'system-images;android-3[0-9][.0-9]*;google_apis_playstore;arm64-v8a' <<<"$LIST" | sort -V | tail -1)"
  sdkmanager "platform-tools" "emulator" "${PLAT:-platforms;android-37}" ${IMG:+"$IMG"} >/dev/null && ok "SDK: platform-tools, emulator, ${PLAT:-platforms;android-37}, ${IMG:-no image found}"
  if [ -n "$IMG" ] && ! avdmanager list avd 2>/dev/null | grep -q "Name: stockbridge"; then
    echo no | avdmanager create avd -n stockbridge -k "$IMG" -d pixel_8 >/dev/null 2>&1 && ok "emulator 'stockbridge' (start: emulator -avd stockbridge)" || warn "create the emulator: avdmanager create avd -n stockbridge -k \"$IMG\""
  fi
  echo "sdk.dir=$ANDROID_HOME" > android/local.properties && ok "android/local.properties"
  if ! need android; then curl -fsSL https://dl.google.com/android/cli/latest/darwin_arm64/install.sh | bash >/dev/null 2>&1; fi
  need android && ok "Android CLI" || warn "Android CLI: https://developer.android.com/tools/agents/android-cli/download"
  need firebase || npm install -g firebase-tools >/dev/null; need firebase && ok "Firebase CLI"
  need scrcpy || brew install scrcpy >/dev/null; need scrcpy && ok "scrcpy"
  [ "$STUDIO" = "--studio" ] && brew install --cask android-studio >/dev/null && ok "Android Studio app"
fi

step "3. Project dependencies"
(cd backend && uv sync >/dev/null 2>&1) && ok "backend (uv sync)" || warn "backend: cd backend && uv sync"
(cd web && pnpm install --frozen-lockfile >/dev/null 2>&1) && ok "web (pnpm install)" || warn "web: cd web && pnpm install"

step "4. Skills"
bash scripts/setup-tools.sh >/dev/null 2>&1 && ok "skills (scripts/setup-tools.sh)" || warn "re-run: bash scripts/setup-tools.sh"

step "5. Env files (values never go in git)"
if [ ! -f backend/.env ]; then
  cp backend/.env.example backend/.env
  sed -i '' "s|^JWT_SECRET=.*|JWT_SECRET=$(openssl rand -hex 32)|" backend/.env
  ok "backend/.env created with a fresh JWT_SECRET"
fi
[ -f web/.env.local ] || { cp web/.env.example web/.env.local && ok "web/.env.local created"; }
for k in DATABASE_URL NVIDIA_API_KEY SARVAM_API_KEY; do
  grep -Eq "^$k=.+" backend/.env || warn "backend/.env needs $k"
done
if [ "$TRACK" = "A" ]; then
  grep -Eq "^FCM_CREDENTIALS_FILE=.+" backend/.env || warn "backend/.env needs FCM_CREDENTIALS_FILE (Firebase service-account JSON)"
fi

step "6. Sign-ins (a person clicks once in the browser)"
gh auth status >/dev/null 2>&1 && ok "gh" || warn "gh auth login --web"
codex login status >/dev/null 2>&1 && ok "codex" || warn "codex login   (Sign in with ChatGPT)"
warn "agy: run 'agy' once and sign in with Google (skip if already done)"
[ "$TRACK" = "A" ] && { firebase login:list 2>/dev/null | grep -q "@" && ok "firebase" || warn "firebase login"; }

printf '\n\033[1mStill to do: %d\033[0m\n' "${#TODO[@]}"
for t in "${TODO[@]}"; do echo "  - $t"; done
