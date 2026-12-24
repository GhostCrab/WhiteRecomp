# Spec: every shader ready before play

Status: ready-for-agent

Vocabulary: `GLOSSARY.md` (**Shader pack**, **Build**, **Runtime**, **Launcher**, **Home**, **Player**, **Bundle**). Decisions on record: ADR 0001 (nothing of Upstream's code in the App), ADR 0002 (hooks before patches, the touchpoints ledger), ADR 0004 (Turnip). It builds on v1's spec, `.scratch/whiterecomp-android/spec.md`. The owner's answers and what was found out: `.scratch/whiterecomp-android/decisions-2026-12-23-shaders.md`.

In this spec a **combination** is what the graphics driver compiles: a vertex and a pixel shader together with the settings they draw with (blending, depth, the shape of the data, anti-aliasing).

## Problem Statement

While I play, things pop in: an enemy, an effect or a piece of the scenery is missing for a moment and then there. It happens the first time I see something and never again, not even after a restart. So the game compiles its shaders while I play, and leaves out what isn't ready. Every new area and every new attack has it, which means the whole way through the game. Other ports I use build their shaders once before the first start and are done with it. Here I can't do that, and I don't even see what has been built, how large it is, or why it is all gone after I tried another graphics driver.

## Solution

The **Launcher** prepares **every shader in the game** before I play and keeps them as a **Shader pack**.

- **In setup** it comes right after the Build, with progress. I can skip it and play at once
- **Later** it comes by itself when I press Play and something is missing: after I changed the graphics driver or anti-aliasing, after an update that brings a new driver or knows more shaders. Only what is missing is made, and then the game starts
- **Each graphics driver has a pack of its own,** so that trying another and coming back costs nothing
- **A page in Settings** shows each pack with its size, how much of it is ready and when it was made. I can prepare what is missing, rebuild it, or purge it
- **What isn't prepared** pops in as now, or, if I prefer, the game waits a moment for it

The App makes the pack from my own game files on my device. It doesn't download any.

## User Stories

### Playing

1. As a Player, I want nothing to pop in because of a shader, in any chapter, so that the picture is whole the first time I see a place.
2. As a Player, I want this from the first minute of a new game, so that my first impression is the right one.
3. As a Player, I want no stutter in place of the pop-in, so that one fault isn't traded for another.
4. As a Player, I want the game to start about as fast as before, so that a large pack isn't paid for at every start.
5. As a Player on a handheld with less memory, I want the pack never to crowd out the game, so that it runs as well as before.

### Preparing

6. As a new Player, I want setup to go on from the Build into the shaders by itself, so that I can put the handheld down until all is done.
7. As a Player, I want to see how far it is and about how long it takes, so that I can decide whether to wait.
8. As a Player, I want to skip it and play at once, so that I'm never held up.
9. As a Player who skipped it, I want to be left in peace at the next Play, so that skipping once is enough.
10. As a Player who skipped it, I want to start it later from its page, so that skipping isn't for good.
11. As a Player, I want what is done to be kept when I leave, skip, or the battery runs out, so that the next time goes on from there.
12. As a Player, I want only what is missing to be made, so that a small change takes seconds.
13. As a Player, I want the game to start by itself once the shaders are ready, when I had pressed Play, so that I press once.
14. As a Player, I want no sound, no title and nothing of the game to be heard or seen meanwhile, so that it is clearly the App at work.
15. As a Player, I want my Saves and options untouched by it, so that it is safe at any time.
16. As a Player on a low battery, I want it to pause as the Build does, so that it doesn't drain the handheld.
17. As a Player with little free space, I want to be told before it begins, so that it doesn't fail at the end.
18. As a Player, I want one shader that the driver can't take not to stop all the others, so that a fault in a driver costs me one effect and not the feature.

### Changes

19. As a Player who changes the graphics driver, I want the shaders for the new one made before I play with it, so that I compare the drivers and not their first run.
20. As a Player who goes back to the first driver, I want its shaders still there, so that trying costs nothing.
21. As a Player who changes anti-aliasing or another option that needs other shaders, I want those made too, so that the option doesn't bring the pop-in back.
22. As a Player, I want the options page to say when a change means preparing shaders, so that I know why the next start takes longer.
23. As a Player who updated the App, I want new shaders or a new driver taken care of at the next Play, so that I needn't know about it.
24. As a Player with other character models from a **Mod**, I want their shaders prepared too, so that they don't pop in either.
25. As a Player who Built the game anew, I want the pack to stay where it still fits, so that a Build doesn't cost me the shaders.

### The page

26. As a Player, I want a page for the shaders in Settings, so that I can see and manage them.
27. As a Player, I want the size of each driver's pack, so that I know what takes up my space.
28. As a Player, I want to see how many are ready out of how many, so that I know whether I'm done.
29. As a Player, I want to see when a pack was made and for which driver version and options, so that I can tell an old one.
30. As a Player, I want "Prepare now", so that I can do it when it suits me and not when I want to play.
31. As a Player, I want "Rebuild", after being asked once, so that I can start over when something looks wrong.
32. As a Player, I want "Purge" for each driver by itself, so that I get the space back.
33. As a Player who purged a pack, I want to be told that Play will offer to make it again, so that I'm not surprised.
34. As a Player, I want what my device has learned to stay when I purge, so that a rebuild is complete.
35. As a Player, I want to choose whether something that isn't prepared pops in or makes the game wait, so that I get the fault I mind less.
36. As a Player, I want the page to be honest about how much of the game is covered, so that "ready" means what it says.
37. As a Player, I want the page to work by controller and by touch, so that it is like the rest of the App.

### The fork owner

38. As the fork owner, I want time, space and memory measured on both handhelds before the step is built, so that we know whether everything at once is realistic.
39. As the fork owner, I want a sure way to tell whether anything was missed, so that "every shader" is a fact and not a hope.
40. As the fork owner, I want nothing of the game's or Upstream's code in the App, the repo or a log, so that what we give away is ours.
41. As the fork owner, I want what we rely on in the Runtime and in the game's files in the ledger, so that a new release can't break it unnoticed.
42. As the fork owner, I want a shared log to say how many were ready and how many came new during play, so that a Player's report of pop-in explains itself.

## Implementation Decisions

### What the Runtime already does

- It makes each combination in the background when something first needs it, and leaves that thing out until then. A setting makes it wait up to so many milliseconds instead.
- It keeps a **list** of all combinations the game has needed: hashes of the two shaders and the settings, 272 bytes each. It holds no code, and belongs to no driver. When the game loads a shader, every listed combination whose two shaders are there is made at once.
- It takes a **second list, read only.** Upstream meant it for one recorded over a whole game, and ships none.
- It keeps the **driver's cache** with what was compiled, good for one driver version and chip only. With another driver it overwrites the file.
- All three files can be named in the game's settings file.
- It logs none of this in a Player's Build, which is made without its tools (found in ticket 68). What a log has to say about the lists, the App counts.
- **A listed combination can still come late** (measured in ticket 68): the game loads an area's shaders in the moment it draws them first, so with an empty driver's cache an area's first picture has as long a gap with a full list as without one. Only compiling before play closes it.

### Every shader, and how they are used

- **The shaders** are found in the Player's own game files: 127 vertex and 20,641 pixel shaders, as the Runtime gets them. The two of the known 457 pixel shaders that aren't there are probably the Runtime's own.
- **Which belong together** is in the files too: for every known pair, both lie in the same entry of an archive.
- **The settings they draw with** are the open part. The models' files have named blocks for each material, with as many blocks for vertex shaders, pixel shaders and parameters. So the settings are looked for there first, with the 1,287 known combinations as the proof: whatever rule is found has to give those.
- **Three sources make the complete list,** in this order: what the files say; for shaders whose settings can't be told (those that the game's own code sets), each setting that is likely by the rule of what similar ones use; and the recorded lists: a starter list that the App brings, and what this device has learned.
- **The complete list is made on the device** from the Player's files, with the models of a Mod if one is on. It is made again only when the files have changed.
- **"Every shader" is proved by the device's own list:** when the game is played after preparing and that list doesn't grow, nothing was missed. The Runtime writes down each one that was, so nobody has to watch for pop-in.

