# AndTail — Unofficial Tailscale Android Fork

AndTail is an independently maintained fork of the
[Tailscale Android client](https://github.com/tailscale/tailscale-android).
It is not affiliated with, endorsed by, or supported by Tailscale Inc.
Builds distributed by this project are independently built and signed.

## Changes from upstream

The current `downstream` branch adds the following changes relative to the
upstream code incorporated at commit
[`9e1fe84`](https://github.com/tailscale/tailscale-android/commit/9e1fe84):

- **Split tunneling app search:** filter apps by their name or package name.
- **Easier app selection:** tap an entire app row to toggle its selection.
- **Select all when switching modes:** optionally select all apps when switching
  between include and exclude modes.
- **JSON import and export:** save and restore the split tunneling mode, app
  list, and selected exit node. Imports skip apps that are not installed and
  report when an exit node cannot be applied.
- **UI fixes:** improve spacing and fix the clipped split tunneling loading
  indicator.
- **AndTail update warnings:** compare the installed version with the latest
  stable AndTail GitHub release (checked every 6 hours) and show an update
  warning only when a newer release exists. Upstream Tailscale update warnings
  are replaced; other health warnings are kept.
- **Taildrop share fix:** load shared files off the main thread and discard
  the previous selection when a new share intent arrives, so stale files are
  not sent.
- **Taildrop send progress notifications:** show outgoing transfers in a
  silent "Taildrop send status" notification channel, with percentage, transfer
  speed, and file count. The progress notification is replaced by a completion
  or failure result when the send finishes. The existing channel is renamed
  "Taildrop received files", so send status can be turned off without affecting
  received-file alerts.
- **Separate application ID:** use `com.yg1ee.andtail` instead of
  `com.tailscale.ipn`.
- **Fork versioning:** combine `ANDTAIL_VERSION` with the Tailscale dependency's
  version and commit hash.

## Downloads and compatibility

See this fork's [GitHub Releases](https://github.com/YG1ee/tailscale-android-underground/releases)
for published builds and release-specific installation instructions. A release
may not yet be available.

- This fork currently requires **Android 13 (API 33) or later**.
- Release APKs from this repository contain no locale-specific resources and
  include only xxhdpi density resources (nominally 480 dpi). Android may scale
  these resources on screens with other densities.
- **AndTail supports ARM64 (arm64-v8a) only.** Builds for other architectures
  are not guaranteed to work. This limitation applies to AndTail, not
  necessarily to the upstream Tailscale Android client.
- Its application ID is `com.yg1ee.andtail`. It is a separate app, not an
  in-place update to the official Tailscale client; do not assume existing app
  data or sign-in state will be migrated.
- Updates to an existing installation require a compatible signing certificate.
- The official store and package links in the upstream reference below install
  the official client, **not this fork**, and do not include these changes.

## Issues and contributions

Report fork-specific bugs to
[this repository's issue tracker](https://github.com/YG1ee/AndTail/issues).
Do not send issues caused by this fork directly to upstream. If a problem also
occurs in the official client, follow the upstream project's reporting process.

See the upstream contribution policy below when preparing upstream contributions.

## License and attribution

The original client is copyright Tailscale and its contributors and is
distributed under the [BSD-3-Clause license](LICENSE). Keep the original
copyright notices, license conditions, and disclaimer when redistributing source
or binaries. See also the additional patent grant and its limitations in
[PATENTS](PATENTS).

Dependencies have their own licenses. Binary releases must include the required
copyright and license notices in accompanying documentation or other distribution
materials, including any required third-party notices. The upstream licenses
page alone should not be assumed to describe this fork's exact dependency set.

Tailscale is a registered trademark of Tailscale Inc. WireGuard is a registered
trademark of Jason A. Donenfeld. The source license does not grant permission to
claim endorsement by Tailscale or its contributors.

## Release checklist for maintainers

- Exclude signing keys, passwords, `.env` files, and other credentials from
  commits and release assets; review staged changes and repository history
  before making the repository public.
- Clearly distinguish the fork from the official client in its app name,
  icons, release descriptions, and support links. Do not imply official
  endorsement.
- Bundle the project license and the notices required by the actual Android and
  Go dependencies with binary distributions.
- Commit the intended source changes before tagging. Publish signed installable
  APKs, supported Android versions and architectures, checksums, and signing
  certificate information.
- Verify release instructions against the actual build configuration. Creating
  a Git tag does not build artifacts or publish a GitHub Release.

---

## Upstream documentation and build reference

The following material is adapted from the upstream README. References to
official packages, stores, services, and the Tailscale team describe the
**upstream project**, not AndTail. Build commands and application IDs below are
adapted where applicable to this fork.

## Using

#### Tailscale Packages

The latest stable release APK can be obtained from the [Tailscale Packages Stable Track](https://pkgs.tailscale.com/stable/#android).

Unstable releases can be obtained from the [Tailscale Packages Unstable Track](https://pkgs.tailscale.com/unstable/#android).

These APKs include all supported platforms and architectures.  For installing compact APKs, Android TV, or if you want automatic updates, visit the [Google Play Store](https://play.google.com/store/apps/details?id=com.tailscale.ipn).

#### Google Playstore

[<img src="https://play.google.com/intl/en_us/badges/images/generic/en-play-badge.png"
     alt="Get it on Google Play"
     height="80">](https://play.google.com/store/apps/details?id=com.tailscale.ipn)

Help us test new features and bug-fixes before they ship to all users! A [beta testing track](https://play.google.com/apps/testing/com.tailscale.ipn) is available on the Play Store. 

#### Amazon Appstore

The app can be downloaded from the [Amazon Appstore](https://www.amazon.com/dp/B0D38TRB3N) for Amazon Fire tablets and Fire TV devices.

#### F-Droid

The [F-Droid](https://f-droid.org/packages/com.tailscale.ipn/) project builds the source code in this repository and maintains independently-built APKs. Note that F-Droid builds are not released, updated, or verified by the Tailscale team.

## Preparing a build environment

There are several options for setting up a build environment. The Android Studio
path is the most useful path for longer term development.

In all cases you will need:

- Go runtime
- Android SDK
- Android SDK components (`make androidsdk` will install them)

### Android Studio

1. Install a Go runtime (https://go.dev/dl/).
2. Install Android Studio (https://developer.android.com/studio).
3. Start Android Studio, from the Welcome screen select "More Actions" and "SDK Manager".
4. In the SDK manager, select the "SDK Tools" tab and install the "Android SDK Command-line Tools (latest)".
3. Run `make androidsdk` to install the necessary SDK components.

If you would prefer to avoid Android Studio, you can also install an Android
SDK. The makefile detects common paths, so `sudo apt install android-sdk` is
sufficient on Debian / Ubuntu systems. To use an Android SDK installed in a
non-standard location, set the `ANDROID_SDK_ROOT` environment variable to the
path to the SDK.

If you installed Android Studio the tools may not be in your path. To get the
correct tool path, run `make androidpath` and export the provided path in your
shell.

#### Code Formatting

The ktmft plugin on the default setting should be used to autoformat all Java, Kotlin
and XML files in Android Studio.  Enable "Format on Save".

### Docker

If you wish to avoid installing software on your host system, a Docker based development strategy is available, you can build and start a shell with:

```sh
make docker-shell
```

Several other makefile recipes are available for setting up the proper build environment and running builds.

Note that the docker makefile recipes s will preserve the image and remove container on completion.
If changes are made to the build environment or toolchain, cached docker images may need to be rebuilt.
The docker build image name is parameterized in the makefile and changing it provides a simple means to do this.

### Nix

If you have Nix 2.4 or later installed, a Nix development environment can
be set up with:

```sh
alias nix='nix --extra-experimental-features "nix-command flakes"'
nix develop
```

The flake provides host tools such as Java, `make`, `curl`, and `git`, and
uses `ANDROID_SDK_ROOT` or `ANDROID_HOME` when set, otherwise defaulting to
`~/Android/Sdk` on Linux or `~/Library/Android/sdk` on macOS.

`nix develop` starts Bash by default, regardless of your login shell. To use
your preferred shell instead, start it explicitly, for example:

```sh
nix develop --command "$SHELL"
```

Your shell's startup files may modify environment variables such as `PATH`.

On first use, install the Android SDK components:

```sh
make androidsdk
```

Then build normally:

```sh
make tailscale-debug
```

The debug APK is written to `./tailscale-debug.apk`.

For one-shot commands without entering an interactive shell:

```sh
nix develop --command make androidsdk
nix develop --command make tailscale-debug
```

For faster Kotlin-only iteration while avoiding the `gomobile bind` step:

```sh
nix develop --command bash -lc 'cd android && ./gradlew ktfmtCheck compileDebugKotlin'
```

  ## Integration tests
    
  In GitHub Actions, integration tests run automatically for pull requests that change relevant Android, Go, or build/test infrastructure code. They can also be triggered by adding the run-integration-test label to a pull request or manually through the Integration Test workflow. The UI smoke test runs as its own Smoke Test check on every pull request, and both checks also run three times a night on main.

## Building

```sh
make apk
make install
```

## Building a release

### APK and APKS build helpers

With Nix installed and signing configured below, run either script from the
repository root:

```sh
./make-apks.sh  # Build an AAB and a signed APKS archive
./make-apk.sh   # Build AAB/APKS, then merge and sign an installable APK
```

Both scripts automatically enter the project's Nix environment, which provides
Java and APKEditor. Missing Android SDK tools are installed into the configured
SDK location. All release outputs are written to the Git-ignored `dist/`
directory: `andtail-<version>.aab`, `andtail-<version>.apks`, and,
for `make-apk.sh`, `andtail-<version>.apk`. The merged APK includes ARM64 and
xxhdpi resources only, without locale-specific splits.

Both scripts also print and write checksum and info files alongside their
final output: `.apk.sha256` / `.apk.info.txt` for APK, and
`.apks.sha256` / `.apks.info.txt` for APKS. Run
`sha256sum -c andtail-<version>.apk.sha256` (or the corresponding APKS command)
from `dist/` to check a download. The info files record package/version and
SDK metadata, public signing certificate information, and the current checkout
commit and tracked working tree state. APK info includes ABI metadata; APKS
info lists the included APK splits and verifies the base APK's signature.
Checkout information does not establish artifact provenance,
especially when reusing earlier inputs.

By default, intermediate artifacts are rebuilt and outputs are overwritten.
Pass `--reuse` to reuse a current-version AAB in `dist/` with `make-apks.sh`, or APKS
(falling back to AAB) with `make-apk.sh`. The requested final output is always
regenerated; reused artifacts may not reflect source changes.

If `discord.txt` exists in the repository root, its contents are used as a
Discord webhook URL. Each script sends a success or failure notification with
duration and exit code when it finishes. An APK build suppresses notifications
from its child APKS script and sends one notification for the overall result,
including the current stage on failure (AAB/APKS generation, merge, alignment,
signing, or verification). Notifications are optional; keep webhook
URLs private and do not commit `discord.txt`.

### Signing configuration for APK build scripts

`make-apks.sh` and `make-apk.sh` read `JKS_PATH` and `JKS_PASSWORD` from the
environment. If either variable is missing or empty, they source `.env.andtail`
from the repository root, preserving nonempty values supplied through the
environment. The keystore must contain
a key with the alias `tailscale`, using the same password for the key and
keystore.

For local builds, create `.env.andtail` in the repository root:

```sh
JKS_PATH="$HOME/.andtail/release.jks"
JKS_PASSWORD='replace-with-your-password'
```

Restrict the credentials file and keystore permissions to `600`, then run:

```sh
chmod 600 .env.andtail
./make-apk.sh
```

The file is Git-ignored and uses shell syntax; source only trusted content.
The variables are inherited by build subprocesses but are not retained in the
calling shell. In CI, supply both variables through secret environment
variables and provision the keystore separately; no credentials file is needed.

### Release version and bundles

The Android version name uses the version in `ANDTAIL_VERSION` followed by the
Tailscale dependency's version and commit hash, for example
`1.10.0+ts1.105.280.ge0d532cca`.
Update `ANDTAIL_VERSION` when preparing a new release.

`make tag_release` creates a local annotated tag using `VERSION_LONG` from
`tailscale.version`. It does not stamp or commit a version code, build an APK,
or publish a GitHub Release. For a fork release, choose a tag that identifies
the intended `ANDTAIL_VERSION` and committed source.

The version code is computed at build time in `android/build.gradle.kts` from
minutes since the Unix epoch, multiplied by 10, with a platform suffix
(0 for phone/tablet, 1 for TV). Supply `VERSION_CODE_BASE` to use a fixed base
for a coordinated build. Rebuilding the same commit at a different time can
produce a different version code; ensure it increases for subsequent updates.

`make release` and `make release-tv` build signed Android App Bundles (AABs)
using `JKS_PATH` and `JKS_PASSWORD`. An AAB is not a directly installable APK.
The current workflows do not automatically publish GitHub Releases; prepare
and verify signed installable APKs separately before attaching them to a release.
Do not publish a debug build as a production release.

Use the Go version declared in `go.mod` and the project toolchain configuration
in `go.toolchain.rev`; do not rely on historical Go version guidance.

## Developing on a Fire Stick TV

On the Fire Stick:

* Settings > My Fire TV > Developer Options > ADB Debugging > ON

Then some useful commands:
```
adb connect 10.2.200.213:5555
adb install -r tailscale-fdroid.apk
adb shell am start -n com.yg1ee.andtail/com.tailscale.ipn.MainActivity
adb shell pm uninstall com.yg1ee.andtail
```

## Bugs

For this fork, use
[this repository's issue tracker](https://github.com/YG1ee/AndTail/issues).
For problems reproduced with the official client or problems with the hosted
service, consult [the upstream issue tracker](https://github.com/tailscale/tailscale/issues).

## Upstream contributing policy

`under_construction.gif`

PRs welcome, but we are still working out our contribution process and
tooling.

We require [Developer Certificate of
Origin](https://en.wikipedia.org/wiki/Developer_Certificate_of_Origin)
`Signed-off-by` lines in commits.

## About the upstream project

The original client is developed by [Tailscale](https://tailscale.com) and its
contributors. See https://tailscale.com/company for information about Tailscale.
This fork is maintained independently.

WireGuard is a registered trademark of Jason A. Donenfeld.

## Upstream introduction

### Tailscale Android Client

https://tailscale.com

Private WireGuard® networks made easy

The upstream repository contains the open source Tailscale Android client.
