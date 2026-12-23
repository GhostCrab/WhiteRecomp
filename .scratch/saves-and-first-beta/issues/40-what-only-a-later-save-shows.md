# 40: What only a later Save shows

**What to build:** Nothing new: the App's features that chapter 1 can't show are tried with copies of the owner's Steam Saves, from chapters 7 and 8. Whatever fails becomes a ticket of its own. It settles the items of v1's ticket 09 that say "needs a later save".

**Stories:** 71, 72

**Blocked by:** 26 (PC Saves and moved Saves, tried on the Nova)

**Status:** ready-for-agent

- [ ] Paradigms can be changed in a battle, with their button, also one the Player has mapped elsewhere. The quick paradigm option does what it says
- [ ] With CP multiplier 4x, a battle gives four times the CP it gives without
- [ ] With item drops on "Always common", every enemy that has an item leaves it
- [ ] With Max CP, every character shows 999,999 CP in the Crystarium
- [ ] In a battle, opened from the Dock: vibration, effects resolution and HUD size each count at once, as the page says; so does the speed on its own button
- [ ] On the Equipment screen, the Accessorize option
- [ ] A battle with many effects holds its frame rate, with the Dock's numbers noted
- [ ] What stays open in v1's ticket 09 is only what needs the owner's hands or a Save later still: Hardcore mode, the airship after the ending
- [ ] The test Saves are gone from the game's folder and from the Shared save folder, and the owner's own have the SHA-1 they had before

**Care:** Copies only, under numbers nobody uses, with the automatic Sync off. Ticket 26 says which file the game writes when saving over a moved copy: no owner's Save may have that number. Pictures and logs of the owner's Saves stay out of the repo.

**From ticket 26, for driving the game:**

- The game writes to the file a Save was loaded from. A copy under 10 is safe to save over; "New Save Data" takes the lowest free number
- Steam's `ff13-03.dat` starts in Nautilus with Sazh and Vanille, 795 and 700 HP, 10,918 CP each, Crystarium stage 6, a few steps from a save station. Chapter 8 begins with a peaceful stretch, so for battles try 00 to 02 (chapter 7, Palumpolum) first
- Y opens the main menu, whose first entry is Paradigms. In the lists of Saves, **Y is Delete**; they are walked through with LEFT and RIGHT, the newest first, and show the date in UTC
- `play.sh`'s `load` presses A through "Data loaded." and the chapter's summary by itself, but takes the newest Save without a look, so give the copy the latest date
- In ticket 26's run, with the controller used before, `play.sh`'s `stick:` turned the camera instead of walking. The controller's own sticks do both: axes 0 and 1 of its event device walk, 2 and 5 turn the camera (up to 32767, a half second at full turns it by about 60 degrees). The minimap turns with the camera, so up on it is ahead
- A save over a copy also leaves `ff13-NN.dat.shared-<when>` in `save_cloud_backup`: remove that too
