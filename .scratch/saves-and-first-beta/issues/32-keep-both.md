# 32: Keep both Saves of a Conflict

**What to build:** The question about a Conflict gets a third answer, "Keep both". Steam's Save keeps its number, this device's moves to a free one, and both are then on both sides.

**Stories:** 30

**Blocked by:** 26 (PC Saves and moved Saves, tried on the Nova), 31 (A Conflict is asked about)

**Blocks:** 34 (The first real Sync)

**Status:** ready-for-agent

- [x] Ticket 26's answer is read first. If the game writes a moved Save to its inner number, playing on could overwrite the other one: then the owner decides before anything is built
- [x] This device's Save gets the lowest number that is free here, on Steam and in the Shared save folder. The question says which name it will have in the game's list
- [x] With no free number, the answer isn't offered
- [x] Cut short after any step, the next Sync finishes it, with no second copy and nothing lost
- [x] It counts, like the other answers, only for the two Saves that were shown
- [x] Afterwards the two are ordinary Saves: no question about either until something changes
- [ ] JVM tests for each of these. On the Nova: the game lists and loads both

**From ticket 26:** nothing for the owner to decide here. Saving over a moved Save writes to the file it was loaded from, never to the inner number, so playing on from the moved one can't touch the other.

- The free number is looked for in 00 to 98. The game doesn't know 99
- The game's list goes by the name inside the file. So the moved Save shows there under its **old** name, the same as the one that kept the number, until the Player saves over it. "Which name it will have in the game's list" is therefore the old one at first: the question can only tell the two apart by chapter, play time and date, or say that the name follows with the next save

## Comments

### 2026-12-23: built, the device part is to come

The core, the question's fourth button and the JVM tests are written, and `:core:test :app:assembleDebug` passes. **Nothing of it has been seen on a device yet.** The last item stays open for "the game lists and loads both"; its JVM half is done.

**Built**

- `Conflict.Keep.BOTH`. A `Conflict` carries the names this device's Save could move to (`free`, the best one first; `movesTo()`), free here, on Steam and in the Shared save folder, 00 to 98 (`Save.names`). With none, the question has no "Keep both"
- `CloudSync.Run.keepBoth`, in this order: Steam's is fetched, this device's is backed up, the record says what was decided, this device's is written under its new number, Steam's comes to the old one. The moved one is then a Save that only this device has, and is sent like any other
- The record's `both.ff13-00.dat` line names the new number and both SHA-1s. While it still holds, a Sync does the rest without asking, and the Saves page doesn't list that Conflict. Under a game the rest waits, but the moved one goes to Steam
- When Steam's changes halfway, the question comes again and offers the number where this device's already lies, so no second copy is made
- Several at once: `ConflictQuestions` takes a promised number away from the questions after it
- The question names both numbers, and says that the game's own list shows the moved one under its old name until it is saved over

**Tests** (seam 1): `CloudSyncTest`, "both are kept", and `ConflictQuestionsTest`. The number (here, Steam, Shared save folder, none left, taken meanwhile here or during the upload); the dates; both as ordinary Saves afterwards; several at once; 12 cuts, each with both Saves whole somewhere, then finished by the next Sync, or asked again when nothing was begun, and a further Sync that moves nothing; under a game; either side changed halfway; the same answer twice. The cuts are thrown errors, not a killed process

**Release notes:** `files/save-sync.txt` has two new kinds of line (`both.`, `onsteam`); an older file is read as it is. No new permission, download or address. New failures, all closed: a number that isn't free any more, or none, leaves both Saves as they are.

**To do on a handheld** (about 5 minutes, the Nova, Sync off, one start of the game): copies of the owner's test Saves under two free numbers, one of them with the other's number inside, as keeping both leaves them. The game lists both and loads both. It shows what keeping both leaves behind, not the Sync itself. And, with a build of its own ID and the stand-in for Steam, one look at the question: whether four buttons fit in a row

**For ticket 33:** `take` is now fetch, back up and `bring`. The record knows the names Steam had at the last look (`onSteam`). A Conflict that a Sync will finish by itself is counted as `waiting`, not among the `conflicts`

**Open decisions (owner)**

- The question's sentence about both: "Or keep both: Steam's stays Save Data 01, and this device's becomes Save Data 05. The game's own list shows that one under its old name until you save over it, so tell them apart there by chapter and play time."

**Decided without asking**

- The number that the question named is the one it gets. If it is taken by then, nothing moves and the question comes again with another
- This device's is also backed up before Steam's takes its place, as one of the App's own 10, although it lies under its new number: nothing is replaced without a Backup
- A decision to keep both that was cut short makes a Sync due, so that it is finished once the device is online or the Launcher comes forward
- If the Player plays on in either of the two before it is finished, the question comes again. The copy that was already moved stays an ordinary Save
- The question that comes again says "Something has changed meanwhile", since it can be the number too
