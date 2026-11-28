#!/usr/bin/env bash
set -euo pipefail
SECONDS=0

cd "$(dirname "${BASH_SOURCE[0]}")"

reuse=false
for arg in "$@"; do
  case "$arg" in
    --reuse) reuse=true ;;
    --help|-h)
      echo "Usage: $0 [--reuse]"
      echo "Rebuild APKS; --reuse allows reuse of the current-version AAB."
      exit 0 ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done

# Reuse the environment when invoked by make-apk.sh.
if [[ "${ANDTAIL_NIX_BUILD_ENV:-}" != 1 ]]; then
  exec nix develop . --command bash ./make-apks.sh "$@"
fi

notify_discord() {
  local status=$?
  local title color payload
  local elapsed=$SECONDS
  local duration="${elapsed}s"
  if (( elapsed >= 60 )); then
    duration="$((elapsed / 60))m $((elapsed % 60))s"
  fi
  if [[ "${ANDTAIL_SKIP_NOTIFY:-0}" != 1 && -f discord.txt ]]; then
    if (( status == 0 )); then
      title='AndTail APKS build succeeded'
      color=3066993
    else
      title='AndTail APKS build failed'
      color=15158332
    fi
    printf -v payload '{"username":"Build Bot","embeds":[{"title":"%s","color":%d,"fields":[{"name":"Duration","value":"%s","inline":true},{"name":"Exit code","value":"%d","inline":true}]}]}' \
      "$title" "$color" "$duration" "$status"
    if ! curl --fail --silent --show-error --max-time 10 \
      -H 'Content-Type: application/json' \
      --data-binary "$payload" "$(<discord.txt)" >/dev/null; then
      echo "Warning: Discord notification failed" >&2
    fi
  fi
  return "$status"
}
trap notify_discord EXIT

if [[ -z "${JKS_PATH:-}" || -z "${JKS_PASSWORD:-}" ]]; then
  if [[ -f .env.andtail ]]; then
    provided_jks_path="${JKS_PATH:-}"
    provided_jks_password="${JKS_PASSWORD:-}"
    source ./.env.andtail
    JKS_PATH="${provided_jks_path:-${JKS_PATH:-}}"
    JKS_PASSWORD="${provided_jks_password:-${JKS_PASSWORD:-}}"
    unset provided_jks_path provided_jks_password
  fi
fi
export JKS_PATH JKS_PASSWORD

if [[ -z "${JKS_PATH:-}" || ! -f "$JKS_PATH" ]]; then
  echo "Error: JKS_PATH must point to an existing keystore file" >&2
  exit 1
fi
if [[ -z "${JKS_PASSWORD:-}" ]]; then
  echo "Error: JKS_PASSWORD is not set" >&2
  exit 1
fi

if [[ ! -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]]; then
  echo "Installing Android SDK at $ANDROID_HOME..."
  make androidsdk
fi
version="$(make -s artifact-version)"
bundle="andtail-$version.aab"
if [[ "$reuse" == true && -f "$bundle" ]]; then
  echo "Reusing AAB: $bundle"
else
  make release GOMOBILE_TARGET=android/arm64 GOMOBILE_ANDROID_API=31
  cp "tailscale-release-$version.aab" "$bundle"
fi
printf "%s" "$JKS_PASSWORD" | bundletool build-apks \
  --bundle="$bundle" \
  --output="andtail-$version.apks" \
  --ks="$JKS_PATH" \
  --ks-key-alias=tailscale \
  --ks-pass=file:/dev/stdin \
  --overwrite
