# 96: Quick Save on a button and the second screen

**What to build:** The **Player** quick saves or loads with a controller button of their choice, or with a tap on the **Companion**.

**Blocked by:** 95 (Quick Save in the Dock)

**Blocks:** None

**Status:** ready-for-agent

- [ ] The Buttons page has "Quick save" and "Quick load" as **Operations**, on no button to begin with
- [ ] Each works on the slot picked in the Dock
- [ ] A load can't happen by a slip: it needs a long press, or a second press while the game says what will be loaded
- [ ] The Companion's Actions page has both, with the slot and what is in it; its load asks too
- [ ] Nothing happens while the Dock is open
- [ ] The core and the buttons' hook name the same Operations (the check for that passes)
- [ ] Hook and JVM tests; tried on the Nova by controller, and the Actions page on the Thor Max or a simulated second screen

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- An Operation is a name that both the core and the hook know; one that only one side has fails the checks
- The Actions page goes by the same path as the Dock's options, so a change made in one shows in the other
