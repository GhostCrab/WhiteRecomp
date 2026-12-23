# 18: Prepare: the Bundle and the Toolchain kit, fetched by the App

**What to build:** The Prepare step: the App downloads the pinned **Upstream** asset and the **Toolchain kit** by itself, checks each SHA-256 and unpacks both into its private folder. Until now adb put them there.

**Stories:** 26, 27, 65

**Blocked by:** 15 (The setup flow and the storage step)

**Devices:** the Thor Max has much more free memory than the Nova, so what fills a device is tried there (the owner, 2026-12-22)

**Status:** resolved

- [x] ToolchainKitFetch in the core, beside UpstreamFetch, both over HttpPort with resume; JVM tests for a wrong SHA-256, a cut connection and no space left
- [x] Unpacking a newer Bundle over an older one deletes the Build files the new one lacks (the spec's UpstreamFetch)
- [x] The kit's programs are marked executable, and a step already done is passed over
- [x] The two downloads are deleted once unpacked
- [x] On the Thor Max (the owner, 2026-12-22: the Nova was ticket 14's), from the App alone: both fetched, checked and unpacked, with the time recorded
- [x] The fork's repo is public today, so the kit needs no token. Ticket 22 adds one for a private repo

## Comments

### 2026-12-22: built (ticket 18)

Built beside ticket 14, on the branch `ticket-18` in a worktree of its own, with the Thor Max as the device.

**What was built**

- **Setup's Prepare step works** (`PreparePane`, `PrepareService`, the core's `Prepare`). It starts by itself when setup reaches it, shows "Downloading: 57 of 111 MB", then "Unpacking", and the page goes on to Build. After a problem it says what is wrong, with Try again
- **One download for both assets** (the core's `Download`): goes on where it stopped, tries a dropped connection again after 1, 2, 4 and 8 s, watches the free space, and keeps nothing whose SHA-256 isn't the pinned one. `UpstreamFetch` and the new `ToolchainKitFetch` use it
- **The kit is pinned** (`ToolchainKitFetch.PINNED`: `toolchain-kit-v0`), and both pins have their size now
- **Files go into `files/build`** in the App's private folder: `bundle/`, `kit/` and `prepared.txt`, which names the SHA-256 that each was unpacked from. That is the layout `game_build.sh` Builds in
- **An older Bundle's files are deleted** before a newer one is unpacked over it (`Bundle.prune`), in the PC command's `unpack` too
- **`WorkService`**, what `MoveService` and `PrepareService` share, for the download's and the Build's services to come

**Tests and their seams**

- **Seam 1:** `DownloadTest` (17), `ToolchainKitFetchTest` (6), `PrepareTest` (15), one more in `UpstreamFetchTest`, more in `StorageChoiceTest`. The test that the kit's programs are runnable is skipped on Windows and runs in CI
- **A seam beyond the ticket's list:** `UrlHttpTest` (5), the real HTTP adapter against a web server on the PC, with GitHub's redirect
- **Seam 2, by hand on the Thor Max:** below. **`home-check.sh` follows the change and hasn't been run since**

**Record** (AYN Thor Max, Android 13, Wi-Fi)

- From the App alone, with nothing there: 11.9, 11.3 and 12.0 s, of it 4 s for the 111 MB and 7.5 s for unpacking. 1984 files of the Bundle and the kit, 0.85 GB; the downloads were gone. The kit's Clang started from there through Android's loader
- Closed by force after 67 MB: opened again, it fetched only the rest and was done in 9.0 s
- Wi-Fi off: after 15 s the page said so. Wi-Fi on and Try again, by controller: done in 12.0 s
- A move of the game, begun and cancelled, works as before on `WorkService`

**Not proved**

- **A device whose storage is full,** by hand; the core's tests cover it
- **An App that pins a newer release,** on a device: there is none yet
- **Android 15's 6-hour limit,** as for the move

**Review fixes**

- **Spec:** the setup page redrew itself without end if Android stopped the step with the App out of sight; against a server that can't resume, a dropping connection was tried for ever; the Storage page still asked for room that the prepared files had taken already; the record's change wasn't on the storage before the folder was touched
- **Standards:** the test's kit had no folder entries, as the real one does; a garbled row and two missing ones in `docs/android-constraints.md`; `home-check.sh` took a half-done Prepare for a done one; shared helpers for sizes, percents and empty folders
- **Left as it is:** `MoveService` and `PrepareService` each have a status record of their own, which say different things

**Release notes**

- **A new permission, granted without asking:** internet (`INTERNET`)
- **New network endpoints:** `github.com` and the asset host it redirects to, for two fixed files. Nothing about the Player or the device is sent but the App's name, `WhiteRecomp-Android`
- **Storage:** `files/build` in the App's private folder, 0.85 GB, about 1.2 GB needed while it is made. Android deletes it with the App
- **The pinned Upstream release is unchanged (v0.0.43). The first pinned Toolchain kit is `toolchain-kit-v0`**
- **New failures, all closed:** no connection, too little room, a file GitHub no longer gives out, and a wrong SHA-256 all leave the step undone and say so

**Open decisions (owner)**

1. **Prepare starts by itself,** with no button and no question about mobile data (111 MB)
2. **There is no pause or cancel** for it. Leaving the page lets it go on
3. **The wording,** shown in screenshots

**Decided without asking**

- **Both are downloaded first,** then unpacked, so the connection is needed for one stretch only
- **Prepare comes after the game's download,** as the spec has it, not beside it
- **It goes on when setup is opened again,** one press from Home, not as soon as the App is opened
- **The prepared files stay** after the Build, so that a rebuild needs no download. What to delete is ticket 19's to decide
- **The PC command's `fetch` for another release** takes the asset's size too
- **The Thor Max keeps** its prepared `files/build`, for ticket 19

### 2026-12-22: open decisions settled

**The owner decided**

1. **Prepare starts by itself,** on mobile data too. Confirmed
2. **No pause or cancel button.** Confirmed
3. **The wording stays,** open to change at any time. Confirmed

**Decided without asking**

- No new glossary term and no ADR: "Prepare" is the name of a setup step, and each of these is easy to change later

### 2026-12-22: retro

- **A device without internet:** `offline_while` in `adb.sh` turns its Wi-Fi off, runs commands on the device meanwhile, and brings adb back. For tickets 16, 17 and 20. Tried on the Thor Max
- **A script's first adb call lost what was piped into it:** the question for the device's model read it. Fixed in `adb.sh`
- **javac's note about deprecated calls is off** (`app/build.gradle`): a filter for it once hid a failed build, and the old APK was tested
- **Every command starts in the repo's root** by Claude Code's own setting (`.claude/settings.json`), in place of the hook that wrote parentheses: auto mode refused the commands it changed. It counts from a session's next start
- **`home-check.sh --states`** passed on the Thor Max (28 checks, 64 s), with Prepare done before. Its way for a device where Prepare never ran is untried
