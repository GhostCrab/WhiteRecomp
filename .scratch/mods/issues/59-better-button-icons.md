# 59: Better Button Icons, picked from a file

**What to build:** The Player picks the mod's file, the App tells which Mod it is, and the game shows Xbox or PlayStation buttons. It is the first Mod that comes from a file, so picking, recognizing, switching off and removing come with it.

**Stories:** 3 to 9, 14, 18, 32, 33

**Blocked by:** 58 (The Mods page, with Hard Mode)

**Blocks:** 60 (HD Fonts and GUI), 62 (Translation packs)

**Status:** resolved

- [x] "Add a mod" opens Android's picker for a file, or for a folder that was unpacked before. No permission is asked for *(Nova: the zip picked from Download, and an unpacked folder `wr59-unpacked` picked with Android's "Use this folder"; the App asked for no permission)*
- [x] The Mod is told by what is in it, never by its name. Something else gets a sentence saying what it is or isn't, a known Mod that has no ticket yet included *(`ModImportTest.itIsToldByWhatIsInItWhateverItIsCalled`, `somethingElseGetsASentenceAboutWhatItIs`; only the right file was picked on the Nova)*
- [x] The row says what is missing, has a link to the mod's page on Nexus, and after the import a switch and "Remove" with the space it frees *(Nova: "Needs its file" with the sentence, then the switch, the choice and "Remove (frees 0.3 MB)", used. "Its page on Nexus" was not pressed)*
- [x] The icons are cut out of the mod's two files as Upstream's launcher does it, and checked in the same way. An import cut short leaves nothing that looks whole *(Nova: the mod's own file, the pictures seen in the game; `ModImportTest`)*
- [x] Automatic, Xbox or PlayStation. What Automatic shows on both handhelds is looked at and said in Comments; if it is wrong there, the default is the right one of the other two *(Automatic shows PlayStation buttons on both handhelds, though both pads are named "Xbox Wireless Controller", so Xbox is the default; see Comments)*
- [x] In the game the buttons are the chosen ones. Switched off, they are the game's own. The game's files are untouched *(Nova, the title's list of saves: Xbox, PlayStation, and switched off the game's own; screenshots. The App writes only into its `Mods` folder and `ff13.cfg`)*
- [x] JVM tests with made-up files: telling Mods apart, a wrong file, one cut short, an import again, removing *(`ModImportTest`, `ButtonIconsTest`)*
- [x] The ledger has its row. The owner gets a screenshot of the game with each kind *(the row "Better Button Icons"; `59-xbox.png`, `59-playstation.png`, `59-mod-page.png`, `59-proof-made-picture.png` in the run's screenshots)*

**From the owner:** the file of Better Button Icons (Nexus 60, version 2.0). It never goes into the repo.

## Comments

**The proof that the Runtime takes `XRC_BUTTON_ICONS` on Android** (Nova, 2026-12-24, before anything was built): two made 256x128 A8R8G8B8 pictures in a folder of the App's on shared storage, the folder and `XRC_FORCE_BUTTONS=ps` in `ff13.cfg`, a loaded Save, the Map screen: the game drew the made pattern where its button prompts are ("Current position", "Zoom"). The log: "xrc: button icons: on (", "forced: PlayStation buttons", "the controller pictures (texture ...)", "xrc: hd textures: loaded button_ps (256x128, 1 levels)". No hook and no new Build. Screenshot `59-proof-made-picture.png`.

**For the tickets that build on this**

- A Mod from a file: an `ImportedMod` in the core (`ButtonIcons`), a recognizer (`ModKind`, such as `ButtonIconsKind`) with its line in `ModImport.KINDS`, and one line in `Mods.of`. Its page is `ImportedModSection`, which a choice of its own extends (`ButtonIconsSection`, a line in `ModsPane.section`). Take the Mod's line out of `LaterMods`.
- A recognizer looks at `ModSource.items()` (names, sizes) and throws `ModRefused` with a sentence; it unpacks through `ModStaging.write`, which holds every name inside the folder and all files together within the bytes that `Found` named.
- `ModSource`: a ZIP from a channel (`ZipSource`, no ZIP64), a folder on a path (`ModSource.folder`), Android's picker (`PickedMod`). A RAR reader for 60 is one more of these, told by its first bytes in `ModSource.file`.
- **Where imported files lie:** `Android/data/io.whiterecomp.android/files/Mods/<folder>` on the storage where the game is (`ModFolders.places`), which needs no permission. A Mod left on another storage by a move of the game is still found and used there. For 60 and 65: `XRC_HD_DIR` can be `Mods/hd` with `hd_textures/` in it; `ModImport.add` puts one folder in place whole, so two Mods sharing `hd` need their own swap of their own part, and a move of the game doesn't bring `Mods` along.
- The long work is `ImportService` (a `WorkService`: progress, Cancel, wake lock, pause on a low battery, a notification with the App out of sight). What must not run beside it asks `ImportService.running()` or `toldToWait`; what it must not run beside is `DeviceMods.busy`.
- A large `installed()` or size for 60 must not walk thousands of files on the screen's thread: the two button pictures are looked at by their two sizes.
- `ModImport.size` says small sizes ("0.3 MB").

**Claims, each with its test**

- Cut off at any moment, never in use and never looking whole: `ModImportTest.anImportCutOffAtAnyMomentLeavesNothingThatLooksWhole`, `aZipCutShortIsNeverInUse`, `whatAKilledImportLeftIsNeverInUseAndGoesWithTheNext`, `anImportAgainThatFailsKeepsTheOneThatWasThere`, `ButtonIconsTest.aFolderThatIsNotWholeIsNotInUse`.
- An archive writes nothing outside its place (`..`, absolute names, backslashes, drive letters, links) nor more than was checked for: `anArchiveWithAWayOutIsRefusedWhole`, `anArchiveWithALinkIsRefused`, `aZipThatLiesAboutItsSizesWritesNoMoreThanWasChecked`, `noFileIsWrittenOutsideItsPlaceOrBeyondItsSize`.
- Nothing imported beside a game, a Build, a preparing of shaders or an update: `nothingIsImportedOrRemovedBesideAGameOrOtherWork`, `workThatBeganDuringTheImportKeepsItOutOfItsPlace`, `theWorkThatShutsAnImportOutIsNamed`. The other direction (Play, Build, shaders, download, move asking `ImportService`) has no JVM test: unchecked.
- Switched off or removed, the settings are as before: `ButtonIconsTest.switchedOffOrRemovedTheFileIsAsItWasBefore`.
- No large reading on the screen's thread: the picked file is looked at and unpacked on threads of their own; the page and Play stat two files. Unchecked by a test.

**Decided without asking**

- "Add a mod" is one button that asks "A file" or "A folder"; a question then names the Mod and its size before it is added.
- An import switches the Mod on, as Upstream's does.
- The choice Automatic, Xbox, PlayStation steps through at a press; a new import is Xbox.
- A RAR, and the mods of later tickets, are told and refused with a sentence.
- A ZIP with any unsafe name is refused whole.

**Open decisions (owner)**

- The words and layout are plain, from the App's own parts; the design round may change them.

**On the Nova** (2026-12-24, debug APK of this branch, the owner's newest Save shown in the list and loaded, never written)

- The pad is named "Xbox Wireless Controller" (vendor 2022, product 3002). **Automatic shows PlayStation buttons there**, which is wrong for it: the Runtime takes any name with "Wireless Controller" in it for a PlayStation one (`kind_by_name` in `hle_dinput.c`). So the App chooses **Xbox** until the Player says otherwise (`ButtonIconsTest.importedItIsOnAndTheRuntimeIsGivenItsFolder`); Automatic stays to be picked.
- Where prompts show: the title's list of saves (OK, Close, Delete; the face buttons) and the menu's Map (the sticks). The menu's other pages show none.
- Switched off, `ff13.cfg` had the lines it had before the import, and the game drew keyboard keys in that place: the game's own setting on this device, which the Mod's line overrides for as long as it is on.
- Removed through the page: the folder was gone. `screen_not_held_up` passed after the page.
- Unseen on a device: the progress bar, Cancel and the notification (the import takes under a second), the refusals of Play, a Build and the shaders beside an import, and the question for a wrong file.

**To do on the Thor Max** (1920x1080): add the Mod there (Settings, Mods, "Add a mod", its ZIP in Download), set "Buttons" to Automatic, then from `whiterecomp-android/`:

    bash device-checks/play.sh start:WHITERECOMP_METRICS=off wait:8 pad:START wait:2 pad:START wait:3 pad:A wait:4 shot log:'button icons:' quit

The shot is the list of saves; the log says "PlayStation buttons" or "Xbox 360 buttons". Afterwards set "Buttons" back to Xbox, or remove the Mod. If Automatic is right there it changes nothing: the default stays Xbox, which is right on the Nova.

**Open decisions (owner), from the handheld**

- The default is Xbox, not Automatic (above).
- Without the Mod a handheld shows keyboard keys in the game's prompts. `XRC_FORCE_BUTTONS=generic` would show the game's own controller pictures and needs no file: not built.

**On the Thor Max** (2026-12-24, the App of `ticket-63`, the game and so the Mod on the card)

- The ZIP was picked from Download, the App named Better Button Icons and added it. "Buttons" was set to Automatic: the list of saves showed PlayStation buttons (cross, circle, triangle; `59-thor-automatic.png`), and the log said "button icons: PlayStation buttons". The pad is named "Xbox Wireless Controller" there too. The default stays Xbox.
- With the Seventh Ark's changed set made and removed beside it (Airship on, Play, Airship off, Play) the imported Mod stayed, also a copy of it on the internal storage, where the set lies.
- "Buttons" back to Xbox, the Mod removed through the page, the ZIP removed from Download, `ff13.cfg` as before.

### From the review of the branch (2026-12-24)

- The icons that the game's log shows as not loaded, or not named by a game that drew, are said on the page: `FolderTakenTest`; no handheld has shown it.
- A removal or a replacing cut off leaves the Mod as before or as after, never half: `ModCutTest`.
