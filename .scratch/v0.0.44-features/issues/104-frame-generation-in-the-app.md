# 104: Frame generation in the App

**What to build:** A **Player** who owns Lossless Scaling on Steam presses one button, and the **App** gets the file it needs with the sign-in they already have. Then frame generation can be switched on: twice the frames on the screen.

**Blocked by:** 103 (Frame generation, tried by hand)

**Blocks:** None

**Status:** ready-for-agent

- [ ] A page says what it is, and that the Player needs their own Lossless Scaling, a paid program on Steam
- [ ] "Get it from your Steam" fetches the file with the sign-in that is there; without one, the button leads to the sign-in and goes on after it. No password is asked for a second time
- [ ] An account that doesn't own it is told so in a sentence, and so is a lost connection
- [ ] A file on the device can be picked instead, for a Player who isn't signed in. One that isn't it, or whose version lacks the shaders, is refused with a sentence that says which version to take
- [ ] **It comes from the Player's own Steam account and from nowhere else.** The App never shares it or puts it into a log, and the release check would refuse an APK that has it
- [ ] It can be fetched again, and a failed try leaves the file that is there
- [ ] "Frame generation" is an option on Settings and in the Dock, off by default, and counts at once
- [ ] Where it can't work the page says why: no file, the screen too slow for twice the frame rate, or the graphics driver
- [ ] The Metrics display and the Dock say the game's own frame rate, and that frames are made in between
- [ ] Removing the file switches it off
- [ ] The library's licenses stand with the App's others
- [ ] In a game Built before this, the row says that a new Build is needed
- [ ] Hook and JVM tests; on a handheld with the owner's file

Its items follow what 103 finds: read its Comments first.

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- ff9-recomp-android has such a page (the owner): "Get Lossless.dll from your Steam", or a file of the device
- The state can be read from the Runtime: not here, off, starting, on, the screen has no room, failed
- Its setup runs on a thread of its own, with ordinary frames meanwhile
