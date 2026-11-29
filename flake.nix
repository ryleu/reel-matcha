{
  description = "Reel Matcha";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs = { self, nixpkgs }:
    let
      system = "x86_64-linux";
      pkgs = nixpkgs.legacyPackages.${system};
      # Native libraries Minecraft needs for `./gradlew runClient`.
      runtimeLibs = with pkgs; [
        libGL
        vulkan-loader
        glfw
        openal
        flite
        libpulseaudio
        udev
        libx11
        libxcursor
        libxext
        libxrandr
        libxxf86vm
        libxi
        wayland
        libxkbcommon
      ];
    in {
      devShells.${system}.default = pkgs.mkShell {
        packages = with pkgs; [
          jdk25
          # Only used by tools/gen_textures.py
          (python3.withPackages (ps: [ ps.pillow ]))
        ];
        JAVA_HOME = pkgs.jdk25.home;
        LD_LIBRARY_PATH = pkgs.lib.makeLibraryPath runtimeLibs;
      };
    };
}
