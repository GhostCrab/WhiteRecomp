# 49: Your own set, place and size

**What to build:** The Player picks each item themselves with the level Custom, puts the display in one of six places, and makes it smaller or larger. A sample on the options page shows what the choice looks like.

**Stories:** 16 to 20

**Blocked by:** 46 (The levels Normal and Full), 48 (The pill)

**Status:** ready-for-agent

- [ ] Custom has a switch for each of the eleven items, shown only with Custom. It begins with the items of the level shown before, and is kept when another level is picked meanwhile
- [ ] Custom works for the table and the pill. An item that the pill has no short form for isn't offered there
- [ ] Six places: top or bottom, left, middle or right. The top right stays the default
- [ ] Sizes of 75, 100, 125, 150 and 200 %. At the largest on the Nova, the table still fits the screen or leaves out what doesn't fit from the bottom up
- [ ] The options page shows a sample with made-up numbers, drawn by the same View as the display, that follows every choice at once: in the Launcher, and in the Dock, which covers the default place
- [ ] Everything takes effect at once in a running game and is kept. An unknown value in the file counts as the default
- [ ] The page can be used by controller and by touch, and stays readable in the Dock's narrow form
- [ ] JVM tests: Custom's beginning and keeping, each choice written and read back
- [ ] Looked at in all six places, at the smallest and largest size, on both handhelds. The owner gets screenshots of the page in the Launcher and in the Dock
