# Spec: Mods

Status: resolved (tickets 58 to 67, 2026-12-25; what waits for the owner stands unticked in 64, 66 and 67)

Vocabulary: `GLOSSARY.md` (**Mod**, **Save**, **Backup**, **Sync**, **Runtime**, **Upstream**, **Launcher**, **App storage**, **Player**). Decisions on record: ADR 0001 (nothing of Upstream's code in the App), ADR 0002 (hooks before patches, the touchpoints ledger). What Upstream does for each Mod and how the Runtime takes them in: `docs/upstream-mods.md`. It builds on v1's spec, `.scratch/whiterecomp-android/spec.md`, and on the Saves', `.scratch/saves-and-first-beta/spec.md`. The owner's answers behind it: `.scratch/whiterecomp-android/decisions-2026-12-23-metrics-second-screen-mods.md`.

## Problem Statement

On a PC, Upstream's launcher offers me a harder game, a randomized one, sharper textures and fonts, other character models, the right button pictures and players' translations. On my handheld there is none of that, although the **Runtime** in the **App** reads such changes as it does on a PC. What is missing is everything before that: nothing on the device unpacks a Mod, makes the changed files, or tells the game where they are. Some Mods can't be made on a handheld at all, since their authors' tools are Windows programs. Those I could make on my PC, but then I have a folder of 12.5 GB there and no way to tell the App about it.

I also worry about my game. A randomized run writes **Saves** that belong to that run. If one of them lands on Steam, it is in the way of the normal game on my PC.

## Solution

Settings gets a **Mods** page. Each Mod has a row that says what it does, whether it is ready, and has a switch.

**Made by the App itself:**

| Mod | What the Player gives |
|---|---|
| **Hard Mode:** what HARD on the title changes | nothing |
| **Randomizer:** the Crystarium, enemies, treasures, shops and more, shuffled from a seed | nothing |
| **Seventh Ark fixes:** comes along with the Airship option | nothing |
| **Better Button Icons** | the mod's file from Nexus |
| **HD Fonts and GUI** | the mod's file from Nexus |
| **Translation packs** | the pack |

**Made on a PC by Upstream's launcher and brought over:** HD Textures, HD Models+, Body Sculpting.

I pick a mod's file or folder, and the App tells which one it is. For those from the PC, I copy the finished folder over in any way I like and pick it, or a small program on the PC finds what the launcher made and sends it over the home network. The game's own files are never changed. Before the Randomizer changes anything, all my Saves are backed up, and while it is on, the automatic **Sync** pauses.

## User Stories

### The Mods page

1. As a Player, I want one page with all Mods, so that I see what there is and what is on.
2. As a Player, I want each Mod to say in a sentence what it does, so that I needn't look it up.
3. As a Player, I want each Mod to say what it still needs from me, so that I know what to do next.
4. As a Player, I want a way to a mod's own page on Nexus, so that I get the right file.
5. As a Player, I want to pick the file I downloaded and have the App tell which Mod it is, so that I can't put it in the wrong place.
6. As a Player who unpacked it already, I want to pick the folder instead, so that it works either way.
7. As a Player who picks something else, I want to be told what is wrong with it, so that I can get the right one.
8. As a Player, I want to switch a Mod off and on without giving its file again, so that comparing is easy.
9. As a Player, I want to remove a Mod and see how much space that frees, so that I can tidy up.
10. As a Player, I want to know before an import how much space it takes, so that my device doesn't fill up.
11. As a Player, I want an import to show how far it is, to go on with the screen off, and to be cancelled, so that a large one is no trouble.
12. As a Player, I want changes to count from the next start of the game, and the page to say so, so that I know when to expect them.
13. As a Player, I want the page to work by controller and by touch, so that it is like the rest of the App.

### My game stays whole

14. As a Player, I want the game's own files never changed, so that Repair, Steam's check and playing without Mods always work.
15. As a Player, I want several Mods on at the same time where they fit together, so that I needn't choose between sharp fonts and a translation.
16. As a Player, I want Mods made anew by themselves after a repair, an update of the game or a change of its place, so that they never fit an old one.
17. As a Player, I want to be asked when a Mod couldn't be made, whether to play without it, so that I never go on in a randomized run without its Randomizer.
18. As a Player, I want a game that won't start with a Mod to be playable again by switching it off, so that a bad file costs me nothing.

### Hard Mode

19. As a Player, I want to choose what HARD on the title changes, with ready-made choices from mild to everything, so that I get the challenge I want.
20. As a Player, I want each single change to be mine to set, such as enemies' HP or the time of a stagger, so that I can tune it.
21. As a Player, I want the page to say that HARD is picked with a new game on the title, so that I don't look for the effect in an old Save.

### Randomizer

22. As a Player, I want to switch it on with a new seed and a sensible choice, so that I can start at once.
23. As a Player, I want ready-made choices (Light, Standard, Chaos) and each of its 24 parts as a switch of its own, so that I decide how wild it gets.
24. As a Player, I want to type a seed and to copy mine, so that a friend and I play the same game.
25. As a Player, I want a seed to give the same game as in Upstream's launcher with the same choices, so that I can share with PC players too.
26. As a Player, I want a list of what moved where, that I open on purpose, so that I can look something up without spoiling the rest.
27. As a Player, I want to be told to begin a new game with it, so that I don't mix it into my normal one.
28. As a Player, I want all my Saves backed up by themselves before it is switched on or off, or its seed or parts change, so that my normal game is safe.
29. As a Player, I want the automatic Sync to pause while it is on, and the Saves page to say so, so that a randomized Save doesn't reach my PC by itself.
30. As a Player, I want "Send to Steam" to work all the same when I press it, so that the decision stays mine.
31. As a Player, I want it to stay exactly as it is in a run I have begun, also after an update of the App, so that my run doesn't change under me.

### Pictures, fonts and text

32. As a Player, I want the buttons in the game to look like those on my handheld, so that I don't have to translate.
33. As a Player, I want to choose Xbox or PlayStation pictures myself, so that it is right also when the App can't tell.
34. As a Player, I want sharp fonts and menus on a high-resolution screen, so that text looks as good as the picture.
35. As a Player, I want to install a translation pack and choose among several, so that I play in my language.
36. As a Player, I want a pack to switch the game to the language it is based on by itself, so that it shows at once.
37. As a Player who uses the Airship, I want the Seventh Ark's map and texts to be complete, so that the place makes sense.

### From my PC

38. As a Player with a PC, I want to make HD Textures, HD Models+ and Body Sculpting there with Upstream's launcher and use them on my handheld, so that I needn't do without them.
39. As a Player, I want to copy the finished folder over by USB, a card or the network and just pick it, so that I'm not bound to one way.
40. As a Player, I want a small program that finds what the launcher made and sends it, so that I needn't know which folder it is.
41. As a Player, I want to run it without installing anything and without developer mode on my handheld, so that it is as easy as it sounds.
42. As a Player, I want it to work over Wi-Fi and over a USB cable with a shared connection, so that I use the faster one.
43. As a Player, I want to confirm the connection with a code, so that nobody else on the network sends me something.
44. As a Player, I want a transfer that broke off to go on where it was, so that 12.5 GB don't start over.
45. As a Player, I want both sides to show how far it is and when it is done, so that I can walk away.
46. As a Player, I want every file checked when it arrives, so that no broken texture ends up in my game.
47. As a Player, I want to know when a Mod was made for the other voice language, so that I'm not left wondering why nothing changed.
48. As a Player with little free space, I want to be told before the transfer, so that it doesn't fail at the end.

### The fork owner

49. As the fork owner, I want nothing of a mod's or the game's files in the repo, a release or a shared log, so that we give away nothing that isn't ours.
50. As the fork owner, I want the App's own Mods compared with what Upstream's launcher makes from the same game and choices, so that we know they are right without playing through.
51. As the fork owner, I want everything we rely on in Upstream's formats in the ledger, so that a new release can't break it unnoticed.
52. As the fork owner, I want what a Mod costs in frames and memory measured on the Nova, so that the page can warn where it is needed.

## Implementation Decisions

### How the game gets them

- **The Runtime reads three folders,** each named by a line in its file: changed entries of the game's archives, HD files, and button pictures. It has no exception for Android in the code. The App prepares the folders and writes the lines; no hook and no new **Build** are needed.
- **Changed entries** lie beside the archive they belong to, as an extension that is read as if it were attached to the archive's end, with a list of files that points there. The Runtime takes such a pair only for an archive of exactly the size it was made for, and says in its log whether it did.
- **HD files** are of two kinds in one folder: whole archives in place of the game's (HD Textures), and pictures that are swapped by their contents (HD Fonts and GUI). Both can be there at once.
- **The game's own files are only ever read.**

### The core's modules

- **Mods:** one module that knows every Mod, what each needs, whether it is ready and on, what it takes in space, and which fit together. The page shows what it says.
- **ModImport:** tells a Mod by what is in the file or folder, never by its name, as Upstream's launcher does; checks it; and unpacks it to its place, first beside it and then moved, so that one cut short leaves nothing that looks whole.
- **GameArchive:** reads the game's list of files and single entries out of its archives, and writes a changed set as the Runtime wants it. Entries are read one by one: an archive has 1.5 GB, and the App's memory is small.
- **ModFiles:** makes the changed set for all Mods that are on, in one go: models from the PC, then translation, Seventh Ark, Randomizer. It keeps a record of what it was made from, and makes it anew only when that changed: the Mods and their choices, the archives' sizes and dates, HD Textures on or off. Both voice languages are made when both are there, as Upstream does.
- **The Randomizer, translation packs and the Seventh Ark fixes** each change tables or texts that ModFiles gives them. They are written anew in Java after Upstream's sources and their descriptions of the formats.

### When it is made

- **After a change on the page,** in the background with a notification, like the other long work of the App. **At Play** it is looked at again, and if something is missing, Play first makes it and says so.
- **Never while the game runs.** Changes made then wait for its end.
- **When it can't be made,** Play says what is wrong and offers to play without that Mod. With the Randomizer it says that the present Saves may belong to the randomized game.
- **The game's own list of what it took** is read from its log after the start. If a Mod that was on wasn't taken, the Mods page says so.

### Each Mod

- **Hard Mode** is the Runtime's own: HARD on the title works already, and without any setting it does what the ready-made choice "Hard" does. The page brings the seven changes and the ready-made choices of Upstream's launcher. Saves of a HARD game stay HARD. No files, and so the first Mod to come.
- **Randomizer:** the 24 parts, their strengths, the ready-made choices and the seed (eight characters, 0 to 9 and A to F) of Upstream's, and the same results for the same seed and choices. The version of its rules is kept with the run: when a later Upstream or App changes them, a run that has begun keeps the old ones, or the page says that it can't. The list of what moved is a page of its own behind a warning.
- **Randomizer and Saves:** each change of its switch, seed or parts first runs "Back up all", with the reason "before the Randomizer". If that fails, nothing is changed. While it is on, the automatic Sync pauses, Conflicts aren't asked about at Play, and the Saves page says why. Syncs the Player starts work as ever.
- **Better Button Icons:** one texture is cut out of each of the mod's two files. The choice is Automatic, Xbox or PlayStation. What "Automatic" shows on the two handhelds is looked at.
- **HD Fonts and GUI:** unpacked, and read by the Runtime. **The mod comes as a RAR archive,** which Android and Java don't open by themselves. The App reads it with a reader under a license that fits the App's; if none fits, the Player unpacks it on a PC and picks the folder, and the page says so.
- **Translation packs:** Upstream's own format. Several can be there, one is on. It sets the game's text to the language that the pack is based on, and puts the Player's choice back when it is switched off.
- **Seventh Ark fixes:** made when the Airship option is on. It has no switch of its own, as in Upstream's launcher.
- **HD Textures:** the finished folder with its marker. It goes on the storage where the game is, or, where that hasn't the room, on another (ticket 65), and is used from there. About 12.5 GB (measured on the folder that the launcher v0.0.43 made: 12,469,407,607 bytes, ticket 65; the launcher says 8).
- **HD Models+ and Body Sculpting:** the finished model files, a few for each character. The App puts them into the changed set. Where both change a character, Body Sculpting's come first, as in Upstream's. Which model is made is chosen on the PC; the page here has one switch each.

### From the PC

- **First the import of a folder, however it came:** the App looks for the launcher's markers and files in the folder that the Player picks, and in one called `WhiteRecomp Mods` at the top of the device's storage or its card, if Android lets it look there.
- **Then the small program for Windows.** One file that runs without an install. It finds the launcher's data folder by the launcher's own rules or lets the Player pick it, reads there where the game is, lists what is finished and how large it is, and sends what is ticked. It changes nothing on the PC.
- **The App waits, the PC calls.** The Mods page's "Receive from a PC" shows an address and a code and listens only while it is open or a transfer runs. The Player types them into the program, which also looks for the App by itself. That way round, Windows asks for no firewall exception, and a shared USB connection works like Wi-Fi.
- **What is accepted:** only with the code, only the kinds of files these Mods have, only into their own place. Each file has its size and SHA-256 with it, and one that is there already isn't sent again. The code is new each time.
- **Upstream's launcher isn't changed or controlled.** Making the Mods there is done by the Player.

## Testing Decisions

- **A good test checks external behaviour only:** what is on the storage and in the Runtime's file for given Mods and choices, not how it got there.
- **The seams are the two there are. No new one.**
- **Seam 1, the core behind its ports (JVM tests),** with small made-up archives, tables and mod files, never a real one:
  - telling the Mods apart, a wrong file, one cut short, too little space, an import again
  - the changed set: read back entry by entry, several Mods at once, their order, made anew when it must be and not otherwise
  - the Randomizer: each part on made-up tables, the same seed twice, the seed's writing; what must never change (key items, scripted enemies, the story's rewards)
  - translation packs: the game's text there and back with its codes, a pack with missing lines
  - Backups and Sync around the Randomizer, and a backup that fails
  - a transfer: broken off and gone on with, a wrong code, a wrong checksum, a file that has no business there
