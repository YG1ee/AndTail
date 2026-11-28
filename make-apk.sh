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

build_stage="Signing configuration"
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
    printf -v payload '{"username":"Build Bot","embeds":[{"title":"%s","color":%d,"fields":[{"name":"Duration","value":"%s","inline":true},{"name":"Exit code","value":"%d","inline":true},{"name":"Stage","value":"%s","inline":true}]}]}' \
      "$title" "$color" "$duration" "$status" "$build_stage"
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

build_stage="AAB/APKS generation"
version="$(make -s artifact-version)"
mkdir -p "$PWD/dist"
archive="$PWD/dist/andtail-$version.apks"
if [[ "$reuse" == true && -f "$archive" ]]; then
  echo "Reusing APKS: $archive"
else
  if [[ "$reuse" == true ]]; then
    ANDTAIL_SKIP_NOTIFY=1 bash ./make-apks.sh --reuse
  else
    ANDTAIL_SKIP_NOTIFY=1 bash ./make-apks.sh
  fi
fi
if [[ ! -f "$archive" ]]; then
  echo "Expected APKS was not produced: $archive" >&2
  exit 1
fi

# Reused APKS still need SDK tools for alignment and signing.
build_stage="Android Build Tools preparation"
build_tools_version="$(sed -n 's/^androidBuildToolsVersion=//p' android/gradle.properties | tr -d '\r')"
if [[ -z "$build_tools_version" ]]; then
  echo "Error: androidBuildToolsVersion is missing from android/gradle.properties" >&2
  exit 1
fi
build_tools_dir="$ANDROID_HOME/build-tools/$build_tools_version"
zipalign="$build_tools_dir/zipalign"
apksigner="$build_tools_dir/apksigner"
aapt2="$build_tools_dir/aapt2"
if [[ ! -x "$zipalign" || ! -x "$apksigner" || ! -x "$aapt2" ]]; then
  echo "Installing required Android Build Tools $build_tools_version at $ANDROID_HOME..."
  make androidsdk
fi
if [[ ! -x "$zipalign" || ! -x "$apksigner" || ! -x "$aapt2" ]]; then
  echo "Error: zipalign, apksigner, and aapt2 are required in $build_tools_dir" >&2
  exit 1
fi
echo "Using Android Build Tools: $build_tools_dir"
output="$PWD/dist/andtail-$version.apk"

umask 077
build_stage="APK split extraction"
temp_dir="$(mktemp -d "$PWD/dist/.apk-build.XXXXXXXX")"
mkdir "$temp_dir/splits"
for split in base-master.apk base-arm64_v8a.apk base-xxhdpi.apk; do
  unzip -p "$archive" "splits/$split" > "$temp_dir/splits/$split"
done

build_stage="APK merge"
apkeditor m -i "$temp_dir/splits" -o "$temp_dir/merged.apk"
build_stage="Alignment"
"$zipalign" -P 16 -f 4 "$temp_dir/merged.apk" "$temp_dir/aligned.apk"
build_stage="Signing"
"$apksigner" sign \
  --ks "$JKS_PATH" \
  --ks-key-alias tailscale \
  --ks-pass env:JKS_PASSWORD \
  --key-pass env:JKS_PASSWORD \
  --out "$temp_dir/signed.apk" \
  "$temp_dir/aligned.apk"
build_stage="Verification"
"$apksigner" verify --verbose --print-certs "$temp_dir/signed.apk" > "$temp_dir/signature.txt"
cat "$temp_dir/signature.txt"
build_stage="Release metadata"
"$aapt2" dump badging "$temp_dir/signed.apk" > "$temp_dir/badging.txt"
output_name="${output##*/}"
mv "$temp_dir/signed.apk" "$temp_dir/$output_name"
(
  cd "$temp_dir"
  sha256sum "$output_name" > "$output_name.sha256"
)
checkout_commit="$(git rev-parse HEAD)"
checkout_state="clean"
if [[ -n "$(git status --porcelain --untracked-files=no)" ]]; then
  checkout_state="dirty"
fi
{
  printf 'Artifact: %s\n' "$output_name"
  printf '\nAPK metadata (read from the signed APK):\n'
  grep -E "^(package:|sdkVersion:|targetSdkVersion:|native-code:)" "$temp_dir/badging.txt"
  printf '\nSignature verification and public certificate information:\n'
  cat "$temp_dir/signature.txt"
  printf '\nBuild Tools version: %s\n' "$build_tools_version"
  printf 'Checkout commit at invocation: %s\n' "$checkout_commit"
  printf 'Tracked working tree state: %s\n' "$checkout_state"
  printf 'Reuse requested: %s\n' "$reuse"
  printf 'Checkout information is not proof of artifact provenance; reused inputs may differ.\n'
} > "$temp_dir/$output_name.info.txt"
build_stage="APK output"
mv "$temp_dir/$output_name" "$output"
mv "$temp_dir/$output_name.sha256" "$output.sha256"
mv "$temp_dir/$output_name.info.txt" "$output.info.txt"
echo "APK: $output"
echo "Checksum: $output.sha256"
cat "$output.sha256"
echo "Info: $output.info.txt"
cat "$output.info.txt"
build_stage="Completed"
