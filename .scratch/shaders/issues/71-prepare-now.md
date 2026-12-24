# 71: "Prepare now", on a Shaders page

**What to build:** Settings gets a Shaders page with a button that compiles everything known before the Player plays, with progress. They can leave and go on later.

**Stories:** 7, 11, 12, 14 to 18, 26, 28, 30, 36, 37

**Blocked by:** 68 (The starter list), 69 (Compiling without playing, tried out)

**Blocks:** 72 (A pack for each driver)

**Status:** ready-for-agent

- [ ] The page says how many combinations are ready out of how many are known, as "known so far". "Prepare now" makes those that are missing, for the driver and the options in use
- [ ] A page of the App's shows the progress and about how long it still takes. No sound, no title, nothing of the game. It is done, stopped or left with one press
- [ ] No Save, option, achievement or play time is touched
- [ ] It works in batches: after each, the cache is saved and noted. Leaving, ending the App, an empty battery or a restart costs one batch at most, and the next time goes on from there
- [ ] It uses all cores, keeps the screen on, and treats the battery as the Build does. If ticket 69 found that it works without a picture, it goes on in the background with a notification
- [ ] When memory runs low, the process is ended and a new one goes on, without a word to the Player
- [ ] A shader that ends the process is found by halving the batch, left out, named on the page and not tried again with the same driver version. All others are made
- [ ] The space is checked before, with a sentence when it isn't enough
- [ ] It can't run beside the game, a Build or an update of the App, and each says so
- [ ] Afterwards, the walk of ticket 68 (`device-checks/shaders-walk.sh`) has nothing popping in and adds nothing to the device's list, also right after the App was started anew
- [ ] JVM tests: what is missing, batches cut short, halving, space, battery. The hook has its own test, in seconds; the ledger has its rows
- [ ] A new Build is needed, and Home says so as it does today. With an old one the page says that too
- [ ] The owner gets screenshots of the page and the progress
