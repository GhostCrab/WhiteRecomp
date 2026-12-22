# 05: Device-built game starts in the App

**What to build:** FINAL FANTASY XIII, built on the device, starting inside the fork's own **App**. The game library from 04 goes into the App's storage, along with the game files. They come from the owner's own copy: the PC's Steam install, or the data in Upstream's installed Android build; never downloaded from anywhere else. The App's stub loader (01) starts the game. Seam 2 judges the result by the **Runtime**'s own log.

**Blocked by:** 01 (App skeleton with a game loader), 04 (On-device Build over adb)

**Status:** ready-for-agent

- [ ] The game starts from the App's icon and reaches the title screen with the controller working
- [ ] The Runtime's `ff13.log` in the App's folder shows the game executable loaded with its translated function count, and a Vulkan swap chain created
- [ ] The log shows the Runtime found the App's own folder (the `io.whiterecomp.android` package): it doesn't depend on Upstream's package name
- [ ] Whole `.wmp` cutscenes play when no MP4s are present (or the reason they don't is recorded)
- [ ] The **Shared save folder** behaviour is observed and recorded: the owner's existing saves are offered or taken in
- [ ] The APK assets Upstream's Runtime reads through the AssetManager are accounted for: `assets/WhiteRecomp.cfg` and, with Turnip on, `assets/turnip/*` (`launcher_src/apk.odin`). The App's APK carries neither. Record whether the Runtime starts from the App folder's `ff13.cfg` alone, and how Turnip would be supplied
- [ ] The manifest declares Vulkan as required (`<uses-feature android:name="android.hardware.vulkan.version" …>`, the spec's "Vulkan required")
- [ ] The steps are scripted, so the check can be rerun (the start of seam 2's smoke test)
- [ ] Whether the game runs correctly from a library Built at `-O2` (ticket 04's, and the spec's default) is recorded; Upstream's launcher defaults to `-O1`, so a fault seen only at `-O2` is checked against an `-O1` Build (`OPT=1 device-checks/on-device-build.sh --clean`)
