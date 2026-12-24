# 78: Learning while playing

**What to build:** An option with which play helps to complete the list of shader combinations: the App notes what a combination was drawn for, and hands everything over in one file, so that a later version of the App knows more from the start.

**From:** the owner, 2026-12-24, during the run over tickets 69 to 74: "some kind of toggleable learning process that collects data during gameplay to help an agent have better coverage in later updates"

**Blocked by:** 70 (Finding every combination in the game's files), 71 ("Prepare now", on a Shaders page)

**Status:** wontfix

## What there is already

- The Runtime writes down every new combination that a game needs (`vk_pipelist.bin`), always, with no option for it. It holds hashes and drawing settings alone, 272 bytes each
- `./gradlew -q :pc:starterList --args="LIST..."` puts such lists into the starter list, which the next version of the App brings. Today somebody fetches them over adb
- So every combination met in play is already kept for that device. What is missing is the way to the agent, and what would let a rule foresee those nobody has met

## What could be built

1. **"Share what was learned"** on the Shaders page: the device's list as one small file, by Android's share sheet, as the logs are shared. No adb. Small: the list and the sharing are both there
2. **"Learn while playing"**, off by default: a hook notes with each new combination what ticket 70 couldn't read from the files, above all where in the game's code its drawing state was set, with the pass, the material and the area. Then a rule can be learned from causes instead of from shares, and tested on what was met later. What exactly is worth noting depends on how ticket 70's second look at the game's code ends
3. **Anti-aliasing from one recording:** whether a combination met without it foretells the one with it. If so, one play-through counts for both

## To keep in mind

- What is met in play is certain, but only covers where somebody has been, with the options in use. One whole play-through is worth more than any rule
- The game's memory is only read, by `take()`, `word()` and `follow()` (CODING_STANDARDS.md). What it costs in frames is measured once
- Nothing of the game's files or Upstream's code goes into the file: hashes, numbers and settings. Nothing is sent by itself
- Other Players' lists are out of the spec's scope until the App is public

## Comments

### 2026-12-24: the owner decided

Not wanted: what has been collected is enough, and nobody plays the whole game through for this now. No location is needed either. The App compiles everything it can identify from the game itself on a fresh install, as if nothing had been played (ticket 74).

## The questions it had

1. Whether it is wanted now, after tickets 71 to 73, or later
2. Whether the option is for every Player, or only for the owner's own testing
