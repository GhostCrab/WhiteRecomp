# Turnip reaches the Runtime through a fork-owned asset hook, never inside the APK

The **Runtime** loads Mesa's Turnip driver (with libadrenotools) only from files packed in its APK's `assets/turnip`, read through Android's AssetManager. The owner considers Turnip a requirement for decent performance on Adreno GPUs, but the **App**'s APK must not carry files from the **Bundle** (ADR 0001). So the **Build** links the game with a fork-owned C file that wraps the Runtime's AssetManager calls (`-Wl,--wrap`, ADR 0002's second choice): a request for `turnip/...` is served from the Bundle's own Turnip files already unpacked on the device (`cross/android_arm64/turnip`), and every other request passes through. The App writes `XRC_VK_DRIVER=turnip` into `ff13.cfg` by default, and the Runtime falls back to the phone's driver by itself on a GPU Turnip can't drive.

## Considered Options

- **Pack Upstream's Turnip build into the fork's APK.** Quickest, but it redistributes files from Upstream's Bundle, which ADR 0001 rules out.
- **Build Turnip and libadrenotools in the fork's CI and pack those.** Clean to ship, but a second toolchain build (Mesa with the NDK) before anything runs, and the fork would own keeping it in step with the Runtime's loader.
