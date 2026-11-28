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
  if [[ -n "${temp_dir:-}" ]]; then
    rm -rf "$temp_dir"
  fi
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
mkdir -p "$PWD/dist"
bundle="$PWD/dist/andtail-$version.aab"
output="$PWD/dist/andtail-$version.apks"
if [[ "$reuse" == true && -f "$bundle" ]]; then
  echo "Reusing AAB: $bundle"
else
  RELEASE_COPY_PATH="$bundle" make release RELEASE_AAB="$bundle" \
    GOMOBILE_TARGET=android/arm64 GOMOBILE_ANDROID_API=31
fi
umask 077
temp_dir="$(mktemp -d "$PWD/dist/.apks-build.XXXXXXXX")"
printf "%s" "$JKS_PASSWORD" | bundletool build-apks \
  --bundle="$bundle" \
  --output="$temp_dir/output.apks" \
  --ks="$JKS_PATH" \
  --ks-key-alias=tailscale \
  --ks-pass=file:/dev/stdin \
  --overwrite

# Read package metadata and the actual APK signing certificate from the archive.
build_tools_version="$(sed -n 's/^androidBuildToolsVersion=//p' android/gradle.properties | tr -d '\r')"
if [[ -z "$build_tools_version" ]]; then
  echo "Error: androidBuildToolsVersion is missing from android/gradle.properties" >&2
  exit 1
fi
build_tools_dir="$ANDROID_HOME/build-tools/$build_tools_version"
if [[ ! -x "$build_tools_dir/aapt2" || ! -x "$build_tools_dir/apksigner" ]]; then
  make androidsdk
fi
unzip -p "$temp_dir/output.apks" splits/base-master.apk > "$temp_dir/base-master.apk"
"$build_tools_dir/aapt2" dump badging "$temp_dir/base-master.apk" > "$temp_dir/badging.txt"
"$build_tools_dir/apksigner" verify --verbose --print-certs "$temp_dir/base-master.apk" > "$temp_dir/signature.txt"
output_name="${output##*/}"
mv "$temp_dir/output.apks" "$temp_dir/$output_name"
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
  printf '\nBase APK metadata:\n'
  grep -E "^(package:|sdkVersion:|targetSdkVersion:)" "$temp_dir/badging.txt"
  printf '\nIncluded APK splits:\n'
  unzip -Z1 "$temp_dir/$output_name" | grep '\.apk$'
  printf '\nBase APK signature verification and public certificate information:\n'
  cat "$temp_dir/signature.txt"
  printf '\nBuild Tools version: %s\n' "$build_tools_version"
  printf 'Checkout commit at invocation: %s\n' "$checkout_commit"
  printf 'Tracked working tree state: %s\n' "$checkout_state"
  printf 'Reuse requested: %s\n' "$reuse"
  printf 'Checkout information is not proof of artifact provenance; reused inputs may differ.\n'
} > "$temp_dir/$output_name.info.txt"
mv "$temp_dir/$output_name" "$output"
mv "$temp_dir/$output_name.sha256" "$output.sha256"
mv "$temp_dir/$output_name.info.txt" "$output.info.txt"
echo "APKS: $output"
echo "Checksum: $output.sha256"
cat "$output.sha256"
echo "Info: $output.info.txt"
cat "$output.info.txt"
