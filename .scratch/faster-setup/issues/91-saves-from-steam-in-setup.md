# 91: Your Saves from Steam, during setup

**What to build:** While the game downloads, setup asks whether to keep the Player's Saves in step with Steam. With a yes the automatic Sync is on and their Saves are on the device long before the game is.

**Blocked by:** None (can start immediately)

**Blocks:** None

**Status:** ready-for-agent

- [ ] Once the Player is signed in and the download has begun, setup asks about the Saves, with a sentence on what a yes does: Saves come from Steam now, and new ones go there after playing
- [ ] **The Sync stays off without a yes.** "Not now" is as easy to press, and says where the switch is
- [ ] A yes switches the automatic Sync on and syncs at once, during the download. Setup then says what came: how many Saves, none on Steam, or what went wrong and that it is tried again
- [ ] Setup never waits for the answer or for the Sync: the other steps go on
- [ ] It is asked once. It isn't asked where the Sync is on already, nor where the Player answered or used the switch before, nor of a Player who has finished setup before this version
- [ ] A Conflict on that first Sync is asked about as everywhere else, and can be decided later
- [ ] The Player without a Steam sign-in, whose game is there already, isn't asked
- [ ] JVM tests for when it is asked and when not, for each answer, and for a Sync that finds no connection, no Saves or a Conflict
- [ ] On one handheld, in the test App with the stand-in for Steam: the question, a yes with Saves coming, and "Not now". The owner gets screenshots. The real Steam Cloud is the owner's to try

**Found (2026-12-25)**

- The Sync needs only the sign-in and the App's own folder, not the game. It may run beside a download: each has a connection of its own

**Settles** ticket 34's open item, whether the automatic Sync is off for new Players from the start: it is off, and setup asks.
