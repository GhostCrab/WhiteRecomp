# 45: The frame rate and its graph over the running game

**What to build:** The first **Metrics display**: a small table over the running game with the frame rate and a graph that has a bar for each frame. The Player switches it on and off ("Minimal") in a group of its own on the options page, in the **Launcher** or in the **Dock** while playing. What it costs is measured, which settles how it is drawn.

**Stories:** 1, 2, 13, 21 to 23, 27, 28, 29, 31 to 35, 36 (the game's part), 37, 38 (frame rate), 39

**Blocked by:** None (can start immediately)

**Blocks:** 46 (Normal and Full)

**Status:** ready-for-agent

- [ ] The options page has the group "Metrics on screen" with off and Minimal. It is off by default, takes effect at once in a running game, and is kept for the next one in a line of the fork's own that the **Runtime** passes over
- [ ] At the top right, on a dark see-through ground, clear of rounded corners and cutouts: the frame rate, and under it the graph over the last frames, 512 at most
- [ ] The frame rate is the Dock's: over the last second by the game's clock, falling when the game stands still. It agrees with the Runtime's own log lines within 0.5 fps in one stretch of play
- [ ] A bar longer than 1.15 times the middle frame time is a warning, from twice on it is bad, each with its color. A pause in the Dock is no frame and leaves the numbers as they were
- [ ] The core decides what is shown, in which order and in which state; the shell only draws it. It is made so that more items, the pill and a second screen can use it
- [ ] The display takes no touches and no focus: the game, its on-screen buttons and the swipe that opens the Dock work under it. The Dock lies over it
- [ ] It is gone on Home, back with the game, and never over another app or the Launcher
- [ ] Off means no window, no thread and nothing read
- [ ] With a game Built before this, the frame rate is there without the graph, and Home says that the **Build** is out of date
- [ ] **The cost,** with the graph moving four times a second in a window of its own, in a scene where the graphics chip is the limit, against the display switched off, by the frames check there is, in both orders. Within what two runs without it differ by, the window stays; else ticket 47 is needed. The figures are in Comments
- [ ] JVM tests for the content and the states; the hook's own test has the frame times with a pause in them; the ledger has its row
- [ ] The owner gets a screenshot, and is asked whether the graph looks smooth enough on the handheld. If not, ticket 47 is built for that alone
