# 99: Arrange the on-screen buttons

**What to build:** The **Player** moves, resizes and fades the on-screen buttons over the running game, and can have Upstream's older layout. From ticket 93, whose features the owner took in whole on 2026-12-25.

**Blocked by:** None (can start immediately)

**Blocks:** None

**Status:** ready-for-agent

- [ ] The Dock's options have "Arrange the buttons": the Dock closes and Upstream's editor opens over the game
- [ ] What was changed is there after a restart
- [ ] The editor's own Done ends it, and so does a controller; the swipe that opens the Dock doesn't get in its way meanwhile
- [ ] "Button opacity" and "Layout" (new or classic) are options too. The opacity counts at once, also when it was changed in the editor; the layout at the next start
- [ ] With the on-screen buttons switched off, the row says why it can't be used
- [ ] The options file isn't damaged by the Runtime writing the opacity into it from the editor: every other line stays
- [ ] In a game Built before this, the rows say that a new Build is needed
- [ ] Hook and JVM tests; on the Nova by touch, with a screenshot of the editor for the owner

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- The editor can move single buttons or groups, has Reset and Reset all, and keeps each layout's changes in a file of its own beside the options file
- With no button chosen, its opacity buttons write into the options file themselves. Until now the App was that file's only writer while a game runs
- It takes every touch while open. The Dock's hook keeps touches that begin at the right edge for itself
- At opacity 0 the buttons still work, and show for some seconds when a finger rests on the screen
