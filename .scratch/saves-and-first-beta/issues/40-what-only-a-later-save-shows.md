# 40: What only a later Save shows

**What to build:** Nothing new: the App's features that chapter 1 can't show are tried with copies of the owner's Steam Saves, from chapters 7 and 8. Whatever fails becomes a ticket of its own. It settles the items of v1's ticket 09 that say "needs a later save".

**Stories:** 71, 72

**Blocked by:** 26 (PC Saves and moved Saves, tried on the Nova)

**Status:** resolved

- [x] Paradigms can be changed in a battle, with their button, also one the Player has mapped elsewhere. The quick paradigm option does what it says
- [x] With CP multiplier 4x, a battle gives four times the CP it gives without
- [x] With item drops on "Always common", every enemy that has an item leaves it
- [x] With Max CP, every character shows 999,999 CP in the Crystarium. **Seen there for the three in the party; for Snow, Sazh and Vanille only read in the game's memory**
- [x] In a battle, opened from the Dock: vibration, effects resolution and HUD size each count at once, as the page says; so does the speed on its own button
- [x] On the Equipment screen, the Accessorize option
- [x] A battle with many effects holds its frame rate, with the Dock's numbers noted
- [x] What stays open in v1's ticket 09 is the owner's: Controller search, the airship after the ending, and the two cutscene options, **which didn't show themselves in the time given and went to the owner's list there**
- [x] The test Saves are gone from the game's folder and from the Shared save folder, and the owner's own have the SHA-1 they had before

**Care:** Copies only, under numbers nobody uses, with the automatic Sync off. Ticket 26 says which file the game writes when saving over a moved copy: no owner's Save may have that number. Pictures and logs of the owner's Saves stay out of the repo.

**From ticket 26, for driving the game:**

- The game writes to the file a Save was loaded from. A copy under 10 is safe to save over; "New Save Data" takes the lowest free number
- Steam's `ff13-03.dat` starts in Nautilus with Sazh and Vanille, 795 and 700 HP, 10,918 CP each, Crystarium stage 6, a few steps from a save station. Chapter 8 begins with a peaceful stretch, so for battles try 00 to 02 (chapter 7, Palumpolum) first
- Y opens the main menu, whose first entry is Paradigms. In the lists of Saves, **Y is Delete**; they are walked through with LEFT and RIGHT, the newest first, and show the date in UTC
- `play.sh`'s `load` presses A through "Data loaded." and the chapter's summary by itself, but takes the newest Save without a look, so give the copy the latest date
- In ticket 26's run, with the controller used before, `play.sh`'s `stick:` turned the camera instead of walking. The controller's own sticks do both: axes 0 and 1 of its event device walk, 2 and 5 turn the camera (up to 32767, a half second at full turns it by about 60 degrees). The minimap turns with the camera, so up on it is ahead
- A save over a copy also leaves `ff13-NN.dat.shared-<when>` in `save_cloud_backup`: remove that too

## Comments

### 2026-12-23: tried on the Nova, nothing failed

Eight starts of the game with copies of the Steam Saves, 09:00 to 09:29. No new ticket came out of it. The Save that carries it is Steam's `ff13-01.dat` (chapter 7, the Estheim residence): six paradigms, and three soldiers a few steps ahead on the left, so the same battle can be fought again after each start.

- **Paradigms:** LB, the D-pad and A shift. With `lb` mapped to the Nova's extra button (98), that one opens the list and LB does nothing. The deck in the game's memory changed with it
- **Quick paradigm shift:** on video, the first shift shows each of the three for about 3.3 s in all; with the option on it is one shot of about 2 s
- **CP multiplier:** the same battle gave 160 CP with 1x and 640 with 4x, on the results screen and to all six
- **Item drops:** with "Always common" the three soldiers left three Phoenix Downs; with "Normal" two. The battle's own extra item (Fortisol) came both times, as the Runtime's code says
- **Max CP:** switched on in the Dock, 999,999 at once; switched off, each had their own CP back
- **Accessorize:** switched on in the Dock, the Equipment screen says "ACCESSORIES 1-4, R3 / PAGE DOWN: SWITCH". A ring put on the second page lay in slot 5 and its resistance counted. Switched off, the slot was empty again. A character gets one extra slot for each accessory crystal they own, so not 7 from the start
- **In a battle, from the Dock, each at once:**
  - HUD size: 150% on the next picture
  - Vibration: Android's own record had the controller vibrating in 12 of 180 looks with it on, in none of 170 with it off
  - Effects resolution: with the world held by Cinematography, Quarter changed only effects, and Full gave the first picture back pixel for pixel. The difference is small
  - The speed's own button: 3x and 1x again in the game's log, also while turbo was held
