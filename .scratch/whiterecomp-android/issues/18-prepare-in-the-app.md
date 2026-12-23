# 18: Prepare: the Bundle and the Toolchain kit, fetched by the App

**What to build:** The Prepare step: the App downloads the pinned **Upstream** asset and the **Toolchain kit** by itself, checks each SHA-256 and unpacks both into its private folder. Until now adb put them there.

**Stories:** 26, 27, 65

**Blocked by:** 15 (The setup flow and the storage step)

**Devices:** the Thor Max has much more free memory than the Nova, so what fills a device is tried there (the owner, 2026-12-22)

**Status:** ready-for-agent

- [ ] ToolchainKitFetch in the core, beside UpstreamFetch, both over HttpPort with resume; JVM tests for a wrong SHA-256, a cut connection and no space left
- [ ] Unpacking a newer Bundle over an older one deletes the Build files the new one lacks (the spec's UpstreamFetch)
- [ ] The kit's programs are marked executable, and a step already done is passed over
- [ ] The two downloads are deleted once unpacked
- [ ] On the Nova, from the App alone: both fetched, checked and unpacked, with the time recorded
- [ ] The fork's repo is public today, so the kit needs no token. Ticket 22 adds one for a private repo
