{
  description = "lyrics-M3E dev shell: JDK 21 + Android SDK 36, headless";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs =
    { nixpkgs, ... }:
    let
      systems = [
        "x86_64-linux"
        "aarch64-linux"
        "x86_64-darwin"
        "aarch64-darwin"
      ];
      forAllSystems = f: nixpkgs.lib.genAttrs systems (s: f nixpkgs.legacyPackages.${s});
    in
    {
      formatter = forAllSystems (pkgs: pkgs.nixfmt);

      devShells = forAllSystems (
        pkgs:
        let
          pkgs' = import nixpkgs {
            inherit (pkgs.stdenv.hostPlatform) system;
            config = {
              allowUnfree = true;
              android_sdk.accept_license = true;
            };
          };
          androidSdk = pkgs'.androidenv.composeAndroidPackages {
            platformVersions = [ "37.0" ];
            buildToolsVersions = [ "37.0.0" ];
            includeEmulator = false;
            includeNDK = false;
            includeSystemImages = false;
            includeSources = false;
          };
        in
        {
          default = pkgs'.mkShell {
          packages = with pkgs'; [
            androidSdk.androidsdk
            androidSdk.platform-tools
            jdk21
            gradle
            fd
            gh
            git
            jq
            ripgrep
          ];

          env = {
            JAVA_HOME = "${pkgs'.jdk21.home}";
            ANDROID_HOME = "${androidSdk.androidsdk}/libexec/android-sdk";
            ANDROID_SDK_ROOT = "${androidSdk.androidsdk}/libexec/android-sdk";
            # AGP 9's Maven-downloaded aapt2 cannot exec on NixOS; builds go
            # through scripts/gradle-nix.sh, which overrides aapt2's location.
          };

          shellHook = ''
            export PROJECT_ROOT="$PWD"
          '';
          };
        }
      );
    };
}
