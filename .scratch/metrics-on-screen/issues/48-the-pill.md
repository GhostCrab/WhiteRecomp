# 48: The pill

**What to build:** The second style: one short line, with levels of its own. It warns by itself when something gets critical.

**Stories:** 11, 14

**Blocked by:** 46 (The levels Normal and Full)

**Blocks:** 49 (Your own set, place and size)

**Status:** ready-for-agent

- [ ] The options page has Style: table or pill. The table stays the default
- [ ] Minimal is the frame rate; Normal and the temperature; Full and the graph, 1% low, battery, power and the device's memory, in the order of the spec's sketch
- [ ] When temperature, battery or memory reaches a warning, it appears in the line at every level, in its color, and goes again once it is over. It doesn't flicker at the limit
- [ ] Power is left out while a charger is in
- [ ] The line never gets wider than three quarters of the screen, on the Nova's either; its width only grows while a game runs, a warning's coming and going aside
- [ ] JVM tests: each level's items, each warning at a level that leaves it out, coming and going
- [ ] The owner gets a screenshot of each level
