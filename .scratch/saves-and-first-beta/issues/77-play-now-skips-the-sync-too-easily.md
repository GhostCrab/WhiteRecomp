# 77: A second press on Play skips the Sync, and with it the question about a Conflict

**What a Player meets:** with the automatic Sync on, Play opens "Syncing your saves" with one button, "Play now", which has the focus. Pressing A twice, or once more out of impatience, starts the game before Steam was looked at. Nothing is lost by it: no Save is replaced under a running game, and a Save that changed on both sides is a Conflict afterwards. But the Player may go on in the older game without having been asked, which the question before Play is there to prevent (story 31).

**From:** the owner's first Play with the finished build, 2026-12-23, on the Thor Max. By the log, the window was open for 0.8 seconds, the game started, and the Sync said that it was cut short. The next one, during the game, did the rest.

**Blocked by:** None

**Status:** needs-triage

**Where:** `LauncherActivity.waitForSaves` (`ConfirmDialog.show` gives the focus to its last button).

**For the owner to decide:**

1. Leave it: whoever presses "Play now" wants to play now
2. "Play now" can be pressed only after a second or two, so that a double press doesn't count. The agent's suggestion: a Sync with nothing to do was over in about 3 seconds that day
3. The focus lies on nothing at first, so that the controller needs a deliberate move