### Preparing

- **The game's library does the compiling,** since only the Runtime's own code turns the game's shaders into what the driver takes, and makes exactly what it will ask for later. It runs in the game's process in a mode of ours: it starts as far as its graphics, and a fork-owned hook gives it the shaders of the files, some at a time. Its own list and builders do the rest, and it saves the cache.
- **Over it lies a page of the App's** with the progress. No sound, no input, no Save read or written, no achievement, and the game's own start is never reached.
- **In batches:** after each, the cache is saved and what was made is written down. Being cut short costs at most one batch. If the memory runs low, the process ends and the next goes on.
- **All cores are used** for it, not the four small ones that the Runtime keeps for this in play.
- **When a batch ends the process,** the App tries it again in halves until the one shader is found, leaves that out, writes it down, and goes on.
- **It needs the App open and the screen on,** as far as is known. Leaving pauses it. If the first measurement shows that it works without a picture on the screen, it runs with a notification like the Build.
- **The battery** is treated as in a Build. The space it will need is checked before.

### The core's modules

- **GameShaders:** reads the shaders and what belongs together out of the game's archives, one entry at a time. The Mods need the same reading of archives; whichever comes first builds it, for both.
- **ShaderList:** puts the complete list together, writes it as the Runtime reads it, and says which part of it a device's options need.
- **ShaderPack:** for each driver, what there is, for which driver version, options and list, how much is missing, how large it is and when it was made. It decides whether Play has to prepare something, remembers a skip until something changes, and does purge and rebuild.
- **SetupFlow** gets a step after the Build. A Player who skips it counts as done with setup.

