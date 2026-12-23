# 46: The levels Normal and Full

**What to build:** The table gets its two larger levels. Normal adds the 1% low, frame time, temperature, power and battery; Full adds the graphics chip, CPU clocks, memory and driver. A number that goes bad changes its color.

**Stories:** 3 to 10, 12, 15, 30, 38

**Blocked by:** 45 (The frame rate and its graph over the running game)

**Blocks:** 47 (In the game's own picture), 48 (The pill), 49 (Your own set, place and size), 50 (A button for it), 57 (The Companion's metrics page)

**Status:** ready-for-agent

- [ ] Normal and Full show the items of the spec's table, in the order of its sketches
- [ ] The 1% low is the frame rate at the frame time that 99 of 100 frames stay under, over the last 512 frames at most, and is left out until there are enough
- [ ] The graphics chip's load in percent and its clock come from the kernel's files, read by the App itself on both handhelds
- [ ] Memory is the game's own and the device's. The driver is the one the game really runs on, by the Runtime's own word
- [ ] Power says "Plugged in" with a charger in. An item the device doesn't give is left out, for every item
- [ ] Warning and bad begin at 70 and 80 °C for the chip, 42 and 45 °C for the battery, and 85 % of the memory or Android's own word. Looked at in play on both handhelds: if this game always holds the chip past them, they move, and Comments say to what and why
- [ ] Numbers change twice a second, temperature and battery every two seconds. The table's width only grows while a game runs
- [ ] What both show, the Dock and the display agree on. The Dock's own lines stay as they are
- [ ] The cost measured again at Full, as in ticket 45. This settles whether ticket 47 is needed; if not, that one is closed with the figures
- [ ] JVM tests: each level's items, each missing reading, each limit, the 1% low for a steady game, one hitch and few frames
- [ ] The Android constraints have the graphics chip's files. The owner gets screenshots of both levels, over a bright and a dark scene
