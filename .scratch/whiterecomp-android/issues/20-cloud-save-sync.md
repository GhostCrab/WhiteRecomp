# 20: Steam Cloud save sync

**What to build:** CloudSync in the core and its triggers: before launch, after the game ends, on a save written during play, and "Sync now". It works on the game's own save folder (`docs/upstream-touchpoints.md`), never the **Shared save folder**. It touches the owner's real saves, so the last checks need the owner.

**Stories:** 48, 49, 50, 51, 52, 53, 54

**Blocked by:** 11 (Play from Home, with crash handling), 16 (Steam sign-in)

**Status:** ready-for-agent

- [ ] Every branch of the three-way comparison has a JVM test: one side changed, both changed, first sync, offline, a sync cut short
- [ ] Every file about to be replaced is backed up first, and a backup can be put back from the App
- [ ] A save written during play is uploaded within a minute; offline is quiet, and the sync happens once online
- [ ] The Runtime taking a save in from the Shared save folder counts as a local change, never as a conflict of its own
- [ ] The first run against the real Steam Cloud is with the owner, after a copy of both sides
