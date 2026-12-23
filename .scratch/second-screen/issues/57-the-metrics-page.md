# 57: The metrics page

**What to build:** The Companion gets a page with the frame rate, its graph and the device's numbers in large. While it is up, the **Metrics display** leaves the main screen.

**Stories:** 42, 43

**Blocked by:** 46 (The levels Normal and Full), 52 (The Companion, with turbo and speed)

**Status:** ready-for-agent

- [ ] The page shows what the Metrics display shows at Full, from the same core module: the same numbers, the same colors, the same items left out
- [ ] The frame rate and the graph take the most room, readable at arm's length
- [ ] While the page is up, the Metrics display is hidden; with another page, a dimmed or a hidden Companion, it is back as it was picked. The choice in the options isn't changed, and its button works on
- [ ] With the Metrics display off, the page works all the same
- [ ] Numbers are read once, not twice, when both could show them. Nothing is read when neither does
- [ ] It can be pinned as soon as ticket 55 has brought pins
- [ ] With a game Built before the graph, the page is there without it
- [ ] JVM tests: when the display is hidden and when it is back
- [ ] The owner gets a screenshot