### Packs

- **A folder for each driver:** Turnip and the device's own. The game's settings file names the one in use before each start.
- **A pack fits** as long as the driver's version and chip are the same. With another version, everything in it is made again, and the old one goes when the new one is done.
- **Options that need other combinations:** anti-aliasing is one (353 of the 1,287). Which others do is found out in the first ticket. Only what the present options need is prepared; what an earlier choice needed stays in the pack.
- **A pack that exists already** from playing is taken over into the first one.
- **It lies in the App's private storage,** and goes when the App is uninstalled.
- **Purge** deletes a driver's pack. The lists stay: the starter list, the one made from the files, and what the device has learned.

### In the App

- **At Play:** if something is missing and wasn't skipped for the same state, the page with the progress comes up, with "Skip and play". Done, the game starts. With nothing missing, Play is as fast as now.
- **Home** has no new button. Its line says when shaders are waiting to be prepared.
- **The options page** marks the options that mean preparing shaders, and says so in the Dock too, where the change counts from the next start.
- **The Shaders page** is in Settings: a card for each driver with a pack, the four actions, and the choice "Something that isn't ready: appears when it is, or the game waits". Waiting is up to a tenth of a second for a frame. The first is the default.
- **As long as the complete list doesn't exist,** the page says "known so far", never "all".
- **The shared log** has the numbers of the pack, and how many combinations the last game added.

## Testing Decisions

- **A good test checks external behaviour only:** what is on the list, what is made, what the page and Play do for a given state.
- **The seams are the two there are. No new one.**
- **Seam 1, the core behind its ports (JVM tests),** with small made-up archives and shaders:
  - finding shaders, whole and cut short, and what belongs together
  - the list: written and read as the Runtime does it, the three sources put together, nothing twice, another version of the format
  - the pack: missing, partly there, another driver, another driver version, another option, a longer list, a Mod switched on
  - a skip that holds, and one that ends because something changed
  - batches: cut short, a shader that ends the process, too little space, a low battery
  - purge and rebuild, and that the lists stay
