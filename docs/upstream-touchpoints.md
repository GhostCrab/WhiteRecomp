# Upstream touchpoints

Every **Upstream** internal the fork relies on (see ADR 0002). On each Upstream upgrade, check every row against the new release before an App release pins it. Add a row as soon as new code starts relying on something of Upstream's.

| Touchpoint | Where Upstream defines it | What the fork relies on | Check on upgrade |
|---|---|---|---|
| Release asset the **App** fetches | ps4star/WhiteRecomp Releases | The Linux x86-64 launcher (`WhiteRecompLauncher_linux`) carries a **Bundle** that includes the Android cross files (to be confirmed by the milestone 0 spike) | Asset name, size; Bundle still includes `cross/android_arm64/` |
| Bundle format | `launcher_src/bundle.odin` (`FFBUNDL2`, solid LZMA blocks; decoder `launcher_src/lzma/`) | The App can locate and unpack the Bundle | Format magic and header; diff `bundle.odin` and `lzma/` |
| Bundle layout | `launcher_src/build.sh` header, `build_game.odin` (extracts) | `gen/`, `runtime/`, `include/`, `pgo/`, `cross/android_arm64/{sysroot,apk,turnip}` | Paths still present |
| Android compile and link flags | `launcher_src/options.odin` (Android flags, `ANDROID_APKFS_WRAP`), `build_game.odin` (link libraries, glue, `libmain.so`) | The on-device **Build** mirrors them; the `--wrap` list must match the Runtime's `xrc_apkfs.c` | Diff `options.odin` / `build_game.odin` Android paths |
| Game library entry | `launcher_src/options.odin` (Android link: `-u ANativeActivity_onCreate`, `--no-undefined`, `-nodefaultlibs`), `build_game.odin` (the NDK's NativeActivity glue compiled in) | The **App**'s stub loader (`whiterecomp-android/app/src/main/jni/game_loader.c`) loads the device-built `libmain.so` from App storage on its own and calls its exported `ANativeActivity_onCreate` with NativeActivity's arguments | Entry still exported; the library still links with nothing left undefined |
| Upstream's Clang version | `launcher_src/build.sh` (its LLVM tools are `llvm-*-21`); the Bundle's PGO profile (`pgo/ff13.profdata`), and `build_game.odin` `pgo_prepare`, which turns PGO off when the Clang can't read it | The **Toolchain kit** is LLVM 21 (`.github/workflows/toolchain-kit.yml` `LLVM_VERSION`) on the assumption that Upstream's profile and game are made with LLVM 21 too, so its Clang reads the profile (ticket 04 confirms this) | LLVM version in `build.sh`; a profile written by a newer LLVM than the kit's needs a new kit |
| Runtime defines for Android | `launcher_src/options.odin` (`-DXRC_FRAME_LIMIT=60`, `-DXRC_NO_TOOLS`) | Same defines in the on-device Build | Diff |
| Runtime `.cfg` keys | `launcher_src/build_game.odin` `cfg_game_lines`; README options | The **Launcher** writes them (`assets/WhiteRecomp.cfg`, the app folder's `ff13.cfg`) and reads back the in-game menu's changes | New, renamed or removed keys |
| App folder discovery | Runtime `xrc_android.c` (log: "the app's folder …") | The Runtime finds the App's own folder at run time, so the package name is free | Log line still shows the App's folder |
| Shared save folder | Runtime (log: "the shared save folder is /storage/emulated/0/WhiteRecomp Saves") | Saves are mirrored to and taken in from that folder, beside the App's Steam Cloud sync | Behaviour unchanged |
| Game executable check | `launcher_src/game.odin` (`check_game_exe`, depot 292122, SteamStub `.bind` kept) | The App downloads depot 292122 unchanged | Depot id, accepted editions |
| Cutscene playback | Runtime (log: "MP4 first, the other player if a movie does not open"; translated `bink2w32.dll`) | Whole `.wmp` files play when no MP4s exist | Still true on Android |
| Mod `.cfg` keys (later) | `docs/upstream-mods.md` | Nothing in v1 | — |
