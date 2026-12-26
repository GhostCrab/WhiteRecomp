# 101: A short wait for those who skip preparing shaders

**What to build:** A **Player** who skipped preparing the shaders gets a short "Preparing graphics" at the start of a game instead of things that show up late. With a finished **Shader pack** nothing is held. From ticket 93, whose features the owner took in whole on 2026-12-25.

**Blocked by:** None (can start immediately)

**Blocks:** None

**Status:** ready-for-agent

- [ ] Without a finished pack for the present driver, options and Build, the Runtime's hold is on; with one, it is off as now
- [ ] It is never on while the shaders are being prepared
- [ ] The page that offers "Skip and play" says that the game may stop for a moment at first
- [ ] The Player isn't held for long: measured on the Nova from an empty cache, and if it comes to more than some 20 s in all, the owner is asked whether they want it
- [ ] Works with both graphics drivers, also where a cache file is there from a game before
- [ ] JVM tests for when it is on; seen once on the Nova with the pack put aside and brought back

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- The hold comes when 24 or more pipelines are waiting, in the first two minutes of a game, for up to a minute each time, with a bar and a percentage. Never during a cutscene
- By itself the Runtime goes by whether it found a cache file of its own. With Turnip there never is one, since the pack is the driver's: that is why the App has it off today
- One setting has three meanings: off, on at every start, and on for the whole game
