# 60: HD Fonts and GUI

**What to build:** The Player picks the mod's archive and gets sharp fonts and menus. The archive is large and a RAR, so the import learns to check the space, show how far it is, go on with the screen off, and be cancelled.

**Stories:** 10, 11, 34, 52

**Blocked by:** 59 (Better Button Icons, picked from a file)

**Blocks:** 65 (HD Textures from a folder)

**Status:** ready-for-agent

- [ ] First: a reader for RAR 5 whose license fits GPL-3.0-or-later and that runs on Android 10 and newer. libarchive's is the first to look at. Upstream's own reader has no license and isn't taken over. If none fits, only an unpacked folder or a ZIP of it is taken, and the page says how to make one
- [ ] Before it begins, the import says how much space it takes and what is free, and refuses with a sentence when it doesn't fit
- [ ] It runs with a notification and progress, goes on with the App out of sight and the screen off, and can be cancelled. A cancelled one or one that was cut short leaves nothing in use, and picking the file again goes on with what is whole
- [ ] Each file is checked against the archive's own checksum
- [ ] In the game, fonts and menus are the sharp ones; the log's line of the Runtime says how many it knows. Switched off, they are the game's own
- [ ] It works with Better Button Icons on at the same time
- [ ] On the Nova: memory and frame rate with it and without, in a menu, the field and a battle, by the frames check there is. A clear cost is said on the page
- [ ] JVM tests: space, cancelling, going on, a broken file
- [ ] The owner gets screenshots of the same menu with and without it

**From the owner:** the file of HD Fonts and GUI (Nexus 67). It never goes into the repo.
