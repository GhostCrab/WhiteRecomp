# 104: Frame generation in the App

**What to build:** A **Player** who owns Lossless Scaling brings their copy of its file to the **App** once and switches frame generation on: twice the frames on the screen.

**Blocked by:** 103 (Frame generation, tried by hand)

**Blocks:** None

**Status:** ready-for-agent

- [ ] A page says what it is, that the Player needs their own copy of Lossless Scaling, a paid program on Steam, and where its file is found on a PC
- [ ] The file is picked on the device or comes from the PC over the **Mod Sender**, as other files do; one that isn't it is refused with a sentence
- [ ] **The App never downloads it, shares it or puts it into a log**, and the release check would refuse an APK that has it
- [ ] "Frame generation" is an option on Settings and in the Dock, off by default, and counts at once
- [ ] Where it can't work the page says why: no file, the screen too slow for twice the frame rate, or the graphics driver
- [ ] The Metrics display and the Dock say the game's own frame rate, and that frames are made in between
- [ ] Removing the file switches it off
- [ ] The library's licenses stand with the App's others
- [ ] In a game Built before this, the row says that a new Build is needed
- [ ] Hook and JVM tests; on a handheld with the owner's file

Its items follow what 103 finds: read its Comments first.

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- The state can be read from the Runtime: not here, off, starting, on, the screen has no room, failed
- Its setup runs on a thread of its own, with ordinary frames meanwhile
