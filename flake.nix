{
  description = "Tailscale Android build environment";

  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
  };

  outputs = { self, nixpkgs }:
    let
      supportedSystems = [ "x86_64-linux" "x86_64-darwin" "aarch64-darwin" ];
      forAllSystems = f: nixpkgs.lib.genAttrs supportedSystems (system: f system);
    in
    {
      devShells = forAllSystems (system:
        let
          pkgs = import nixpkgs { inherit system; };

          apkeditorJar = pkgs.fetchurl {
            url = "https://github.com/REAndroid/APKEditor/releases/download/V1.4.9/APKEditor-1.4.9.jar";
            hash = "sha256-qc1A34GIRUVr5taW3mEQyJ7fSwoFgMuDQ47Wslo2bmc=";
          };
          apkeditor = pkgs.writeShellScriptBin "apkeditor" ''
            exec "${pkgs.jdk21}/bin/java" -jar "${apkeditorJar}" "$@"
          '';

          commonPackages = with pkgs; [
            apkeditor
            bash
            bundletool
            cacert
            coreutils
            curl
            git
            gnumake
            gzip
            jdk21
            unzip
            zip
          ];

          linuxPackages = with pkgs; [
            gcc
            glibc
            libGL
            libx11
            libxcursor
            libxfixes
            libxkbcommon
            pkg-config
            stdenv.cc.cc.lib
            wayland
            zlib
          ];

          shellProfile = ''
            export JAVA_HOME="${pkgs.jdk21.home}"
            export ANDTAIL_NIX_BUILD_ENV=1
            export ANDROID_SDK_ROOT="''${ANDROID_SDK_ROOT:-''${ANDROID_HOME:-$HOME/${if pkgs.stdenv.isDarwin then "Library/Android/sdk" else "Android/Sdk"}}}"
            export ANDROID_HOME="''${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
            export PATH="$JAVA_HOME/bin:$PWD/tool:$PWD/android/build/go/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

            export GOTOOLCHAIN=local
            export TS_USE_TOOLCHAIN=1

            if [ ! -x "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
              echo "Android SDK not found at $ANDROID_HOME."
              echo "Run: make androidsdk"
            fi
          '';
        in
        {
          default = pkgs.mkShell {
            packages = commonPackages ++ pkgs.lib.optionals pkgs.stdenv.isLinux linuxPackages;
            shellHook = shellProfile;
          };
        });
    };
}
