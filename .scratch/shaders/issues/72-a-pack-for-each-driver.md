# 72: A Shader pack for each driver, to rebuild and purge

**What to build:** Turnip and the device's own driver each have a **Shader pack**, so that changing back costs nothing. The page shows each with its size, how much is ready and when it was made, and can rebuild or purge it.

**Stories:** 4, 19 to 21, 25, 27, 29, 31 to 34

**Blocked by:** 71 ("Prepare now", on a Shaders page)

**Blocks:** 73 (By itself, in setup and at Play)

**Status:** ready-for-agent

- [ ] Each driver has a folder of its own in the App's private storage, and the game is given the right one before each start. Playing with one never touches the other's
- [ ] What was collected so far is taken over into the pack of the driver it was made with
- [ ] A card for each pack: driver and version, size, ready out of known, when, and for which options
- [ ] "Rebuild" asks once, then deletes and makes it again. "Purge" asks once, deletes, says how much space that gave and that Play will offer to make it again
- [ ] The lists stay in both cases: the starter list and what the device has learned
- [ ] A pack of another driver version, as a new Upstream release may bring, counts as not made. The old one is deleted once the new one is done
- [ ] Anti-aliasing, and each option that ticket 69 found to matter, makes only what is missing, and what was made for the earlier choice stays
- [ ] A new Build of the game, a move of its files and a repair leave the packs as they are
- [ ] The game's start with a pack takes no longer than ticket 69 measured, and the frame rate is the same with it and without
- [ ] JVM tests: another driver, another version, options there and back, purge, rebuild, taking over
- [ ] Tried on the Thor Max: Turnip, the other driver, and back, with the walk each time. The owner gets a screenshot
