# 68: The starter list

**What to build:** The App brings a list of every shader combination known so far, and the **Runtime** compiles those of an area while it loads, so less pops in the first time. The Player can choose whether something that isn't ready pops in or makes the game wait.

**Stories:** 2 (as far as the list goes), 35, 42

**Blocked by:** None (can start immediately)

**Blocks:** 71 (Prepare now, on a Shaders page)

**Status:** resolved

**Order:** ahead of the metrics' and the second screen's tickets (the owner, 2026-12-23), after the Saves'.

- [x] The lists of both handhelds, the App's and those of Upstream's own app, are put together without doubles into one starter list that comes with the App. It holds hashes and drawing settings alone: a look at its format says that nothing of the game's or Upstream's code is in it, and the check for forbidden files knows it
- [x] The Runtime is given it as its second, read-only list, and says in its log how many it took (**it can't in a Player's Build: the App counts instead**, Comments). What the device learns goes on into its own list, as now
- [x] A command puts new lists from handhelds into the starter list, so that each version of the App can bring more. The README says how
- [x] The options have "Something that isn't ready": appears when it is (as now, the default), or the game waits, up to a tenth of a second for a frame. It takes effect at the next start, or at once if the Runtime allows it
- [x] **The walk:** a fixed way through chapter 1 with a copy of a Save, with the device's own list and cache put aside. Without the starter list the device's list grows by some number, with it by nearly none. Both numbers are in Comments, and so is how it looks
- [x] The same walk shows whether the combinations are ready before they are seen, or come too late although they were listed
- [x] A shared log says how many combinations were known at the start and how many came new
- [x] A list of another version of the Runtime's format is left out without harm
- [x] JVM tests: lists put together, a broken record, another version, the option's lines. The ledger has its rows
- [x] The device's own list and cache are back in place afterwards

**Care:** Putting the lists aside on a handheld means moving them, not deleting them: they are what the owner's play has collected.

## Comments

### 2026-12-23: built

**What was built**

- **The starter list** (`whiterecomp-android/app/src/main/assets/starter-list.bin`, 469,212 bytes): 1,725 combinations, put together from the four lists as they were that afternoon: 1,477 and 446 of the App's on the Nova and the Thor Max, 681 and 426 of Upstream's own app there. The 1,287 of the morning are all in it
- **At Play** the App puts it into its folder on shared storage and names it in `ff13.cfg` (`XRC_VK_PLIST_SEED`), where the Runtime takes it as its second list and only reads it
- **`./gradlew -q :pc:starterList --args="LIST..."`** puts more lists into it. The README has the steps ("Shaders")
- **The option "Something that isn't ready"** (Advanced, Graphics): "Appears when it is" or "The game waits". The Runtime reads it once in a game, so it counts from the next start, and the Dock marks it so
- **The shared log** has a section "Shaders": how many were known when the last game started, from which list, and how many came new
- **The checks:** `check-no-sources.sh` takes the starter list only at its place and as a header with whole records, and refuses the Runtime's own files by name (`vk_pipelines.bin`, the driver's cache, does hold compiled shaders). `check-release-apk.sh` knows the file: all passed on a release APK of 32.5 MB

**The Runtime can't say how many it took.** Its line about the lists is there in the code, but every Build for Android is made without its tools (`XRC_NO_TOOLS`), which turns such lines off. So the App counts, at Play and again when the log is shared. That the Runtime takes the list was seen once with a changed copy of its `vk_d3d9.c`: "0 pipelines known (vk_pipelist.bin), 1725 more from the seed list"

**Tests and their seams**

- **Seam 1:** `ShaderListTest` (put together, each kind of broken record, one cut short, another version, a second header), `ShaderCountTest`, two for the option's lines in `OptionsTableTest`, and the texts of Play, the Dock and the shared log
- **The PC command:** `StarterListCommandTest`, which also reads the list that the App brings: nothing but whole, valid records is in it
- **Seam 2, on the Nova:** the walk below, the option by touch with both lines in `ff13.cfg`, and the shared log after a normal game

