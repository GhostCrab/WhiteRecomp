# Spec: Smaller cutscenes

Status: resolved (tickets 80 to 88 and 105, 2026-12-29; the full runs of 86 and 88 were left out; all English ones in Good, made on the Thor Max by the owner: 65 minutes, 7.97 GB)

Vocabulary: `GLOSSARY.md` (**Cutscene**, **Smaller cutscene**, **Build**, **Bundle**, **Runtime**, **Upstream**, **App storage**, **Player**). Decisions on record: ADR 0001 (nothing of Upstream's code in the App), ADR 0002 (hooks before patches, the touchpoints ledger). The owner's answers behind it, with the facts found: `decisions-2026-12-24.md` beside this file. It builds on v1's spec, `.scratch/whiterecomp-android/spec.md` (the download and Repair), on the shaders', `.scratch/shaders/spec.md` (the game's library at work without being played), and on the Mods', `.scratch/mods/spec.md` (the PC program).

## Problem Statement

The game's **cutscenes** are more than two thirds of its size: 43 GB beside 19 GB for everything else. On my handheld I can have all of them or none. With all of them the game doesn't fit on a small device, and with none I miss the story. Half of the 43 GB is for a voice language that I never hear, and I can't take cutscenes away again once I have them.

**Upstream**'s launcher makes them smaller on a PC, but its Android app takes only what was converted before. Mine was made without that step, and all it said about it was a line in a log: the game went on where each cutscene should have been.

## Solution

Where the App asked "Include cutscenes" there are three choices:

| Choice | What I get | Space, one language |
|---|---|---|
| **Original** | the game's own files, in the language of my voices | about 21 GB |
| **Smaller** | the cutscenes in the language of my voices made anew, in the quality I pick | about 8 GB (Good) or 5 GB (Smallest) |
| **None** | the game goes on where a cutscene would be | none |

With **Smaller** the handheld does the work by itself after the **Build** and the shaders. It takes one file at a time: download, convert, check, delete the original. So it never needs the room for all of them. I can play meanwhile, and a cutscene that isn't ready is skipped.

With a PC I can have that done there instead. A small program converts the cutscenes from the game on my PC and sends them over the home network, and the handheld downloads none.

## User Stories

### Choosing

1. As a Player, I want to choose between original, smaller and no cutscenes, so that the game fits on my device without losing its story.
2. As a Player, I want Smaller to be chosen for me when it fits, so that I needn't know about any of this.
3. As a Player, I want to see for each choice how much is downloaded and how much space it takes in the end, so that I'm not surprised by either.
4. As a Player with little space, I want to be told before it begins that something won't fit, so that it doesn't fail halfway.
5. As a Player, I want at most two levels of quality with plain names, so that I needn't understand bit rates.
6. As a Player, I want the pictures of both levels to have been looked at on a handheld, so that neither is a bad choice.
7. As a Player, I want only the cutscenes of my voice language to be downloaded, so that half of the 43 GB is never fetched.
8. As a Player who wants both languages, I want to add the other one's originals, so that I can switch.
9. As a Player with Japanese voices, I want the same choices as with English ones, so that my language costs me nothing. *(Before 2026-12-28: to be told that Smaller is there for English only. Ticket 105)*

### On the handheld

10. As a new Player, I want setup to go on into the cutscenes by itself after the shaders, so that I can put the handheld down.
11. As a Player, I want to play as soon as the game is Built, so that I don't wait for the cutscenes.
12. As a Player, I want converting to pause by itself while I play and to go on afterwards, so that the game runs as well as ever.
13. As a Player, I want a cutscene that isn't ready to be skipped cleanly, so that the game never stops at a black picture.
14. As a Player, I want Home to say how many cutscenes are ready, so that I can decide to wait before I begin the story.
15. As a Player, I want it to go on with the screen off and to show a notification with its progress, so that I needn't keep the App open.
16. As a Player, I want to pause it and go on later, so that I decide when my device gets warm.
17. As a Player, I want it to go on where it was after the App, the device or the connection ended, so that nothing is done twice.
18. As a Player on a low battery, I want it to pause as the Build does, so that it doesn't drain the handheld.
19. As a Player on mobile data, I want to be asked once, with the whole amount that will be downloaded, so that it costs me nothing unexpected.
20. As a Player, I want each original deleted only after its smaller cutscene was checked, so that I never lose one to a failure.
21. As a Player, I want a cutscene that can't be converted to be named and the others to go on, so that one failure doesn't stop everything.
22. As a Player, I want a notification when all are done, so that I know without looking.

### How they play

23. As a Player, I want smaller cutscenes to play at full speed with sound in step, so that they are as good as the originals to watch.
24. As a Player, I want their colors to be those of the originals, so that dark scenes stay readable.
25. As a Player, I want every scene of a file to play and not only its first, so that no part of the story is missing.
26. As a Player, I want subtitles to fit the pictures, so that I can follow them.
27. As a Player with headphones or a dock, I want the surround sound kept, so that nothing is lost there.
28. As a Player, I want pause, skip and the cutscene options to work as with the originals, so that I notice no difference.

### Changing my mind

29. As a Player who has the originals already, I want "Make smaller" in Settings, so that I get the space back without downloading again.
30. As a Player, I want it to say that going back to the originals means downloading them, so that I decide knowingly.
31. As a Player, I want originals that aren't converted yet to keep playing meanwhile, so that nothing is missing in between.
32. As a Player, I want choosing None to delete the cutscenes after a question that names the space, so that I can make room.
33. As a Player, I want to go from Smaller to Original or to the other quality, so that no choice is for ever.
34. As a Player who switches the voices, I want the option to say when that language's cutscenes aren't there and offer to get them, so that I'm not left wondering.
35. As a Player who switches the voices, I want to be asked whether the other language's cutscenes can go, so that I don't keep both by accident.
36. As a Player, I want Repair to leave good smaller cutscenes alone, so that it doesn't download 21 GB.
37. As a Player, I want Repair to make only a damaged one again, so that it is quickly over.
38. As a Player, I want moving the game to another place to take the cutscenes along, so that I needn't make them again.
39. As a Player who has the App already, I want an update to leave my cutscenes as they are, so that nothing is deleted or downloaded without my press.

### From my PC

40. As a Player with a PC, I want my PC to convert the cutscenes and send them, so that the handheld downloads and converts nothing.
41. As a Player, I want to say in setup "I'll send them from my PC", so that the download isn't begun in the first place.
42. As a Player, I want the program to find the game and the tools it needs on my PC, so that I needn't pick folders.
43. As a Player without the tools, I want it to say which to download, from where, and what to press, so that I get there alone.
44. As a Player, I want it to know the quality chosen on my handheld when it connects, so that I only press Start.
45. As a Player, I want to change that in the program, so that I can decide there too.
46. As a Player who ran Upstream's Convert Movies already, I want those files sent as they are, so that nothing is converted twice.
47. As a Player, I want my PC's game folder left as it is, so that Steam and Upstream's launcher keep working.
48. As a Player, I want the program to need little space on the PC and to tidy up after itself, so that it leaves nothing behind.
49. As a Player, I want converting and sending to go on after a break, so that hours of work aren't lost.
50. As a Player, I want both sides to show how far it is, so that I can walk away.
51. As a Player, I want what arrives to be checked before it is used, so that no broken cutscene ends up in my game.

### The fork owner

52. As the fork owner, I want the way on the handheld tried out first, with figures, so that nothing is built on a guess.
53. As the fork owner, I want sample clips of the quality levels to look at, so that I pick them by eye.
54. As the fork owner, I want nothing of the game's cutscenes in the repo, a release or a shared log, and neither converter nor encoder of others' in what we give away, so that we distribute nothing that isn't ours.
55. As the fork owner, I want what we rely on in Upstream's code in the ledger, so that a new release can't break it unnoticed.

## Implementation Decisions

### What the Runtime already does

- **It plays MP4s on Android** through the system's own decoder. For each cutscene it looks for an MP4 with the original file's name, and with the scene's place in the file added for all but the first.
- **A file holds several cutscenes:** the 18 English files hold 106. An original that was cut down to its first 4 KB, the stand-in, still says where the first is. The others are found only by a small **index** beside it, a text line for each scene with its place, number of frames, size and rate. Without the index 88 of the 106 are skipped although their MP4s are there. Seen on the Nova with the first cutscene of a new game, the second of its file (ticket 80).
- **It chooses for each cutscene.** One player is tried first and the other if that has nothing. With the MP4 player first, a cutscene plays from its MP4, from its original where that is whole, or is skipped. **It is skipped cleanly only with the index:** without it the game stands on black for as long as the scene lasts, 3.6 minutes at the start of a new game (ticket 80). So a stand-in always gets its index, also with None.
- **So no change to playing is needed:** the App puts the right files in place and writes the one line that says which player comes first.

### What a smaller cutscene is

- H.264, 8 bits, 4:2:0, 1280x720 at the original's rate and with its exact number of frames; the original's 16 lines of padding are cut off. BT.601 in limited range, which the Runtime expects: the originals are full range and are converted.
- Sound in AAC, 5.1, from the original's four tracks (left and right, center, bass, back left and right).
- **Never larger than 1280x720.** All originals have that size, so the device's screen decides nothing.
- **Two levels, Good and Smallest; Good is the default** (the owner, 2026-12-28, after the trial's clips). Each has an average rate, a bound on how coarse a picture may get, and a value for the PC that looks like it:

  | Level | On the handheld (`smaller.c`'s request) | On the PC (Upstream's converter) | All cutscenes of one language |
  |---|---|---|---|
  | **Good** | `rate=4500000`, `coarsest=26` | `--crf 20` | about 8 GB |
  | **Smallest** | `rate=2000000`, `coarsest=30` | `--crf 25` | about 5 GB |

- **H.264 stays, not H.265.** Tried once (ticket 81): H.265 plays through the Runtime as it is on the Nova, not tried on the Thor Max, and saves about a quarter at the same look. The owner decided for H.264 (2026-12-29).

### Converting on the handheld

- **The game's own library decodes,** since the decoder for these files is the game's own, translated, and part of the Build. So converting needs a Build. It runs as the preparing of shaders does: in a process of its own, in a mode of ours that a request file starts, by a fork-owned hook. It never reaches the game's start, and reads or writes no **Save** and no option.
- **The hook** opens one cutscene with the game's decoder and gives picture and sound to Android's own encoder. It writes the MP4 under a temporary name, and says in a status file how far it is. It needs no picture on the screen.
- **For each file:** download the original, convert its cutscenes one after the other, check them, write the index, and put the stand-in in the original's place. The original goes only when all cutscenes of its file are there and checked. What is done within a file is kept when it is cut short.
- **Checked** means: the MP4 opens, has the original's number of frames, size and rate, and sound of the same length. Then its size and SHA-256 are written down.
- **A cutscene that fails twice** is named, its original is kept, so that it still plays, and the others go on. If that leaves too little space, the work stops and says so.
- **The space needed** is that of the result, and beside it the largest original with its smaller ones and a margin. It is checked before the start and before each file. For the start the result counts as large as it usually comes out, about 12.5 GB in all for Good; before each file its own count as large as they can (ticket 86).
- **Another choice later:** each smaller one plays until what takes its place is there, whole: its file's original, or the same cutscene in the other quality, for which the originals are downloaded again one by one. A repair compares each with its noted SHA-256 and has only what is damaged made again.
- **It waits** while the game runs, for a Build, for shaders being prepared, for a move of the game, for a low battery and for a connection, and goes on by itself. Nothing is downloaded for it while the game runs either.

### The core's modules

- **Cutscenes:** a new module that knows every file and cutscene of a language, what is there of each (whole original, smaller one, stand-in), the Player's choice, and what has to be done next. Setup, Home, Settings and the options show what it says. It keeps the record of the finished ones.
- **CutsceneConversion:** a new module that does the work file by file over ports: the download, the converter, the storage and the device's state. The converter behind its port is the game's library on the device and a stand-in in the tests.
- **DepotPlan** takes the choice and the language in place of yes or no. A stand-in with a finished smaller cutscene counts as whole, and originals of a language that wasn't asked for are left out. It gives single originals to the conversion.
- **GameDownload** keeps the new choice in its record. A record of today means what it did: with cutscenes is Original in both languages, without is None.
- **OptionsTable** writes the MP4 player first as soon as there is a smaller cutscene, and the game's own first while there are only originals.
- **StorageChoice** and **Readiness** say what fits: the game, with smaller, with original cutscenes.
- **SetupFlow** goes on into the cutscenes after the shaders. They are no step that has to be finished: the game can be played when they begin.

### In the App

- **The choice** is in setup's Download step and, later, on a **Cutscenes** page in Settings, where "Include cutscenes" was on the Steam tab. Each row says what is downloaded and what stays.
- **Default:** Smaller where it fits, else None, in the language of the voices, English or Japanese (the owner, 2026-12-28).
- **Each language is chosen by itself.** The choices are those of the voices, and what was chosen for the other language stays until the Player takes it away.
- **"I'll send them from my PC"** stands beside Smaller. Nothing is downloaded then, Home says that the cutscenes are awaited, and the choice can be taken back. The quality isn't asked: it is Good (the owner, 2026-12-29).
- **Home** has a line while cutscenes are missing: how many of how many are ready, or why it waits.
- **Deleting is always asked about,** with the space it frees: None, the other language, and Make smaller, which also says that going back means a download.
- **The voices option** says when that language's cutscenes aren't there and leads to the page.
- **A notification** shows the progress with a Pause button, and another says when it is done or needs the Player.

### On the PC

- **The program of the Mods' ticket 67 gets a page for cutscenes.** Connection, code, checks and going on after a break are what that ticket builds.
- **It converts with two tools that the Player has downloaded:** Upstream's converter, which uses the decoder of the Player's own game, and FFmpeg. It looks for the converter in the data folder of Upstream's launcher, by the launcher's own rules, and for FFmpeg there and where Windows finds programs. If one is missing, it says what to download and what to press: Upstream's launcher unpacks both at its first Convert Movies, which can be stopped again at once. We ship and download neither.
- **One cutscene at a time** goes into a folder of the program's own, is sent, and is deleted once the App has confirmed it. The game's folder is only read.
- **MP4s that are there already** beside the game's cutscenes are offered first, with a word that their quality is Upstream's. Leftovers of a conversion that was cut short are not taken: each is checked as below.
- **The App tells the program** which cutscenes it still needs and the chosen quality. The program sends the index with them, since the App has no original to make it from.
- **The App takes only** the names of the game's own cutscenes, in the languages that it asked for, with their two kinds of files, into their own place. It checks each as one of its own.

## Testing Decisions

- **A good test checks external behaviour only:** which files are there afterwards, what the page and Home say, and what the Runtime's log says it played.
- **The seams are the two there are. No new one.**
- **Seam 1, the core behind its ports (JVM tests),** with small made-up originals of several cutscenes, a Steam of the test's own and a stand-in for the converter:
  - each choice in each language, on an empty folder and over what each other choice left
  - today's records read as before, and nothing done after an update without a press
  - the order for a file: the original is there until everything of it is checked; cut short at every step, and gone on with
  - a converter that fails once, fails twice, ends its process, or gives too few frames
  - the index for a file with one and with several cutscenes
  - too little space before the start and in the middle; a low battery; a game started in the middle; no connection; a metered one
  - Repair over smaller cutscenes, whole, damaged and missing; a move of the game
  - what comes from a PC: a wrong name, a path that leads elsewhere, a missing index, too few frames, a break
- **The hook's own test** in seconds, as the other hooks have one: the Runtime's layouts it relies on, and a request that isn't there changes nothing.
- **The PC program** against the App's side on the PC, with the shortest cutscene: tools found, tools missing, a break, MP4s that are there already.
- **Seam 2, the handhelds,** judged by the Runtime's log:
  - the first and a later cutscene of a file play from their MP4s, with the frames counted, no "skipped", and sound to the end
  - `z020`, 28 seconds, from download to playing, with the original gone
  - the screen off, Home, the game started in the middle, the App ended in the middle
  - once, at the end: all English cutscenes on one handheld, with time, temperature and size
- **How they look and sound** is the owner's to say.
- **Prior art:** the core's tests of the download and of the shaders' preparing, the hooks' tests, and the device checks that read the Runtime's log.

## Out of Scope

- **Larger or sharper pictures,** more frames, HD cutscenes from others, and the PS3's cutscenes.
- **A size of picture that depends on the device's screen.**
- **Converting while the game runs,** and converting a cutscene in the moment it is needed.
- **Picking a folder of MP4s on the handheld.** The PC program sends them.
- **A converter or encoder of our own on the PC,** and the PC program for Linux and macOS.
- **Making the game's other files smaller** (Upstream's Asset Reducer).
- **Scenes that the game draws itself.** They aren't files.

## Further Notes

**What the trial decides.** Nothing has shown yet that the game's decoder can feed Android's encoder outside of a game, and no MP4 cutscene has played on the owner's two handhelds. So the first ticket answers, in this order:

1. Do two cutscenes that Upstream's converter made play on both handhelds, the opening movie and one from the middle of a file, with the index and without?
2. Can `z020` be converted on the Nova, picture and sound?
3. How long does it take, how warm does the handheld get, how large is the result, and what do the screen off and Home change? Preparing shaders was about 6 and 14 times slower there.
4. Which values make the two levels? The owner gets clips.

No limit is set on the time. If converting on the handheld doesn't work, the PC program comes first and is the only way to Smaller, and the page says so.

**Order:** the trial, then the handheld, then the PC program after the Mods' ticket 67. The trial waits until the Mods' run of 2026-12-24 is done with the handhelds. The tickets are 80 to 88, in `issues/` beside this file: 80 and 81 are the trial, 82 can be built beside it, 83 to 86 are the handheld's, 87 and 88 the PC's.

**Settled while writing this, for the owner to look over:**

1. The choice moves from Settings' Steam tab to a Cutscenes page of its own
2. Smaller is the default only where it fits, and None where it doesn't. With Japanese voices too *(the owner, 2026-12-28)*
3. While the game runs, the originals' download waits too, not only the converting
4. A cutscene that fails twice keeps its original, so that it still plays
5. Existing downloads "with cutscenes" count as Original in both languages, so nothing is taken from those Players

**Replaces in v1's spec:** story 22 (the cutscenes switch), and that cutscenes can be added but not taken away (ticket 17).

**Widens in the Mods' spec:** the PC program there converts nothing and sends three Mods. That stays true of Mods.