- **Frame rate** at 1280x960, with Turnip: 59.8 to 59.9 fps in the 30 s windows around a battle of 45 s with the enemies' and the party's magic, 99% of frames under 24 ms. The summon was chosen in it and its three TP were spent, but there is no picture of Odin. The Dock in such a battle: 59.8 and 60.0 fps, 16.7 ms, worst 22.6 ms, processor 54 °C, battery 32 °C (plugged in), 3.3 of 7.0 GB
- **From v1's ticket 09 on the way:** HUD layout (at 2400x1080, on the field), Camera damping, Touch camera speed, an achievement's pop-up, and Home with the way back to the same game. They are ticked or noted there

**Afterwards:** the copies (10 to 13) are gone from the game's folder and the Shared save folder, the options and buttons are the owner's, and `device-state.sh nova --compare` says "same as the baseline".

**For whoever loads a test Save next:** the game keeps its achievements in `xrc_achievements.txt`, above its save folder. Steam's `ff13-02.dat` unlocks one as it loads ("Instrument of Shame"), and the owner would then never see that pop-up themselves. The file wasn't there before, held that one entry, and was removed.

**To do at the end of the spec** (the owner, 2026-12-23: wide tries come once, when the rest is done). One start, about five minutes, nothing above again:

1. **Hardcore mode.** Copy `ff13-01.dat` under a free number with the latest date, `start load`, walk ahead to the left into the three soldiers. Shift to the second paradigm (Delta Attack) and set Hardcore mode to "One of the party falls" in the Dock. Then press nothing until one falls: the title should come without a question. In the first paradigm the party wins by itself, which is how today's try ended
2. **Cutscene blur, Cutscene colors.** In the same start, in the next scene of the game's own engine and the next movie: each option off and on in the Dock, with a picture of both. Which scene has a blurred background isn't known yet
3. Remove the copy, and `xrc_achievements.txt` if it is there again; compare with the baseline

**Release notes:** nothing; no code changed.

**Decided without asking**

- **All four Steam Saves were copied at once** (10 to 13), and the date chose which one the game's list had first.
- **Snow, Sazh and Vanille count as proved by the memory,** because the Crystarium shows only the party in that chapter.

### 2026-12-23, 13:53 to 14:06: the end of the spec, on the Nova

The App of this branch, with a copy of `ff13-01.dat` as 10. It took 13 minutes instead of five, and two starts: in the first, adb wasn't allowed to put the copy there, so the owner's newest Save was loaded, and the game quit again. Nothing was saved.

- **Hardcore mode, "One of the party falls": works.** Set in the Dock on the field. In Delta Attack, with nothing pressed after the shift, one of the party who isn't the leader fell after about a minute. The battle's display went, and the start of the game with its title followed with no question. The log: "hardcore: a party member KO'd: the game is lost, to the title". "A lost battle" wasn't tried
- **Cutscene colors: not shown.** The game took both values from the Dock (its log says so), but the first change came as the movie before the title ended, the others in a black picture. There is no pair of pictures to compare
- **Cutscene blur: not shown.** The game took off and on, in the same black picture. The Runtime's own comment names the scene to look at: the opening of a new game has a blurred background
- **Seen on the way:** at the start of a new game, the next scene shows above and below the black picture on the Nova's 4:3 screen: ticket 76

**Afterwards:** the copy is gone from the game's folder and the Shared save folder, there was no `xrc_achievements.txt`, and `device-state.sh nova --compare` says "same as the baseline".

**For whoever drives the Dock next:** the first row of its options is Free camera. Switched on by mistake, it takes the controller, and the title no longer answers.

**Release notes:** nothing; no code changed.

**Decided without asking:** a new game was started for the cutscenes, since it needs no Save and writes none.
