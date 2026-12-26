# 103: Frame generation, tried by hand

**What to build:** An answer to whether frame generation works on the handhelds and is worth having: how it looks, what it costs. Nothing in the **App** changes for the **Player** yet. From ticket 93, whose features the owner took in whole on 2026-12-25.

**Blocked by:** None (can start immediately). The owner owns Lossless Scaling on Steam, and the file comes from there

**Blocks:** 104 (Frame generation in the App)

**Status:** ready-for-agent

- [ ] The core gets the one file `Lossless.dll` of Lossless Scaling (Steam app 993090) from Steam with the **Player**'s own sign-in, the one the game was downloaded with; no page for it yet. An account that doesn't own it is told so
- [ ] **It is a paid program's file: it stays in the App's private folder on the device,** and never goes into the repo, the APK, a log or anywhere public
- [ ] Which version is taken is decided by looking into the file: the first of Lossless Scaling's branches on Steam whose file has the shaders that the Bundle's library reads. Comments say which numbers those are
- [ ] JVM tests with a scripted Steam: owned, not owned, the first branch without the shaders, none with them, the connection lost halfway
- [ ] On the Nova the game finds the library in the **Bundle**'s files and the owner's file, and the log says that frames are made
- [ ] Tried with Turnip and with the device's own driver
- [ ] Measured at 60 fps on the 120 Hz screen, with and without, in the same place of the game: frames made and shown, the game's own frame rate, load, power and temperature, over at least ten minutes
- [ ] Looked at by the owner on a handheld: moving picture, HUD and text, a battle, and how the controls feel, since every frame shows a little later
- [ ] Whether it goes together with the Dock's Pause, the window lost and back (Home), cutscenes, the Metrics display's frame rate and VSync
- [ ] Comments say worth it or not, with the numbers; a no resolves 104 as `wontfix`, on the owner's word

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- The library is free software and is in the Bundle since v0.0.44, so it is on the device with every Build's files. The Runtime looks for it by name alone, where only an APK's own libraries are: a hook has to lead it to the Bundle's file, as the one for Turnip does
- The Player's file is taken from a path that a setting names
- **ff9-recomp-android does this already** (the owner; GPL-3.0, as our Steam code, which came from it): `FrameGen.java` has the branches and the look into the file, `SteamFiles.java` the download. Its order is public, `lsfg-vk`, `legacy_3.1`: newer releases of Lossless Scaling have moved shaders out of `Lossless.dll`, and in December 2026 public still had them. It passes over the depots for Steam China
- **Its check can't be taken as it is.** It looks for the resources 353 to 400, the shaders in Vulkan's form. Upstream's library translates those in Direct3D's form out of the same file, which have other numbers. The library's own loading says whether a file will do, with the reason
- Our way to Steam opens a depot by its number, in the public version alone, and asks whether an account owns an app. Finding the depot and naming a branch are new
- The Nova's screen does 60 and 120 Hz. The Runtime asks for twice the game's rate; on a screen that stays at 60 Hz it makes frames only with a limit of 30 fps
- It needs three things of the graphics driver, and the log names what is missing
- Upstream hadn't run it on a real device at the release
