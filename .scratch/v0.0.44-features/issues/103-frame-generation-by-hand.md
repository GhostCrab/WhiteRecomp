# 103: Frame generation, tried by hand

**What to build:** An answer to whether frame generation works on the handhelds and is worth having: how it looks, what it costs. Nothing in the **App** changes for the **Player** yet. From ticket 93, whose features the owner took in whole on 2026-12-25.

**Blocked by:** None (can start immediately). It needs the owner's `Lossless.dll`, from Lossless Scaling, which they own: on 2026-12-25 it wasn't found in this PC's Steam folder

**Blocks:** 104 (Frame generation in the App)

**Status:** ready-for-agent

- [ ] The owner has put a copy of the file where the agent finds it. **It is a paid program's: it never goes into the repo, the APK or anywhere public**
- [ ] On the Nova the game finds the library in the **Bundle**'s files and the owner's file, and the log says that frames are made
- [ ] Tried with Turnip and with the device's own driver
- [ ] Measured at 60 fps on the 120 Hz screen, with and without, in the same place of the game: frames made and shown, the game's own frame rate, load, power and temperature, over at least ten minutes
- [ ] Looked at by the owner on a handheld: moving picture, HUD and text, a battle, and how the controls feel, since every frame shows a little later
- [ ] Whether it goes together with the Dock's Pause, the window lost and back (Home), cutscenes, the Metrics display's frame rate and VSync
- [ ] Comments say worth it or not, with the numbers; a no resolves 104 as `wontfix`, on the owner's word

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- The library is free software and is in the Bundle since v0.0.44, so it is on the device with every Build's files. The Runtime looks for it by name alone, where only an APK's own libraries are: a hook has to lead it to the Bundle's file, as the one for Turnip does
- The Player's file is taken from a path that a setting names
- The Nova's screen does 60 and 120 Hz. The Runtime asks for twice the game's rate; on a screen that stays at 60 Hz it makes frames only with a limit of 30 fps
- It needs three things of the graphics driver, and the log names what is missing
- Upstream hadn't run it on a real device at the release
