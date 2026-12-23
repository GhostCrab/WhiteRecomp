# 31: A Conflict is asked about

**What to build:** When a Save differs here and on Steam and neither is simply the later one, the App asks instead of picking. It shows both sides' chapter, place, play time and date. The Player keeps this device's or Steam's, and the other becomes a Backup that stays; or decides later and plays. "Steam's copy wins on the first Sync" and "the newer one wins" are gone.

**Stories:** 3, 25 to 29, 31 to 37, 49

**Blocked by:** 28 (Backups the Player makes, names, restores and deletes)

**Blocks:** 32 (Keep both), 33 (Steam on the Saves page), 42 (The signing key and the first beta), 63 (The Randomizer)

**Status:** ready-for-agent

- [ ] No question when both sides hold the same Save, when only one side changed since the last Sync, or when only one side has it. Everything else is a Conflict, on the first Sync as on any later one
- [ ] The question shows both sides. A Save that came from Steam shows the date Steam has for it, not when it arrived here
- [ ] Keeping one gives it to both sides; the other is a Conflict's Backup first
- [ ] An answer counts only for the two Saves that were shown. If either has changed meanwhile, nothing is replaced and the question comes again
- [ ] With the automatic Sync on, Play syncs first and then asks about the Conflicts one after the other. "Decide later and play" leaves all that remain and starts the game. They are asked about again before the next Play
- [ ] A Conflict that waits is left alone on both sides, the other Saves are synced, and the Saves page names it and lets the Player decide there
- [ ] During play nothing is asked and nothing here is replaced. A Save written then goes to Steam if only this device changed; otherwise it is a Conflict for the Launcher
- [ ] A newer Save in the Shared save folder, one the game will take in next, holds its number back as now: no question and no Sync for it until a game has run
- [ ] The page's and the switch's sentences no longer say that Steam's or the newer one wins
- [ ] JVM tests for every branch above. The old tests of "Steam's wins" and "the newer one wins" are replaced by their opposite; those that guard the Saves (nothing deleted, nothing replaced under a running game or by a damaged download, a Sync cut short anywhere) stay as they are
- [ ] The owner gets screenshots of the question

**Care:** The scripted cloud only. No Sync with the real Steam Cloud before ticket 34; on both handhelds the switch stays off. Show the screens on a device with made-up data.

**From ticket 26:** a Save of the PC game loads on the handheld, so the plan for the Sync stands.
