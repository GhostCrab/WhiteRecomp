# 35: A metered connection is asked about, and setup goes on into the Build

**What to build:** Three things a new Player notices. The App asks before a download over a metered connection. In setup the Build begins by itself after Prepare. Android's notifications say when a Build is done or has failed.

**Stories:** 50 to 57

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] On a connection that Android calls metered, the App asks once before the game's download or repair, before Prepare and before an update of the App, with the size still to come
- [ ] A yes counts for that download, pauses and restarts of the App included. A no leaves everything as it was
- [ ] A download that began elsewhere and finds itself on a metered connection pauses and asks. With the App out of sight, its notification says so
- [ ] The Saves' Sync never asks
- [ ] In setup the Build starts as soon as Prepare is done, with no press. Once there is a game library, a Build waits for a press
- [ ] A notification says that a Build is done, and one that it failed, when the App isn't in front. A Build the Player cancelled gives none. Pressing either opens the App at the right page
- [ ] No permission is asked for that wasn't before; with notifications refused, everything else works
- [ ] JVM tests for the decisions. On the Nova: a Wi-Fi network marked as metered in Android's settings, and one Build with the App out of sight
