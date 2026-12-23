# 35: A metered connection is asked about, and setup goes on into the Build

**What to build:** Three things a new Player notices. The App asks before a download over a metered connection. In setup the Build begins by itself after Prepare. Android's notifications say when a Build is done or has failed.

**Stories:** 50 to 57

**Blocked by:** None (can start immediately)

**Status:** resolved

- [x] On a connection that Android calls metered, the App asks once before the game's download or repair, before Prepare and before an update of the App, with the size still to come (Prepare seen on a device; the game and an update of the App by JVM tests alone)
- [x] A yes counts for that download, pauses and restarts of the App included. A no leaves everything as it was
- [x] A download that began elsewhere and finds itself on a metered connection pauses and asks. With the App out of sight, its notification says so (Prepare seen on a device, the game by JVM tests)
- [x] The Saves' Sync never asks
- [x] In setup the Build starts as soon as Prepare is done, with no press. Once there is a game library, a Build waits for a press
- [x] A notification says that a Build is done, and one that it failed, when the App isn't in front. A Build the Player cancelled gives none. Pressing either opens the App at the right page
- [x] No permission is asked for that wasn't before; with notifications refused, everything else works
- [x] JVM tests for the decisions. On the Nova (done on the Thor Max): a Wi-Fi network marked as metered in Android's settings, and one Build with the App out of sight

## Comments

### 2026-12-23: built

**Built**

- **The question** is the core's `MeteredQuestion`: each run of a download asks it before every piece. While the answer is no, the download waits with no connection open, for a yes, a no or another connection. `GameDownload`, `Prepare` and `Download` ask through their device's `mayDownload(left)`. The App's `Metered` shows the question over whatever page the Launcher has, and the service's notification says that it waits
- **A yes** is kept in `files/game-download.txt`, `files/build/metered.txt` or `files/update-metered.txt`, for that download alone. **A no** pauses a game download that had changed something, takes back one that hadn't, and leaves Prepare and an update where they were
- **The Build in setup** is asked for together with the Prepare step (`SetupFlow.buildsByItself`), so what follows is the same as after a press. A no takes that back too (`GameBuild.unwant`)
- **The notifications** are the core's `BuildNotice`: done opens Home, failed the Builds page. `GameProcess.appInFront` tells the `:build` process whether the Launcher or the game is in front
- **The Sync** has no way to ask: nothing in `CloudSync` or `SaveSync` knows of the question

**Tests** (seam 1): `MeteredQuestionTest`, `BuildNoticeTest`, and more in `DownloadTest`, `PrepareTest`, `GameDownloadTest`, `SetupFlowTest` and `GameBuildTest`.

**On the Thor Max** (Android 13), in place of the Nova, which another ticket had: the test App (`-PtestApp`) with a dummy file for the game's program, so that setup began at Prepare. No game was played.

- Its Wi-Fi marked as metered with `cmd netpolicy`: setup asked, with 112 MB. "Not now" left no file and no Build asked for; "Try again" asked again, and so did the App opened anew
- Unmetered, it went on by itself out of sight. Marked metered again after 11 MB, it stopped there, and its notification said so. The App opened then asked with 100.5 MB. After the yes and a restart of the App it went on without a question
- The App was left while it prepared, with notifications refused: Prepare ended, the Build began 0.1 s later and was done after 5 min 15 s, 305 files, all out of sight
- With notifications allowed: "The Build is done" opened Home from the Builds page, and "The Build failed" (one file broken on purpose) opened the Builds page from Home. None came with the App in front, nor for a Build cancelled as the App was left

Afterwards the Wi-Fi's setting was as before, the test App uninstalled, and the device the same as the baseline.

**Not seen on a device:** the question before the game's own download or repair (it needs a signed-in account, and a repair could write to the owner's game files) and before an update of the App (a test build finds none). JVM tests cover the decisions; the App's own wiring of these two is only read. Nor a real mobile connection, or an Android version other than 13.

**Release notes:** no new permission and no new address. A new kind of notification, "The Build is over". Two small new files in the App's private folder and up to two more lines in `files/game-download.txt`; an older record is still read. When Android's answer about the connection is missing there is no connection, so nothing is downloaded (fails closed). A yes that can't be kept holds until the App ends, and is then asked for again.

**Open decisions (owner)**

- "The Build is done" and "The Build failed" make a sound, as Android's normal notifications do. The progress stays silent
- For the game, the question comes a moment after the press, once Steam has said how much is to come. A repair first checks the files that are there, which takes minutes, and asks only if something has to be downloaded. The sign-in to Steam and its list of files go over the metered connection before that
- The question has its focus on "Not now", since it can come up by itself while the Player presses A for something else
- A Player who never downloaded the game with the App (files put there by other means) was never asked for notifications, and so gets none about a Build

**Decided without asking**

- A download that waits goes on by itself when the connection is no longer metered, and the question goes from the screen
- The App opened again asks again if there was no answer, on whatever page it opens, Home too
- After a no, Prepare says so in setup with "Try again", and goes on by itself in setup once there is another connection
- Cutscenes switched on for a download that isn't over are asked about anew: the yes was to a smaller size
- With no connection at all nothing is asked: the download waits for one as before
- With the screen off the App isn't in front, so a Build's end is told
- A Build that ends while the game or the Launcher is in front gives no notification. Opening the App takes an unread one away
- A notification pressed while the game runs goes back to the game, as every other way into the App does
- Prepare that fails for another reason in setup leaves the Build asked for, so both go on when the App is opened again, also on Home

### 2026-12-23: the question by controller (ticket 28's run on the Thor Max)

Its focus is on "Not now", ring and all, and the press of A that led to it doesn't answer it. B and Android's Back each counted as no in the log, with nothing downloaded. A pressed on "Not now" wasn't seen: two tries over adb lost that press. The same dialog's A pressed only the focused button in ticket 28's questions.

### 2026-12-23: fixes after the review of the whole branch


`device-checks/home-check.sh` still expected setup to wait at the Build after Prepare. Where Prepare wasn't done before, it now takes the Build back while Prepare runs, so that none begins. **The script wasn't run:** to do at the end of the spec, or before a release.
