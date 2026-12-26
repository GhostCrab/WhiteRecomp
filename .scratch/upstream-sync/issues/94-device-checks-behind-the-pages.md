# 94: Device checks that are behind the App's pages

**What to build:** The device suite (`device-checks/run.sh`) passes again on the Nova. It is the answer to "does a new Upstream release break the App", and four of its checks fail for reasons of their own, so a real fault could hide among them.

**Blocked by:** None (can start immediately)

**Blocks:** None

**Status:** ready-for-agent

- [ ] `options-check.sh --screen` finds the boosters and the Advanced rows wherever the page has them (`scroll_to`), not after one page down
- [ ] `buttons-check.sh --controller`: B goes back from an operation with a button
- [ ] `dock-check.sh --game` finds "Frame rate" by its name in the Dock's options
- [ ] `game-start-check.sh` says which files a handheld lacks, and passes where they are cutscenes that were left out
- [ ] A suite run at the media volume 0 says so before it begins, since Android then records no sound
- [ ] `home-check.sh --states` reaches the last tab without crossing Saves, where the App asks Steam for the owner's list (`press` refuses that tab for this reason; R1 doesn't)
- [ ] `run.sh` passes whole on the Nova

**Found (2026-12-25, ticket 92)**

- The Options page got rows on 12-24 (Mods), after its check was last changed (12-23). The first three count presses or pages
- Settings has eight tabs, and `home-check.sh --states` pressed R1 five times: corrected there
- Android's loudness record keeps other days' lines, which `sound_goes_on_whole` took for breaks in the sound: corrected in `adb.sh`