- **Against Upstream's own launcher, on the owner's PC:** the same game, seed and choices in both, and the entries compared unpacked, byte by byte. For the Randomizer with each ready-made choice and several seeds, for a translation pack, and for the Seventh Ark. A command of the PC module does the App's side. It isn't part of the repo's checks, since it needs the game's files, and its results stay on the PC.
- **Seam 2, the handhelds:** the Runtime's log says which Mods it took. By eye: button pictures, fonts, a translated menu, a model, a texture. HARD on the title, and a randomized new game up to its first treasure and battle. A whole transfer of HD Textures, broken off once. Frame rate and memory with HD Textures and HD Fonts on the Nova.
- **What only play shows,** such as whether a randomized game is fun or HARD is fair, is the owner's.
- **Prior art:** the core's tests of the Bundle's reader with its made-up bundles, of the downloads with resume, and of the Sync; the PC module's commands.

## Out of Scope

- **Downloading from Nexus.** It needs a login, and its rules are its own. The page has the links.
- **Running the mods' Windows tools on the device,** or making those three Mods without them.
- **The PC program for Linux and macOS,** and starting or steering Upstream's launcher from it.
- **Mods that Upstream's launcher doesn't know,** and a way to add any file to the game.
- **Exporting the game's text** to begin a translation. Upstream's launcher does that.
- **Taking out the originals that HD Textures replace,** which Upstream offers to save space.
- **HD cutscenes** and the PS3's cutscenes.
- **Changing Mods while the game runs,** from the Dock or the **Companion**.
- **Different Mods for different Saves.**
- **Syncing or backing up Mods.**

