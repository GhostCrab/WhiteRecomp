# 14: FPS and frame time in the Dock

**What to build:** The frame statistics hook: a fork-owned C file, linked in with `-Wl,--wrap`, that times each frame the game draws and gives FPS and frame time to the **Dock** through JNI (Java calling C). The function to wrap is the Runtime's `xrc_android_frame`, which `vk_d3d9.c` calls once for each frame it presents. The Dock's hook (`whiterecomp-android/game-hooks/dock.c`, ticket 13) wraps it already, for Pause, and a function can be wrapped once: the timing goes into that wrap, after the hold, so that a pause doesn't count as one long frame. The numbers go to the Dock the way its other calls go, as a native method of `GameActivity` that the hook registers.

**Stories:** 56, 59

**Blocked by:** 13 (The Dock, with the device's metrics). The owner wants 25 (The App's options while playing) first

**Status:** resolved

- [x] The hook is in `whiterecomp-android/game-hooks/`, compiled by the Build as the others are, and has its row in the touchpoints ledger
- [x] Above the other numbers (the owner's choice, ticket 13), the Dock shows FPS, in lines of the core's `DeviceMetrics`, the average frame time and the worst of the last second
- [x] Its numbers agree with the Runtime's own 30-second log lines, to within 0.5 fps, in the same stretch of play on the Nova
- [x] Costs nothing that can be measured: the 30-second windows with and without the hook differ by no more than two runs without it do. Measured by `device-checks/frames-check.sh`, in both orders: in ticket 13 the run with the Dock always came second and had about a tenth more frames over 20 ms, which may be the hook or the warmer device
- [x] A game library built without the hook still starts, and the Dock leaves the FPS lines out
- [x] The hook alone has a test on the device in seconds, as `turnip-hook-check.sh` does for Turnip's, and `on-device-build.sh` fails if the wrapped function is gone from the Runtime

## Comments

### 2026-12-22: built (ticket 14)

**What was built**

- **Two lines at the top of the Dock:** "FPS 59.9" and "Frame time 16.7 ms · worst 18.2 ms", over the last second and new every half second, as the other numbers are
- **The hook** (`game-hooks/frames.c`): the game's main thread writes down when each frame came, and nothing is counted until the Dock asks. `dock.c`'s wrap of `xrc_android_frame` calls it after the hold
- **The game's own clock:** measuring after the hold wasn't enough, as the ticket had it, since the time from the frame before would still have the pause in it. The hook takes the clock that stands still during a pause
- **`on-device-build.sh`** fails when the Runtime no longer calls `xrc_android_frame` from another file. With the function gone, the link fails as well

**Tests and their seams**

- **Seam 1:** three more in `DeviceMetricsTest`, and its test of all the lines
- **Seam 2, on the Nova (passed):** `dock-check.sh --hook`, with two new cases: the count with a pause in it, and an App that doesn't know the numbers
- **Against the fake device:** a Runtime without the call fails its check
- **Updated, not run:** `dock-check.sh --game` looks for the two lines

**The same numbers as the Runtime's log** (Retroid Pocket Nova, the owner's newest save standing in the field, a limit of 120 fps, one window of 30 s with the Dock open): the Dock's 58 readings average 110.7 fps, the log says 110.5. The worst frame is 11.5 ms in both. An App that logged every reading was used for this, and not kept

**What it costs** (`frames-check.sh` on the Nova: four runs of 60 s each time, standing in the field, 60 fps). All eight runs had 59.9 fps, the main thread at 82 %, the GPU at 49 to 50 % and no frame over 34 ms. Frames over 20 ms:

| | Without the hook | With it | The difference, and what the runs without it differ by |
|---|---|---|---|
| A B B A | 256, 224 | 336, 273 | 64 more, against 32 |
| B A A B | 257, 279 | 266, 271 | none, against 22 |
| All eight | 254 on average | 287 on average | 33 more, against 55 |

The first four alone would have failed this item, so they were repeated in the other order. Over all eight, the difference is within what the runs without the hook differ by. Timed alone on the Nova, in a small program of its own, the hook takes about 60 ns a frame

**A game library from before the hook** (ticket 25's) starts, and the Dock shows its other numbers without these lines

**Review fixes**

- **Spec:** a reading in the very moment a pause ends could have shown an older worst frame
- **Standards:** the README's list of hooks, headers and comments that were stale or could be misread, `DeviceReadings` reading the device alone again, and wide limits in the hook's test, for a busy device
- **Left as it is:** two functions of `dock.c` read the two halves of the held time in the same order. One gives a time that stands exactly still, the other takes from the Runtime's

**Release notes**

- **A new Build is needed** for the two lines. A game Built before has the Dock without them
- **No new permission, network endpoint or storage change. The pinned Upstream release and the Toolchain kit are unchanged**
- **New failures:** none but the lines missing. Nothing is exposed

**Open decisions (owner)**

1. **The wording:** one line for FPS and one for frame time, with "worst" for the longest frame of the last second. A screenshot was sent while it was built
2. **Paused, both lines keep what they said last,** while the device's numbers go on. After Home and back they include the few frames drawn for the new window. Or should they say nothing while paused?

**Decided without asking**

- **One digit after the point,** as the Runtime's log has it
- **A game that stands still shows it:** a frame more than 0.1 s in coming counts before it is there, so the FPS falls and "worst" grows, past a second too
- **At very high rates** the numbers are over the last 512 frames
- **No ADR and no new glossary term:** the Dock's entry names the frame rate

### 2026-12-22: open decisions settled

**The owner decided**

1. **The wording stays:** "FPS", and "Frame time" with "worst" for the longest frame of the last second. Confirmed
2. **Paused, both lines keep what they said last.** Confirmed

**Decided without asking**

- **No new glossary term and no ADR:** both are easy to change later

### 2026-12-22: retro

- **`quit_from_dock` waits for a new line of the log** after each Start + Select. With the Dock open already, it could take the old "is open" for the answer and press into a closing Dock: the likely cause of a quit that missed once, by the code. `play.sh` says so when the game didn't quit
- **`frames-check.sh` says when four runs don't decide it,** and judges a second time together with the first (`EARLIER`, `ORDER=BAAB`). On this ticket's own two outputs it says "not decided", then "within what chance does"
- **`game-start-check.sh` ends at a manifest it can't read,** and says what the SDK's folder held. One CI run (ticket 25's retro) failed there once, and its log didn't show why. The cause isn't known
- **No more counts of the hooks in prose:** both were out of date. The fake-device tests count the fake Bundle's sources themselves
