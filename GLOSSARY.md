# WhiteRecomp Android

A fork of WhiteRecomp whose goal is a first-class Android **App** for FINAL FANTASY XIII, built beside the unchanged **Upstream** project.

## Language

**Upstream**:
The original project, `ps4star/WhiteRecomp`, and the release launchers it publishes; this fork pulls from it and never edits its files.
_Avoid_: original repo, mainline, the mirror

**Bundle**:
The packed **Runtime** and translated game code that each **Upstream** release launcher carries; the **App** fetches it from an **Upstream** release on the device and never redistributes it.
_Avoid_: bundle.bin (the file), sources, the package

**Runtime**:
**Upstream**'s closed C code the translated game runs on: graphics, sound, files, input and the Android glue; it reaches the device only inside the **Bundle**.
_Avoid_: engine, host, emulator

**Toolchain kit**:
The fork's own build of Clang and its linker for Android, published on the fork's releases and downloaded by the **App** to **Build** on the device.
_Avoid_: compiler (alone), NDK

**Translate**:
Turning the game's x86 executable into C with XRC; done by **Upstream**, never by this fork.
_Avoid_: recompile, decompile

**Build**:
Compiling the translated C and its runtime into the native game for one device; the only step of making the game that happens on the device.
_Avoid_: recompile, compile (alone), install

**Player**:
A person who installs the **App** on their device and plays their own copy of the game; what a Player can do, see or is asked for is the fork owner's decision.
_Avoid_: user, customer

**App**:
The installed Android application as a whole: the **Launcher**, the game and the **Dock**.
_Avoid_: APK (the file, not the application), launcher (for the whole)

**Launcher**:
The **App**'s screens before the game runs: Steam, download, **Build**, options and saves.
_Avoid_: frontend, setup (for the whole)

**Home**:
The **Launcher**'s first screen: the game's card, with one button for the **Player**'s next action (Set up, Download, **Build** or Play).
_Avoid_: main menu, start screen, home screen (Android's own)

**App storage**:
The **App**'s own folder on the device's shared storage: the recommended place for the game's files, which needs no permission and goes when the App is uninstalled. The other places are an SD card and a folder the **Player** picks.
_Avoid_: internal storage, app data, private folder (the App's other one, where the built game library lies)

**Shared save folder**:
`WhiteRecomp Saves` at the top of the device's storage, where the **Runtime** copies every save and from which it takes in newer ones; shared by every app built on the Runtime. Steam Cloud sync uses the game's own save folder, not this one.
_Avoid_: cloud folder, backup folder

**Save**:
One of the game's numbered saved games, told apart by its chapter, place, play time and date.
_Avoid_: slot (the number it has), save data, savegame

**Backup**:
A copy of one **Save** that the **App** keeps apart from the game: made by the **Player**, or by the App before it replaces a Save. It says why it was made, and never goes to Steam.
_Avoid_: replaced save, put-aside save, snapshot

**Sync**:
Bringing the **Saves** on the device and on Steam Cloud into step, by itself or at a press of the **Player**'s.
_Avoid_: upload, cloud backup

**Conflict**:
A **Save** that differs between the device and Steam where neither is simply the later state of the other: both changed since the last **Sync**, or there was none yet. The **Player** decides it, never the dates.
_Avoid_: collision, mismatch

**Operation**:
Something a controller's button does in the game: one of the game's own (Accept, Map), turbo, a booster's switch, or the **App**'s own, such as stepping through the **Metrics display**'s levels. Each has one button or none, and a button has one operation at most.
_Avoid_: action (Home's next action), function, binding, command (the game's battle commands)

**Dock**:
The drawer that slides in over the running game, with the game's frame rate, the device's numbers and four actions: pause, the **Metrics display**'s options, the **App**'s other options, and quit; with a second screen a fifth shows or hides the **Companion**. The game is paused only while the Dock is open.
_Avoid_: overlay, side panel, quick menu, HUD

**Companion**:
The pages that the **App** shows on a device's second screen while the game runs on the first: the battle, the party, quick actions and metrics.
_Avoid_: second launcher, DS view, bottom-screen app

**Metrics display**:
The frame rate and the device's numbers shown over the running game all the time, at a level of detail the **Player** picks. The **Dock** shows such numbers only while it is open.
_Avoid_: HUD (the game's own), overlay (alone), stats

**Mod**:
A change to the game's own data or pictures that somebody else made or a seed decides, put into the running game while the game's files stay as they are. Hard Mode, which the **Runtime** does by itself, is offered beside them.
_Avoid_: patch, booster (a switch of the **Runtime**'s that makes the game easier), hack

**Mod Sender**:
The fork's small program for Windows that finds the **Mods** and the **Smaller cutscenes** which **Upstream**'s Launcher finished on a PC and sends them to the **App** ("Receive from a PC"). It can make the missing **Smaller cutscenes** itself, with that Launcher's converter and FFmpeg.
_Avoid_: PC launcher, uploader, companion (the **Companion** is the second screen)

**Cutscene**:
One of the game's prerendered films, kept as a video file for each voice language. Scenes that the game draws itself while it runs are not meant.
_Avoid_: movie (**Upstream**'s word), FMV, video

**Smaller cutscene**:
A **Cutscene** made anew from the **Player**'s own original so that it takes less space, on the device or on a PC. It takes the original's place, and going back means downloading the original again.
_Avoid_: converted movie, compressed video, MP4 (the file's format)

**Shader pack**:
The game's shaders compiled ahead for one graphics driver on one device, so that nothing is missing from the picture while it is compiled. The **App** makes it from the **Player**'s own game files, and it can be thrown away and made again.
_Avoid_: shader cache (the driver's file inside it), pipelines, shader build (a **Build** makes the game)

**Combination**:
What the graphics driver compiles: a vertex and a pixel shader together with the settings they draw with. The **Runtime** knows one by hashes, without any code.
_Avoid_: pipeline (Vulkan's word, in the Runtime's code), shader (half of one)

**List from the game's files**:
All the **combinations** that the **App** can tell from the **Player**'s own game files, made on the device before the first preparing and again when the files change. With the **Starter list** and what the device has learned it says what a **Shader pack** is to hold.
_Avoid_: complete list (it isn't: some shaders' settings can't be told from the files), full list

**Starter list**:
The **combinations** known so far, which the **App** brings along so that the **Runtime** compiles them as the game loads their shaders. It belongs to no graphics driver, and isn't a **Shader pack**: nothing in it is compiled.
_Avoid_: seed list (the Runtime's word), shader list (alone: the device has one of its own)
