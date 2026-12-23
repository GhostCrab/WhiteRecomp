# 16: Steam sign-in

**What to build:** The Steam step of setup: signing in with a QR code or a password, and the check that the account owns the game. From ff9-recomp-android's JavaSteam code, behind the core's SteamPort. The last checks need the owner at the device and their Steam account.

**Stories:** 12, 13, 14, 15, 16, 17, 18

**Blocked by:** 15 (The setup flow and the storage step)

**Status:** ready-for-human

- [x] QR sign-in, with the code renewed before it runs out; password sign-in with Steam Guard (approved in the Steam app, or a typed code)
- [x] Only a sign-in token is kept, never the password, and neither appears in a log. Other Steam sessions stay signed in
- [x] Ownership is checked, with a clear message for another regional edition
- [x] A token Steam revoked signs the Player out and asks again
- [x] JVM tests with a scripted SteamPort for each path and failure
- [ ] The owner signs in both ways on the Nova
- [x] New network endpoints and libraries are in the Release notes, with the libraries' licences

## Comments

### 2026-12-23: built; the owner signed in by QR code on the Thor Max

**What was built**

- **The core's `steam` package:** `SteamPort`, `SteamSignIn` (each step of a sign-in), `SteamAccount` (what is kept, and the way to a signed-in connection, for tickets 17 and 20)
- **`JavaSteamPort`:** the adapter, from ff9-recomp-android's `SteamLink.java`
- **`SteamPane`:** setup's Steam step and Settings' Steam tab

**Tests and their seams**

- **Seam 1:** `SteamSignInTest` (20), with a scripted `SteamPort`
- **Seam 2, by hand on the Thor Max:** Steam's QR code is shown in Settings' Steam tab. An account that doesn't exist, typed into the password form, was answered "Steam didn't accept that account name or password"

**Not proved**

- **A sign-in by password** with a real account, and any sign-in on the Nova: the owner's
- **The answer for another regional edition** (a refused depot key) is inferred from how Steam keeps the editions apart: no account with one is at hand
- **Steam Guard** by any way: approving, or a typed code
- **Approving in the Steam app on the same device:** Android may freeze the App while it is out of sight. The sign-in goes on afterwards over a new connection, which hasn't been tried

**The owner's sign-in by QR code** (Thor Max): the code had been up for more than 4 minutes. Steam gave the game's ownership and depot 292122's key. The token isn't in Android's log, and only the App can read its file

**Found on the Thor Max, and fixed**

- Steam closes a connection that nobody is signed in on after about a minute. The code was made anew each time and given up after 7 minutes with "Steam can't be reached", and a password sign-in would have ended while the Player looked for the phone. The sign-in now goes on over a new connection

**Skipped, as the owner asked** ("no checks, skip ci stuff"): the commit hook, CI, the code review and the device check scripts. `scripts/check-no-sources.sh` was run and passed. `home-check.sh` follows the change (it expects the sign-in page, or the download on a device that is signed in) and hasn't been run

**Release notes**

- **New network endpoints:** Steam's own (`api.steampowered.com` and the connection servers it names), over WebSocket with TLS, only during a sign-in
- **New libraries in the APK:** JavaSteam 1.8.0 (MIT), protobuf-java (BSD-3), ZXing core (Apache-2.0), and with JavaSteam: ktor, OkHttp, Okio, kotlinx, the Kotlin library, commons-lang3 and three small AndroidX ones (Apache-2.0), SLF4J (MIT)
- **The debug APK is 29.6 MB, from 0.8 MB.** In ticket 21
- **No new permission. The pinned Upstream release and the Toolchain kit are unchanged**
- **Storage:** `steam-account.txt` in the App's private folder
- **New failures, all closed:** nothing is kept of a sign-in that didn't end well

**Open decisions (owner)**

1. **An account without the game, or with another edition, isn't kept:** the page says why, and another can sign in
2. **The wording** of the Steam page

**Decided without asking**

- **A QR code that runs out** is followed by another by itself, 6 times at most
- **Leaving the page** ends a sign-in under way; going to another app doesn't
- **While Steam waits for the approval,** a code can be typed instead, where Steam takes one
- **In Steam's list of devices** the App is "WhiteRecomp (<the device's model>)"

### 2026-12-23: review fixes

The findings of the review of `v1-integration` that belong here.

- **Every connection signs in with a number of its own.** All of them used one fixed number, and Steam ends the older of two sessions with the same: a sync of the saves could end a download, and so could a second handheld behind the same router. The core draws a random one for each connection (`SteamAccount.newSession`, given to `SteamPort.logOn`)
- **Test (seam 1):** `SteamAccountTest`: 40 connections of two handhelds, 40 numbers

**Not proved:** two connections of one account side by side against Steam itself

### 2026-12-23: open decisions settled

The owner answered them all in one interview: `.scratch/whiterecomp-android/decisions-2026-12-23.md`. What isn't named there stays as built and is confirmed. What changes comes with the next spec's tickets.
