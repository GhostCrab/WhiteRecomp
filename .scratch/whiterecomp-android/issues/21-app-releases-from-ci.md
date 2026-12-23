# 21: App releases from CI

**What to build:** A pushed `vX.Y.Z` tag builds a signed release APK in GitHub Actions and publishes it with its size and SHA-256. Publishing, the signing key and moving to a private repo are the owner's decisions, so each is asked for first.

**Stories:** 1, 67, 72, 73, 74

**Blocked by:** 10 (The Launcher's Home: something worth releasing)

**Status:** ready-for-human

- [x] The version code is computed from the tag, pre-release tags included, and always rises
- [x] The APK's size is in the release notes, and a check fails when it passes a limit. 20 MB was the limit before the Steam libraries (tickets 16 and 17), which made the debug APK 36 MB, from 0.8 MB, nearly all of it code. The limit may grow for them (the owner, 2026-12-23): set it a little above the release APK's real size. R8 (`minifyEnabled`) would make it smaller, but needs keep rules for JavaSteam and protobuf, and the sign-in and a download tried again with it
- [x] The release APK carries neither the debug service nor anything of the Bundle, and a check says so
- [x] Release notes name the pinned Upstream release and its SHA-256
- [ ] The signing key is made with the owner, kept outside the repo and backed up: an App signed with another key can't be installed over this one
- [ ] The owner decides when the repo goes private. A GitHub fork can't be made private, so that means a new repo

## Comments

### 2026-12-23: built, without the owner; nothing published

Everything up to the signed APK is there and tried on this PC with a key that was made for the test and thrown away. No tag, no workflow run, no key and no secret were made.

**What the owner has to do** (Git Bash, in the repo's root; the first four once)

1. **Make the key.** `keytool` asks for a new password twice. Use a long one, and keep it in your password manager. The lost key or password can't be replaced: every Player would have to uninstall the App, with its saves and its game in App storage, to get the next version.

   ```sh
   mkdir -p ~/whiterecomp-release-key
   "$JAVA_HOME/bin/keytool" -genkeypair -keystore ~/whiterecomp-release-key/release.p12 -storetype PKCS12 -alias whiterecomp \
     -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=WhiteRecomp Android"
   ```

   The alias has to be `whiterecomp`: the build looks for that name.
2. **Back it up.** Copy `release.p12` to at least one place that isn't this PC (a USB stick, the password manager's attachments), and never into the repo. Git ignores `.p12` files, and `scripts/check-no-sources.sh` refuses them.
3. **Give GitHub the key,** as two secrets of the repo. The second command asks for the password:

   ```sh
   base64 -w0 ~/whiterecomp-release-key/release.p12 | gh secret set RELEASE_KEYSTORE_BASE64 -R GhostCrab/WhiteRecomp
   gh secret set RELEASE_KEYSTORE_PASSWORD -R GhostCrab/WhiteRecomp
   ```

4. **Write down which key it is,** and commit that file. It is no secret; it stops a release signed with any other key:

   ```sh
   "$JAVA_HOME/bin/keytool" -list -v -keystore ~/whiterecomp-release-key/release.p12 | sed -n 's/.*SHA256: //p' > whiterecomp-android/app/release-certificate.txt
   cat whiterecomp-android/app/release-certificate.txt    # one line of 32 pairs; keytool asked for the password before it
   git add whiterecomp-android/app/release-certificate.txt && git commit && git push
   ```

5. **Release,** when you want to publish. A beta first shows whether it all works, and only those with beta versions on are offered it:

   ```sh
   git tag -a v0.1.0-beta.1 -m "The first beta" && git push origin v0.1.0-beta.1
   gh run watch -R GhostCrab/WhiteRecomp    # about 5 minutes (a guess: it has never run)
   ```

6. **The first install by hand:** the App on both handhelds is signed with this PC's test key, and Android refuses to put a release over it. It has to be uninstalled first, which deletes the App's folder: the game in App storage, options, Build, and the App's own saves. Copy what should stay beforehand.

**What was built**

- **`.github/workflows/app-release.yml`:** a pushed `v*` tag builds, checks and publishes. It publishes nothing when the tag isn't on main or isn't newer than every release, a core test fails, the key is missing or another one, or the APK fails its check
- **The version from the tag:** the core's `AppVersion`, asked by the PC command `AppReleaseCommand`, so the workflow and the App's update check read tags alike. `vX.Y.Z-beta.N` is the one pre-release form
- **The release notes,** by the same command from the pins in the code: the file, its size and SHA-256, the version code, the pinned Upstream release and Toolchain kit with their SHA-256. The tag's message opens them
- **`scripts/check-release-apk.sh`:** size, not debuggable, only the Launcher open to other apps, no debug class, only files of kinds listed there, C files only the fork's own hooks, no marks of a Bundle or the Runtime, the right key, the tag's version
- **A build that needs the key says so:** `-PsignedRelease` fails without keystore or password. A plain `assembleRelease` stays unsigned, and Android installs no unsigned APK

**Tests and their seams**

- **Seam 1:** `AppVersionTest` (4)
- **Seams beyond the ticket's list:** `AppReleaseCommandTest` (6), what the workflow reads; `scripts/check-release-apk-test.sh` (18), a real release build with every refusal provoked. `scripts/check.sh` runs both in CI, not in the commit hook

**Record** (this PC): the release APK is 32,109,898 bytes unsigned, the debug APK 36,288,873. The limit is 35,000,000

**Not proved**

- **The workflow itself.** Its scripts ran here and actionlint passes, but no run on GitHub has happened
- **That a release installs and plays.** No release-signed APK was put on a device

**Release notes**

- Nothing reaches Players yet. The first release needs an uninstall of the test App (step 6)
- **New failures, all closed:** each one above leaves the tag without a release

**Open decisions (owner)**

1. **When the repo goes private.** Now: it stays as it is. A GitHub fork can't be made private, so it means a new repo, and `AppRelease.REPO` in the core names the one the App asks. An App released before the move goes on asking the old repo, so the move is easiest before the first release, or needs one last release in the old repo that points at the new one. The Toolchain kit's release has to be copied over too, under the same tag
2. **Does a pushed tag publish at once?** Now: yes, pushing the tag is the decision. Other choice: the workflow leaves a draft that you publish by hand (`--draft` in its last step)
3. **What's new in the notes** is the tag's own message, or nothing. Other choice: a file in the repo per release
4. **R8, code shrinking:** off. It would make the 32 MB download a good deal smaller, but may break the Steam libraries in ways only a real sign-in and download show. To change it: `minifyEnabled` in `whiterecomp-android/app/build.gradle`, with keep rules in `proguard-rules.pro`
5. **The licenses of the libraries** (JavaSteam, protobuf, Bouncy Castle, zstd-jni, ZXing, OkHttp, Kotlin, xz) aren't shown in the App or on the release. Several ask for their text to go along with the APK. Settings' Help tab is the likely place (ticket 23), before anybody but you gets an APK

**Decided without asking**

- **Pre-releases are `-beta.N` alone,** N from 1 to 98; any other tag beginning with `v` fails its run
- **The check lists what may be in the APK,** instead of what may not: a new library with new kinds of files fails until they are added there
- **The size limit, 35 MB,** leaves about 3 MB for the tickets still to come
- **One password** for the keystore and its key, as PKCS12 has it
- **A `.sha256` file** is published beside the APK, as with the Toolchain kit
- **`CLAUDE.md` doesn't list the new workflow** among the fork's own files yet: that file is the owner's to change
- **No review by the review skill:** no second reviewer was started for this ticket

### 2026-12-23: open decisions settled

The owner answered them all in one interview: `.scratch/whiterecomp-android/decisions-2026-12-23.md`. What isn't named there stays as built and is confirmed. What changes comes with the next spec's tickets.

### 2026-12-23: goes on in the next spec

Under `.scratch/saves-and-first-beta/`: the signing key and the first release are now ticket 42, with the steps above. The item about a private repo is void (ADR 0005); ticket 36 takes out what was built for it.
