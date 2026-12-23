# 53: Quick actions, and dimming in cutscenes

**What to build:** The Companion's first page: pick the speed its switch uses, switch each booster, pause the game, and open the options. During cutscenes the whole second screen dims.

**Stories:** 7, 14 (tabs), 38 to 41

**Blocked by:** 52 (The Companion, with turbo and speed)

**Status:** ready-for-agent

- [ ] A row of tabs for the pages there are, and the page "Actions" under it. Turbo and speed stay in sight
- [ ] The speed can be picked among those the options have. While a faster speed is on, a new pick counts at once
- [ ] Each booster of the options page is a switch that shows its state, also after a change by a button or in the Dock, and changes it at once and for the next game
- [ ] "Pause" holds the game, picture and sound, and says that it is held. It lasts until it is taken back here, or until the Dock was opened and closed. Turbo waits meanwhile
- [ ] "Options" opens the Dock's options page on the main screen
- [ ] During film cutscenes everything on the second screen is dimmed, turbo and speed too. A tap wakes it and does nothing else; it dims again after a few seconds while the film goes on
- [ ] For scenes of the game's own engine, a dependable sign is looked for, within an hour. Found, they dim too; not found, Comments say what was looked at, and it stays lit there
- [ ] JVM tests for the page, the pause with the Dock coming in between, and dimming and waking
- [ ] The owner gets a screenshot
