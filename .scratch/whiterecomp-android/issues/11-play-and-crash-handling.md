# 11: Play from Home, with crash handling

**What to build:** A game that ends badly leaves the **Player** on Home with an explanation, not on their device's home screen with nothing. The App notices how the last game ended: quit, crashed, stopped by Android, or a library that failed to load (today that reason is only in Android's log). Home then says what happened in a sentence, with **Try again** and the log's last lines to read.

**Stories:** 39, 40, 41, 43

**Blocked by:** 10 (The Launcher's Home)

**Status:** ready-for-agent

- [ ] A library that fails to load brings Home back with the loader's reason (proved with a broken library over adb)
- [ ] A game crash leaves the Launcher's process alive, and Home says so (proved with a test library that crashes on purpose, like `device-checks/test_game_library.c`)
- [ ] A normal quit from the Runtime's menu shows no message
- [ ] Android ending the game (low memory) is told apart from a crash where Android says so (`ApplicationExitInfo`, Android 11 and newer; without it, Android 10 gets the general message)
- [ ] The core decides which message fits which ending, with JVM tests
- [ ] The game starts and plays with the Nova's Wi-Fi off. (Wireless adb drops with it, so the owner tries this by hand)
- [ ] An achievement's in-game pop-up is seen, or the Runtime's log line for one is recorded, with where it keeps them
- [ ] The crash checks put the Nova's own game library back afterwards
