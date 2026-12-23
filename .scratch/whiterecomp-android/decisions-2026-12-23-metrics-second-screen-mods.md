# Metrics on screen, a second screen and mods: the owner's decisions, 2026-12-23

Notes from an interview, for three specs of their own: metrics, then the second screen, then mods. **Nothing here is built.** The metrics' spec is `.scratch/metrics-on-screen/spec.md`; the second screen's is `.scratch/second-screen/spec.md`; the mods' is `.scratch/mods/spec.md`. Where one differs from these notes, the spec counts. The tickets for Saves (26 to 34 in `.scratch/saves-and-first-beta/`) stay ahead of them: the Backup before a mod is switched needs ticket 28, and trying paradigms needs a later Save (26).

## Decided

**Metrics on screen,** after peanuts-native

- Two styles, a table in a corner and a one-line pill. Its plain text style is left out
- Levels: Minimal (fps, graph), Normal (and 1% low, frame time, temperature, power, battery), Full (and GPU, CPU, memory, driver), Custom (each by itself). The Player picks corner and size
- Changed in the Dock, and by an Operation that a button can be given, which steps through off, Minimal, Normal and Full. Off until switched on. They hide while the second screen shows its metrics page

**The second screen,** after ff9-recomp-android

- On by default where the device has one. It changes pages by itself, a battle page in a battle and a party page otherwise, and any page can be pinned, metrics in full screen too
- **Battle:** the paradigm deck with the active one marked; one tap shifts, with no question. Each party member's HP and role. Greyed out while the game wouldn't allow a shift
- **Party:** play time, gil, each character's CP, roles and equipment; only to look at
- **Quick actions:** speed, boosters, pause, options. **Metrics**
- **Turbo and the game speed each have a switch that is always in sight,** whatever page is shown
  - Turbo: a tap turns it on until the next tap. It presses Accept 10 times a second, as the turbo button does while held. Lit while on, waiting while the Dock is open, off at every start of the game
  - Speed: a tap goes between normal and the speed picked, 2x if none was. It is picked on the Quick actions page, and the switch shows the present one
- It can be hidden by a button of its own and shown again from the Dock. It dims in cutscenes, those two switches too, and wakes at a tap. When the game ends, the screen is Android's again
- **No guide page.** No save states: the game has nothing for them. The map, items and the Crystarium come later, once their data is found
- Enemies come after the first version, and then only with what the game itself shows
- Nothing for devices with one screen, but for the metrics on screen

**Mods**

- **Made by the App itself:** Hard Mode, Better Button Icons, HD Fonts and GUI, the Randomizer, translation packs, the Seventh Ark's fixes
- **Made on a PC by Upstream's launcher and brought over:** HD Textures, HD Models+, Body Sculpting. First the App imports a finished folder, however it came to the device; then a small PC program finds what the launcher made and sends it over the home network, going on where it was cut short, with no developer mode
- The Player downloads a mod's ZIP themselves and picks it in the App, which tells which one it is
- "Back up all" runs by itself before a mod that changes the game's data is switched on or off
- While the Randomizer is on, the automatic Sync pauses and the Saves page says so. "Send to Steam" still works at a press
- When the mods' turn comes, the owner downloads the ZIPs from Nexus, and the agent sets up Upstream's launcher on the owner's PC in a folder of its own, without changing the Steam game (approved). HD Textures needs about 25 GB there while it is made. The PC program is for Windows at first

**A throwaway test of the paradigm shift** on the Thor Max comes before the second screen's spec: read the deck, shift once, with a copy of a Steam Save and the Sync off. It stays out of the App. **On hold (the owner, 2026-12-23: "Don't implement anything"):** not begun, no code written and no device touched. Only the owner starts it

## Found out

Read in the code, nothing tried on a device. Addresses are the game's, for the pinned Upstream release.

- **Metrics.** peanuts-native draws them into the game's own frame: a View over the game cost a GPU-bound game frames. The text changes twice a second, the graph with every frame. GPU load and clock come from `/sys/class/kgsl/kgsl-3d0` (`gpu_busy_percentage`, `gpuclk`), which a device may refuse. The repo is GPL-3.0-or-later like the App, but for its companion runtime, `dm/peanuts/rt`, which stays private: nothing is taken from there
- **The second display** is found by Android's presentation category, and shown with a `Presentation` that takes no focus, or a tap there takes the controller from the game. An Activity there gets that screen's own volume, 0 on a new Thor, and mutes the game. A display that goes and comes back has to be listened for
- **Data from the game:** its memory is one block, its globals have fixed addresses, most of them pointers to follow and check each time. "In battle" is known (`xrc_gui_battle_up`)
- **The deck:** in a battle at `[027fd20c]`'s side, the copy at `[028337b4]+d78` (active +3c, count +40, roles from +44). Names from the game's own text (`0090a130`, `008f6dc0`), in its language
- **The shift:** the game has a function for "go to number N" (`004e38d0`, reached through `004c5f10`), which refuses while some flags are set. It must be called on the game's own thread. What the flags mean, and whether the L1 menu notices, isn't known. Otherwise L1, the D-pad and A would have to be pressed for the Player
- **Known too:** HP, CP, gil, play time, roles, equipment. **To be found:** ATB, chain and stagger as they change, pictures, the map, the inventory's list
- **Mods on a PC** lie finished in `white_data_hd` beside the game or in the launcher's data folder (HD Textures, about 8 GB), and in `hdmodels/out` and `sculpt/out` there. The App can put the models together with its own mods into one overlay
