# 100: Resolution while playing

**What to build:** The **Player** changes the resolution in the **Dock** and sees it at once, without a restart: a way to a cooler or smoother game in a heavy place. From ticket 93, whose features the owner took in whole on 2026-12-25.

**Blocked by:** None (can start immediately)

**Blocks:** None

**Status:** ready-for-agent

- [ ] **First the proof,** with a hook that lets the Runtime do it and nothing in the App: on the Nova, in the field, in the menu and in a battle, down and up again five times. Looked at: the picture, the minimap, the HUD, text, a cutscene afterwards, anti-aliasing with several samples, memory before and after, and both graphics drivers
- [ ] If that fails, the hook goes again, the option stays as it is, and Comments say what was seen and which ways were tried. The ticket is then resolved with that answer
- [ ] If it holds: the option counts at once, and the page says so instead of naming the next start
- [ ] While a cutscene plays it waits for the end, and the page says that
- [ ] A size there is no memory for is refused with a sentence, and the old one stays
- [ ] What was picked is there after a restart, but only once the game has drawn with it, so that a size that ends the game isn't tried again
- [ ] In a game Built before this, it counts at the next start as it does now
- [ ] Shaders: a **Shader pack** still holds after the change, or what is missing is said
- [ ] Hook and JVM tests

**Found (2026-12-25, read in v0.0.44's Runtime; nothing of it tried)**

- Upstream has this off on Android on purpose: "only tested on computers". The switch is a function that another file calls, so a hook can answer for it
- The game is told that its graphics device was lost and makes everything anew at the other size; its memory is searched for the old size on a thread meanwhile
- The Runtime says how it went: done, not now, or no room. It waits 0.8 s after the last change, and for a cutscene's end
