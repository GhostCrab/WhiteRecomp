# 91: Your Saves from Steam, during setup

**What to build:** While the game downloads, setup asks whether to keep the Player's Saves in step with Steam. With a yes the automatic Sync is on and their Saves are on the device long before the game is.

**Blocked by:** None (can start immediately)

**Blocks:** None

**Status:** resolved

- [x] Once the Player is signed in and the download has begun, setup asks about the Saves, with a sentence on what a yes does: Saves come from Steam now, and new ones go there after playing
- [x] **The Sync stays off without a yes.** "Not now" is as easy to press, and says where the switch is
- [x] A yes switches the automatic Sync on and syncs at once, during the download. Setup then says what came: how many Saves, none on Steam, or what went wrong and that it is tried again
- [x] Setup never waits for the answer or for the Sync: the other steps go on
- [x] It is asked once. It isn't asked where the Sync is on already, nor where the Player answered or used the switch before, nor of a Player who has finished setup before this version
- [x] A Conflict on that first Sync is asked about as everywhere else, and can be decided later
- [x] The Player without a Steam sign-in, whose game is there already, isn't asked
- [x] JVM tests for when it is asked and when not, for each answer, and for a Sync that finds no connection, no Saves or a Conflict
- [x] On one handheld, in the test App with the stand-in for Steam: the question, a yes with Saves coming, and "Not now". The owner gets screenshots. The real Steam Cloud is the owner's to try

**Found (2026-12-25)**

- The Sync needs only the sign-in and the App's own folder, not the game. It may run beside a download: each has a connection of its own

**Settles** ticket 34's open item, whether the automatic Sync is off for new Players from the start: it is off, and setup asks.

## Comments

**Open:** the real Steam Cloud is the owner's to try. No review by other agents: their budget is used up.

**To reuse:** the test App on the Thor Max has a finished setup with made-up Saves 51 and 52. Ticket 90's is beside it, in `files-ticket90` of its private folder.

**Decided without asking:**
- The question is a card above the running step. With a controller, setup opens on its "Not now".
- Unanswered, it stays until setup is over, also after the download.
- It is asked once for each Steam account, never while the Randomizer is on.
- The answer's card stays in setup: what came, or where the switch is.
- A first Sync that fails is tried again each time WhiteRecomp is opened.
- Who switched the Sync on and off in an older version without finishing setup is asked: no trace was kept.
