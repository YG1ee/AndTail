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
      echo "Rebuild APK; --reuse allows reuse of current-version APKS or AAB."
      exit 0 ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done

# Run the entire pipeline in this project's Nix environment, including APKEditor.
if [[ "${ANDTAIL_NIX_BUILD_ENV:-}" != 1 ]]; then
  exec nix develop . --command bash ./make-apk.sh "$@"
fi

notify_discord() {
  local status=$?
  local title color payload
  local elapsed=$SECONDS
  local duration="${elapsed}s"
  if [[ -n "${temp_dir:-}" ]]; then
    rm -rf "$temp_dir"
  fi
  if (( elapsed >= 60 )); then
    duration="$((elapsed / 60))m $((elapsed % 60))s"
  fi
  if [[ -f discord.txt ]]; then
    if (( status == 0 )); then
      title='AndTail APK build succeeded'
      color=3066993
    else
      title='AndTail APK build failed'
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

if ! command -v apkeditor >/dev/null 2>&1; then
  echo "apkeditor not found. Run this script in the project's Nix environment." >&2
  exit 1
fi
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

find_build_tool() {
  local tool="$1" sdk build_tools
  if command -v "$tool" >/dev/null 2>&1; then
    command -v "$tool"
    return
  fi
  for sdk in "${ANDROID_SDK_ROOT:-}" "${ANDROID_HOME:-}" "$HOME/Android/Sdk" "$HOME/Library/Android/sdk"; do
    [[ -n "$sdk" && -d "$sdk/build-tools" ]] || continue
    for build_tools in "$sdk"/build-tools/*; do
      if [[ -x "$build_tools/$tool" ]]; then
        printf '%s\n' "$build_tools/$tool"
      fi
    done
  done | sort -V | tail -n 1
}

version="$(make -s artifact-version)"
archive="$PWD/andtail-$version.apks"
if [[ "$reuse" == true && -f "$archive" ]]; then
  echo "Reusing APKS: $archive"
else
  if [[ "$reuse" == true ]]; then
    bash ./make-apks.sh --reuse
  else
    bash ./make-apks.sh
  fi
fi
if [[ ! -f "$archive" ]]; then
  echo "Expected APKS was not produced: $archive" >&2
  exit 1
fi

# Reused APKS still need SDK tools for alignment and signing.
zipalign="$(find_build_tool zipalign)"
apksigner="$(find_build_tool apksigner)"
if [[ -z "$zipalign" || -z "$apksigner" ]]; then
  make androidsdk
  zipalign="$(find_build_tool zipalign)"
  apksigner="$(find_build_tool apksigner)"
fi
if [[ -z "$zipalign" || -z "$apksigner" ]]; then
  echo "zipalign and apksigner are required in PATH or Android SDK build-tools." >&2
  exit 1
fi
output="$PWD/andtail-$version.apk"

umask 077
temp_dir="$(mktemp -d "${TMPDIR:-/tmp}/tailscale-apk.XXXXXXXX")"
mkdir "$temp_dir/splits"
for split in base-master.apk base-arm64_v8a.apk base-xxhdpi.apk; do
  unzip -p "$archive" "splits/$split" > "$temp_dir/splits/$split"
done

apkeditor m -i "$temp_dir/splits" -o "$temp_dir/merged.apk"
"$zipalign" -P 16 -f 4 "$temp_dir/merged.apk" "$temp_dir/aligned.apk"
"$apksigner" sign \
  --ks "$JKS_PATH" \
  --ks-key-alias tailscale \
  --ks-pass env:JKS_PASSWORD \
  --key-pass env:JKS_PASSWORD \
  --out "$temp_dir/signed.apk" \
  "$temp_dir/aligned.apk"
"$apksigner" verify --verbose "$temp_dir/signed.apk"
mv "$temp_dir/signed.apk" "$output"
echo "APK: $output"