**The walk** (Retroid Pocket Nova, Turnip, 60 fps, FXAA; its own list and cache put aside, so the driver's cache was empty; the newest Save, chapter 1, Aerorail Trussway 6-W; 30 s with the same stick movements; once each)

| | Without the starter list | With it |
|---|---|---|
| The device's list grew by | 256 | 0 |
| Listed, but not there when first drawn | none listed | 215, 187 of them as the area appeared |
| Draws left out, from start to end | 51,025 | 31,076 |
| of them during the walk itself, from 3 s after the area appeared | 184 | 156 |

- **The 0 shows that the list works, not how much it covers:** the Nova had been played at this very place, and its own list had all 256. The Thor Max's two lists alone have 140 of them
- **They come too late although they are listed.** The game loads an area's shaders in the moment it first draws them. All that are listed are begun at once then, on four small cores

**How it looks as the area appears** (three more starts, filmed; times from the minimap's appearing)

| | Things missing for | What is seen |
|---|---|---|
| Without the list | 2.4 s | black for 1.2 s, then the whole picture |
| With it | 2.6 s | black for 1.2 s, then 0.8 s of a broken picture with glaring lights, then the whole |
| With it, and "The game waits" | 2.5 s | the picture builds up from the far things to the near ones, in few frames: held for 2 s in all |

- **So the starter list alone doesn't take the pop-in away** where the driver's cache is empty, which is the first game after an installation or with another driver. It is what tickets 71 to 73 compile before play
- **Leaving out the 353 for MSAA,** which this game didn't use, changed nothing (21,900 draws left out against 23,000, and as long): the Runtime takes what is needed first. So the App gives the whole list
- **A cache that is filled wasn't measured.** The Nova's own was put aside in all these runs

**How it was measured:** a copy of `vk_d3d9.c` with a line that logs its counters, compiled on the PC with the NDK's Clang and the Build's flags, and linked on the Nova with the objects of its last Build in a second. Neither is kept. The App's game library, list and cache were moved aside, not deleted, and are back. The Saves and options are as before (`saves-state.sh`)

**Review fixes**

- **Standards:** headers that no longer fitted, one way of writing a small file whole, `ShaderCount` taking lists and not bytes, clearer names, "combination" and "starter list" in the glossary
- **Outside its brief:** a list that can't be read would have kept the logs from being shared, and a starter list that couldn't be put in place would have left an earlier game's count
- **Spec:** the shared log and `ShaderCount` say that known combinations can come late too; and where the walk's 0 comes from
- **Left as it is:** the count is wrong where somebody changes the lists' lines in `ff13.cfg` by hand. A wait set there without its second line shows as "The game waits", and waits only once for each new area

**Release notes**

- **New:** the starter list, the option, the section in the shared log
- **Storage:** 469 KB in the App's folder on shared storage, a small text file in its private one. `ff13.cfg` gets a line at Play
- **No new permission or network endpoint, and no new Build needed. The pinned Upstream release and the Toolchain kit are unchanged**
- **New failures:** the starter list can't be put in place: logged, and the game starts without it. Nothing is exposed

**Deviations**

- **The walk loaded the owner's newest Save** instead of a copy put into the App: loading only reads it, and a copy would have gone into the Shared save folder too. Copies were on the PC

**Open decisions (owner)**

1. **Which of the two is the default,** now that both have been seen: things that pop in (as decided), or a picture that is held for about 2 s in all as a new area appears
2. **The option's wording:** "Something that isn't ready", with "New things pop in, or the picture waits for them." A screenshot was sent

**Decided without asking**

- **"Up to a tenth of a second for a frame" is meant for every frame.** The Runtime's own second limit would have waited once and let the rest pop in, so it is turned off along with the wait
- **The option is behind Advanced,** as the first page is the owner's own choice of options
- **A `ff13.cfg` that already names another second list, or none, keeps it**
- **A list with broken records gives its good ones; one of another version is refused whole**

### 2026-12-23: open decisions settled

**The owner decided** ("yes to all" to the agent's suggestions)

1. **"Appears when it is" stays the default** (confirmed: the App already does that), until shaders are compiled before play. What waiting costs in a battle hasn't been measured
2. **The option's wording stays** (confirmed)
3. **`CLAUDE.md` names the starter list** as the second exception of the check for forbidden files (new, done with this entry)

**Decided without asking**

- **The default isn't put on a later ticket.** Ticket 71 brings the Shaders page, where this choice goes, and its walk shows whether anything is left to wait for

### 2026-12-23: retro

- **The measurement is a script now:** `device-checks/shaders-walk.sh`, with `device-checks/runtime-copy.sh` for the changed Runtime file. Tried on the Nova up to the area's appearing: the list grew by 0, 186 listed but late, things missing for 2.6 s, as before
- **How much one run differs from the next:** with the starter list, 24,900, 30,900 and 35,000 draws were left out by the area's appearing in three runs, against 49,400 and 50,000 without it in two. The combinations that came late (186 or 187) and the time (2.6 s) hardly change. So only the last two are good for comparing single runs
