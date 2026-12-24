# 47: The display drawn into the game's own picture, if it is needed

**What to build:** The same display, drawn into each frame of the game by a fork-owned hook in place of a window over it, so that it costs one small draw and the graph moves with every frame.

**Stories:** 34

**Blocked by:** 46 (The levels Normal and Full)

**Status:** wontfix

**Only if needed:** built when the measurements of ticket 45 or 46 show that the window costs frames, or when the owner finds the graph too choppy there. Otherwise it is closed as `wontfix`, with the figures.

- [ ] First a short look at the way in: the Runtime draws its own notes and touch controls by functions that can't be wrapped, so the hook goes in where the Runtime gets its Vulkan functions. If that doesn't hold up, it is said here before anything else is built, with what else there is
- [ ] The App paints the text into a small bitmap only when it changes; the hook puts it into every frame before it is shown and draws the graph's bars with each frame
- [ ] Every style, level, place and size there is by then looks as it did in the window
- [ ] It works on Turnip and on the device's own driver, after Home and back, and after the resolution was changed
- [ ] Measured as in ticket 45, the cost is within what two runs without the display differ by
- [ ] With a game Built before this, the window is used as before. If anything in the hook fails, the game goes on without a display
- [ ] The hook has its own test on the device, and every reliance on the Runtime its row in the ledger

## Comments

### 2026-12-23: not built

The window stays. Both measured on the Nova, standing in the field at 4096x3072 with the graphics chip at 99 %, against the display off:
- Minimal (ticket 45): 45.83 fps against 45.82, four runs each. No cost.
- Full (ticket 46): 45.75 fps against 45.87, six runs each. About 0.1 fps (0.2 %), small and steady, at the limit of the spec's rule. Closed by the owner's decision: 0.2 % can't be seen.

The owner's word on the graph's smoothness (in a window it moves four times a second) can reopen this.

**Open decisions (owner)**
- Full costs about 0.2 %.

### 2026-12-23: the owner's word

The graph gets smoother in its window (twelve times a second, ticket 45) in place of this ticket. The owner tried that on 2026-12-23 and finds it smooth enough, so this ticket stays closed.
