# The Bundle is fetched from Upstream on the device, never redistributed

The **Runtime** and translated game code exist only inside the **Bundle** that **Upstream**'s release launchers carry. Upstream has no license and never publishes those sources as files. So the **App** downloads a pinned, tested Upstream release on the player's device and unpacks the Bundle there. No APK, repo or release of this fork contains any of it, and each App release names the Upstream release (and its SHA-256) it was tested with. The App may never be released publicly. If it ever is, ps4star is asked first, and only when the fork's owner decides to; nobody contacts Upstream on the fork's behalf without that decision.

`scripts/check-no-sources.sh` keeps Bundle files out of git. The App's own C files under `whiterecomp-android/` pass it when their first line is the GPL-3.0-or-later SPDX tag, so in that folder the guard also relies on review: a Runtime file copied in with that line added would pass.

## Considered Options

- **Ship the Bundle in the APK.** Simplest, but it redistributes unlicensed code against Upstream's stated intent.
- **Write our own Runtime.** No dependency on Upstream, but an enormous amount of work (Direct3D 9 to Vulkan, audio, files, Android glue).
- **Always fetch Upstream's latest release.** Rejected: an untested Upstream change would reach players before this fork had checked its hooks against it.
