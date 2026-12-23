# 27: The Saves page lists each Save

**What to build:** Settings' Saves page shows every Save on the device: the game's own name for it ("Save Data 03"), chapter with its title, place, play time and date. It works without a Steam sign-in. The Sync's switch and the list of replaced Saves stay on the page as they are.

**Stories:** 1, 2, 4, 5, 6, and 3 for Saves written on this device

**Blocked by:** None (can start immediately)

**Blocks:** 28 (Backups)

**Status:** ready-for-agent

- [ ] Each Save is listed with its name, chapter, place, play time and date, and the list is right after a game has written a new one
- [ ] The description comes from the Save's own bytes and is shown as the game wrote it, in any language. Its characters are those of the game's text, as Upstream's launcher sources describe them (the header of `ztr.odin`): ASCII, Shift-JIS, and `85 xx` for the upper half of Windows-1252, so `85 57` is a dash and accented letters come the same way
- [ ] A Save whose description can't be read, or whose play time has an unknown shape, is still listed, with what is known. A file of the wrong size is not taken for a Save
- [ ] The replaced Saves already on the page show their chapter, place and play time too
- [ ] The core reads a description from bytes alone, so that the later tickets use the same one for a Save here, on Steam and in a Backup
- [ ] JVM tests with made-up Saves only, none of the owner's
- [ ] The page works with the controller and by touch. The owner gets a screenshot of it
