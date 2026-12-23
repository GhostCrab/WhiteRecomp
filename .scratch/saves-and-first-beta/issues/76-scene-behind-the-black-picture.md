# 76: On a 4:3 screen, the next scene shows above and below a black picture

**What a Player sees:** at the start of a new game on the Nova (1280x960), the words "The thirteen days a..." stand on black. The black covers only the middle of the screen, as high as a 16:9 picture. Above and below it, a strip of the scene that comes next is already there, standing still. It stayed like that for the two minutes or so it was watched, with the Dock open and nothing pressed.

**From:** ticket 40's last run on the Nova, 2026-12-23, seen once. Picture: `run-2026-12-23/screenshots/40-new-game-4x3-scene-behind-the-black.png`, outside the repo.

**Blocked by:** None

**Status:** needs-triage

**Found:** the Runtime widens large 2D pictures to a screen that isn't 16:9 (its log: "16:10: a large 2D draw's edges moved out to the screen's"), and this black one seems to be missed. The cause wasn't looked for.

**Not known:** whether the black waits for a button or was only slow; whether other fades to black do the same; whether the Thor Max (1920x1080) is free of it, as its shape suggests; whether Upstream's own release shows it on such a screen. If it does, it belongs to them, and contacting them is the owner's decision.
