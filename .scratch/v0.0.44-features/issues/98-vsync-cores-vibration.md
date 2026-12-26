# 98: Three new options: VSync, processor cores, button vibration

**What to build:** Three rows in the options, on Settings and in the **Dock**: VSync, which processor cores the game uses, and the vibration of the on-screen buttons. From ticket 93, whose features the owner took in whole on 2026-12-25.

**Blocked by:** None (can start immediately)

**Blocks:** None

**Status:** ready-for-agent

- [ ] "VSync", on by default: off means less delay and a picture that may tear. It counts at once in a running game
- [ ] "Processor cores" under Advanced, Automatic by default, with Upstream's other choices in plain words. It counts at the next start, and the page says so
- [ ] "Button vibration", on by default as Upstream has it. It counts at once, and the page says that the game's own rumble isn't meant
- [ ] Where the screen can't do without VSync, the page doesn't claim that it is off
- [ ] The list of what the options leave out no longer names VSync
- [ ] JVM tests as the other options have; each tried on the Nova by the game's log, and one look at the frame rate with VSync off

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- VSync off uses the first of two ways the screen offers; with neither it stays on, and the Runtime knows that it was forced. The frame rate limit holds either way
- Core choices: automatic, shared, spread, pair, system. Both handhelds are known as gaming handhelds and get "spread". "Pair" does nothing on a Snapdragon 8 Gen 2, whose fastest core has a clock of its own: the Runtime then takes "shared"
- The vibration setting is read at every press
