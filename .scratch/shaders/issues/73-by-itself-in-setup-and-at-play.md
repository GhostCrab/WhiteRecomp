# 73: By itself, in setup and at Play

**What to build:** The Player needn't think of shaders: after the Build, setup goes on to prepare them, and Play does it whenever something is missing. They can skip it and play at once.

**Stories:** 6, 8 to 10, 13, 22, 23

**Blocked by:** 72 (A Shader pack for each driver, to rebuild and purge)

**Blocks:** 74 (Every shader in the game)

**Status:** ready-for-agent

- [ ] Setup has the step "Shaders" after the Build. It starts by itself and can be skipped; skipped or done, setup is over
- [ ] **The shaders are a step of the Build as the Player sees it** (the owner, 2026-12-24): whatever starts a Build in the Launcher, setup or Builds, it goes on into the shaders by itself when something is missing, as the next step with its own progress bar, in the look of the Build's. The packs stay through a Build, so with nothing missing the step is over at once. Skipped, it follows the rule for skips below, and the Build counts as done either way
- [ ] A device that was set up before gets it at the next Play, not a setup again
- [ ] At Play with something missing, the progress comes up with "Skip and play". When it is done, the game starts with no other press. With nothing missing, Play is as fast as before
- [ ] Skipped, it doesn't come again until something has changed: the driver, its version, an option that matters, a longer list, or a purge. What was made until then is kept
- [ ] After a skip, Home's line says that shaders wait, and where to prepare them. The button stays Play
- [ ] The options that matter say so, in the Launcher and in the Dock: "Shaders are prepared at the next start"
- [ ] The question about a Conflict and the Sync before Play come first, the shaders after them, and the game last. Leaving at any of them starts no game
- [ ] It works with the controller: Skip has the focus at a place where Play pressed twice doesn't skip by mistake
- [ ] JVM tests: setup with the step, skipped and done; Play for each thing that can change; a skip that holds and one that ends
- [ ] The owner gets screenshots of both places