- **Against the truth, on the owner's PC:** a command of the PC module makes the complete list from the owner's game files and compares it with every recorded one. Each combination a handheld has ever needed has to be in it, but for the Runtime's own. The files and the lists stay out of the repo's checks.
- **Seam 2, the handhelds:**
  - first, with a small trial: time and size for a combination, on both drivers and both devices; what a large cache does to the game's start and its memory; how long the known ones take
  - the hook's own test, in seconds
  - **the walk:** pack and learned list put aside, the same way through an area with a copy of a Save, once unprepared and once prepared. Unprepared, the list grows; prepared, it doesn't. Once in chapter 1 and once each with the Saves of chapters 7 and 8, battles included
  - frame rate and memory with the whole pack, by the frames check there is
  - changing the driver, and back; anti-aliasing on; Home in the middle; the App ended in the middle
- **How it looks** is the owner's to say, in a chapter nobody has been to yet.
- **Prior art:** the core's tests of the Bundle's reader, of the Build with its pauses and of setup; the PC module's commands; the hooks' tests.

## Out of Scope

- **Downloading a finished pack** or sharing one: it fits one driver version and chip only.
- **Collecting other Players' lists.** That is for after the App is public, if it is still needed then.
- **The game's own loading of models and textures.** It pops in on a PC too, and no shader helps.
- **Preparing during play,** beyond what the Runtime does by itself.
- **Replacing or improving the game's shaders,** and effects such as those other apps offer.
- **Preparing for options that aren't in use.**
- **Other drivers than the two there are.**

## Further Notes

**Read before building:** `shaders` in `%LOCALAPPDATA%\whiterecomp\research-2026-12-23` on the owner's PC, outside the repo: the four lists of the handhelds, and the scripts that found the shaders in the game's files by the Runtime's hashes (`scan.py`, `zones.py`), tested guesses for the settings (`predict.py`) and looked at a model's blocks (`peek.py`). They run in seconds and only read.

**What the first measurement decides.** By the ratio of the known ones, the whole game may need some 40,000 combinations and 600 MB for each driver, a projection from chapter 1 alone. The Runtime reads the whole cache into memory at its start, and the Nova has about 4 GB free. If that is too much, these are the ways on, and the owner gets the numbers before one is taken: the pack in parts by chapter, with the game's start taking those around the present one; or the list alone for the whole game, compiled while an area loads, with the driver's cache for what was met. Both keep the promise as far as an area's loading time allows it.

**The owner, 2026-12-24:** everything that can be identified from the game itself is compiled on a fresh install, as if nothing had been played, and nothing is put first or split by chapter. So the first of the two ways above, the pack in parts by chapter, is off.

**If the settings can't be read from the files,** preparing the likely ones covers about half of what is needed by today's simplest rule, and better rules may do more. Then the recorded lists carry the rest, "every shader" isn't reached, and the owner decides whether that is enough.

**Settled while writing this, for the owner to look over:**

1. Whether everything was covered is judged by the list that the Runtime keeps: after preparing, it mustn't grow during play
2. Preparing uses all of the chip and may make the handheld warm, as the Build does. The battery rule is the Build's
3. A shader that a driver can't take is left out and named on the page; the others go on
4. "The game waits" means up to a tenth of a second for a frame. Upstream once had the same, and in one battle it cost over a second in all
5. The pack is in the App's private storage, also when the game is on the SD card
6. Until the complete list is there, the page says "known so far"

**Found out for this, on 2026-12-23:** the models' files have named blocks, counted in the first 64 KB of each of 1,010 files: 1,452 each for vertex shaders, pixel shaders and parameters, and 981 of another kind that may hold the settings. There are more further on in the files. This goes by the blocks' names alone; what is in them isn't known yet.

**Order.** The tickets are 68 to 74, in `issues/` beside this file. The owner moved the first, the starter list, ahead of the metrics' and the second screen's (after the Saves'); the others come after the other features. Reading the game's archives is shared with ticket 61 of the Mods: whichever comes first builds it for both.