## Further Notes

**Corrected while writing this.** Three things were told to the owner otherwise before:

- "HD Fonts and GUI" comes as a RAR archive, so it is more than unpacking a ZIP
- HARD is already on the title in today's App. What is missing is only the choice of what it changes
- Over USB, the PC program needs the handheld to share its connection by cable. Copying the folder by USB works without the program

**Settled while writing this, for the owner to look over:**

1. "Back up all" runs before changes of the Randomizer alone. The other Mods change pictures or text, or, like HARD, a new game only
2. While the Randomizer is on, Play asks about no **Conflict** either, since nothing is synced
3. If a Mod can't be made, Play asks instead of starting without it
4. The Player types an address and a code into the PC program. The handhelds have no camera to scan one
5. HD Textures go on the storage where the game is, or on another where that one hasn't the room (ticket 65)
6. The Seventh Ark fixes come with the Airship option, without a row of their own
7. HD Models+ and Body Sculpting have one switch each here; which model or shape is chosen on the PC

**Needed from the owner,** when it is their turn: the files from Nexus (Better Button Icons 60, HD Fonts and GUI 67, HD Project 17, HD Models+ 11, Body Sculpting 19), each only for its own ticket. The agent sets up Upstream's launcher on the owner's PC in a folder of its own, which they agreed to.

**Upstream's code and going public.** The Randomizer with the same results, the Seventh Ark's texts and the translation's format follow Upstream's launcher sources closely, and those have no license. For the owner's own use that changes nothing. Before a public release it belongs into the message to ps4star (ticket 41), or these three stay out of it. The same goes for the names that the App took from those sources: Hard Mode's changes, strengths and ready-made choices (ticket 58), and the names of the character models' choices and their markers' forms (ticket 66).

**Space, on 2026-12-23:** the Nova has about 13 GB free inside and 20 GB on its card, the Thor Max 110 GB and 83 GB, the PC 548 GB. HD Textures fit on both, on the Nova's card more easily.

**Order.** After the Saves tickets, as the owner wants. The Randomizer needs "Back up all" (ticket 28) and the Conflicts (31); everything else depends on nothing outside. Hard Mode is the smallest step and brings the page. The tickets are 58 to 67, in `issues/` beside this file.

**Replaces in v1's spec:** "Mods in v1" being out of scope and "documented for later".
