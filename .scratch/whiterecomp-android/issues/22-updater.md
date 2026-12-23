# 22: The updater

**What to build:** UpdateCheck in the core and the update offer in the App: the fork's releases, an opt-in beta channel, and a read-only GitHub token for a private repo.

**Stories:** 61, 62, 63, 64, 65

**Blocked by:** 21 (App releases from CI)

**Status:** ready-for-human

- [x] Reads only `vX.Y.Z` tags from the release list, never `releases/latest` (ticket 02)
- [x] Downloads resume, come only from GitHub's own hosts, and are checked by size and SHA-256; JVM tests for each refusal
- [x] Installs through Android's installer, never while the game or a Build runs, and leads to Android's "install unknown apps" setting when it is off
- [x] The token is entered in Settings, kept in the App's private storage, and sent to no host but GitHub's. The kit's download (ticket 18, `UrlHttp`) uses it too, and the redirect to GitHub's asset host doesn't get it
- [ ] The owner installs one update by hand on the Nova

## Comments

### 2026-12-23: built; the owner's update by hand is left

There is no release yet, so everything was tried against a stand-in for GitHub on the PC, with a release list in the form ticket 21 publishes.

**What the owner has to do,** after ticket 21's first release is installed on the Nova: publish a second one (`v0.1.0-beta.2`, say), open the App, switch on Beta versions under Settings, Updates, press Download, Install, allow "Install unknown apps" once, and confirm Android's question. Open the App again: the tab names the new version, and the game, its options and its saves are as before.

**What was built**

- **Settings' Updates tab** (`UpdatesPane`): the version, a newer one with what's new in it, Download, Install, Check now, Beta versions, GitHub token
- **An Update button in Home's header,** there only while a newer version is known
- **The check** (the core's `UpdateCheck`, `AppVersion`, `GitHubRelease`, a small JSON reader): when the App is opened, at most every 6 hours, silent when it fails
- **The download** (`UpdateService`, the core's `Download` from ticket 18) into `files/update`
- **The install** (`UpdateInstaller`) through Android's PackageInstaller, after peanuts-native's `Updater.java`
- **The token** (the core's `UpdateSettings` and `ReleaseSource`): sent to `api.github.com` alone, for the fork's own files. The kit's download goes through it too. **A private repo's files can't be fetched from the address a browser uses,** token or not, so with a token the App asks GitHub's API for the file
- **`UrlHttp` follows redirects itself** and connects to `github.com`, `api.github.com` and `*.githubusercontent.com` alone, over HTTPS
- **The release workflow's last step** asks as an installed App would, and fails when the App isn't offered the very APK that was published
- **The debug APK's way to a stand-in** for GitHub (`app/src/debug/`), which the release check refuses in a release

**Tests and their seams**

- **Seam 1:** `UpdateCheckTest` (11), `UpdateSettingsTest` (3), `ReleaseSourceTest` (5), `JsonTest` (2), one more in `AppReleaseCommandTest`. The refusals: another size or SHA-256 (`DownloadTest`, ticket 18), another host, a release without digest or size, a draft, a half upload, a foreign tag, a beta without the channel
- **The seam of ticket 18's `UrlHttpTest`** (9 now): a token doesn't go along to another host, a redirect to a foreign host is refused before it is asked
- **Checked against the real GitHub:** its list as it is today (the kit alone) is read and offers nothing, and its API gives the kit's file with a resumed request

**Record** (Retroid Pocket Nova, Android 13, debug APKs named 0.1.0 and 0.2.0, the stand-in over `adb reverse`)

- The Update button and the tab came up by themselves; a download whose connection dropped every 5 MB went on six times by itself and was right
- A file with one changed byte was deleted, and the page said so. A repo that hides its releases, a token GitHub refuses and a text that is no token each have their sentence
- With a token: the list, the lookup and the file's request carried it, the host redirected to didn't. It wasn't in the log
- Install without Android's permission: the App's question, then Android's page for this app. With it: Android's "Do you want to update this app?". Not confirmed, as that is the owner's
- With that question open, "Don't install it now" and Play each took the update back, and the game started
- Put back afterwards: the App that was there, the permission, no files left. The game's start left its own marks of a last game (`files/last-game.txt`)

**Not proved**

- **An update that goes through,** and what the App looks like after it
- **An update signed with another key:** Android refuses it by its own rules; the sentence for that wasn't seen
- **Install refused while the game or a Build runs,** on a device: the core's test covers the decision. The running game was only seen to take an update back
- **A real private repo with a real token,** the kit's download with one included
- **Android 14 and newer,** whose rules for opening Android's question from the background are stricter: the App opens it while it is in front

**Release notes**

- **A new permission:** `REQUEST_INSTALL_PACKAGES`. Android grants nothing by it alone; the Player switches "Install unknown apps" on for WhiteRecomp, once
- **New network endpoint:** `api.github.com`, at most every 6 hours when the App is opened. It learns the device's internet address and the name `WhiteRecomp-Android`
- **Storage:** `updates.txt` (the beta choice and the token) and `update/` in the App's private folder, the latter gone once the new version has checked
- **New failures, all closed:** no answer, a foreign host, another size or SHA-256 and a refused install all leave the installed App as it is
- **The pinned Upstream release and the Toolchain kit are unchanged**

**Open decisions (owner)**

1. **The App asks GitHub by itself** when it is opened, at most every 6 hours. Other choices: only on Check now, or a switch for it. To change it: `Updates.checkNowAndThen`, called in `LauncherActivity.onResume`
2. **Two presses, Download and Install,** and nothing is downloaded by itself. Other choice: one press for both. To change it: `UpdatesPane.newer`
3. **The Update button on Home,** in the header beside Builds. Other choices: a line under the game's card, or only in Settings. To change it: `HomePage`
4. **No "skip this version":** the button stays until the update is installed
5. **An install also waits for a download, a move of the game, Prepare or a sync of the saves,** not only for the game and a Build. These would survive it; waiting is the safer choice. To change it: `Updates.works`
6. **The wording** of the tab and the token's page
7. **Released Apps look at the public fork's repo.** After a move to a private one they need the token, and an App from before the move still asks the old repo (ticket 21, decision 1)

**Decided without asking**

- **A beta version is only offered with Beta versions on,** and switching it off again never offers an older version: the next one that is newer comes
- **A test build** (`0.1.0-dev`) checks nothing and says why: no release can go over it
- **What's new** is the release's notes down to the heading "This release", as plain text
- **The token can't be looked at again,** only replaced or removed
- **Upstream's file is fetched without the token**
- **`SteamPane`'s text field and keyboard helpers moved to `Ui`,** for the token's form
- **No review by the review skill:** no second reviewer was started for this ticket

### 2026-12-23: review fixes

The finding of the review of `v1-integration` that belongs here.

- **"Don't install it now" counts at once.** Pressed while the App still checked the file, it was lost, and Android asked all the same. The install now asks right before it hands the file over whether it is still wanted (`UpdateInstaller.stillWanted`); a game or other work that begins then takes it back the same way
- **What an update would cut short** is asked of each service (`WorkService.endedByAnUpdate`), in place of a test for one class

**Not proved:** the press itself on a device. It needs a released App and a newer one

### 2026-12-23: open decisions settled

The owner answered them all in one interview: `.scratch/whiterecomp-android/decisions-2026-12-23.md`. What isn't named there stays as built and is confirmed. What changes comes with the next spec's tickets.

### 2026-12-23: goes on in the next spec

Under `.scratch/saves-and-first-beta/`: the owner's update by hand is now ticket 43. Ticket 36 takes the GitHub token out.
