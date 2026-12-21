# 03: Upstream bundle reader

**What to build:** The core's UpstreamFetch module, the first plain-Java core module. Given a pinned **Upstream** release (tag, asset name, SHA-256), it downloads the asset, refuses it if the SHA-256 differs, finds the embedded **Bundle** inside the release launcher, and lists or unpacks the Bundle's parts. It's a Java port of Upstream's Bundle format and LZMA decoder, with Upstream's Odin reader as the reference. A command run on the PC exercises it against real Upstream releases, and answers which release asset's Bundle carries the Android cross files (sysroot, NDK glue, APK template).

**Blocked by:** 01 (App skeleton with a game loader)

**Status:** ready-for-agent

- [ ] JVM unit tests (seam 1) build small synthetic Bundles and check listing, unpacking, a corrupt Bundle being rejected, and a SHA-256 mismatch being refused; they run from `scripts/check.sh`
- [ ] The PC command lists the Bundle of Upstream's current release launchers and unpacks the parts the Build needs (translated code, Runtime, headers, PGO profile, Android cross files)
- [ ] The answer is recorded for each release asset: does its Bundle carry the Android cross files, and how big is it? Then the smallest suitable asset is chosen
- [ ] New reliance on Upstream internals (Bundle format, layout, asset name) is added to `docs/upstream-touchpoints.md`
