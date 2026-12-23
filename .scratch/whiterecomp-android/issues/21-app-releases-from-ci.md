# 21: App releases from CI

**What to build:** A pushed `vX.Y.Z` tag builds a signed release APK in GitHub Actions and publishes it with its size and SHA-256. Publishing, the signing key and moving to a private repo are the owner's decisions, so each is asked for first.

**Stories:** 1, 67, 72, 73, 74

**Blocked by:** 10 (The Launcher's Home: something worth releasing)

**Status:** ready-for-agent

- [ ] The version code is computed from the tag, pre-release tags included, and always rises
- [ ] The APK's size is in the release notes, and a check fails when it passes a limit. 20 MB was the limit before the Steam libraries (tickets 16 and 17), which made the debug APK 36 MB, from 0.8 MB, nearly all of it code. The limit may grow for them (the owner, 2026-12-23): set it a little above the release APK's real size. R8 (`minifyEnabled`) would make it smaller, but needs keep rules for JavaSteam and protobuf, and the sign-in and a download tried again with it
- [ ] The release APK carries neither the debug service nor anything of the Bundle, and a check says so
- [ ] Release notes name the pinned Upstream release and its SHA-256
- [ ] The signing key is made with the owner, kept outside the repo and backed up: an App signed with another key can't be installed over this one
- [ ] The owner decides when the repo goes private. A GitHub fork can't be made private, so that means a new repo
