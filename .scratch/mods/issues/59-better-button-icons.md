# 59: Better Button Icons, picked from a file

**What to build:** The Player picks the mod's file, the App tells which Mod it is, and the game shows Xbox or PlayStation buttons. It is the first Mod that comes from a file, so picking, recognizing, switching off and removing come with it.

**Stories:** 3 to 9, 14, 18, 32, 33

**Blocked by:** 58 (The Mods page, with Hard Mode)

**Blocks:** 60 (HD Fonts and GUI), 62 (Translation packs)

**Status:** ready-for-agent

- [ ] "Add a mod" opens Android's picker for a file, or for a folder that was unpacked before. No permission is asked for
- [ ] The Mod is told by what is in it, never by its name. Something else gets a sentence saying what it is or isn't, a known Mod that has no ticket yet included
- [ ] The row says what is missing, has a link to the mod's page on Nexus, and after the import a switch and "Remove" with the space it frees
- [ ] The icons are cut out of the mod's two files as Upstream's launcher does it, and checked in the same way. An import cut short leaves nothing that looks whole
- [ ] Automatic, Xbox or PlayStation. What Automatic shows on both handhelds is looked at and said in Comments; if it is wrong there, the default is the right one of the other two
- [ ] In the game the buttons are the chosen ones. Switched off, they are the game's own. The game's files are untouched
- [ ] JVM tests with made-up files: telling Mods apart, a wrong file, one cut short, an import again, removing
- [ ] The ledger has its row. The owner gets a screenshot of the game with each kind

**From the owner:** the file of Better Button Icons (Nexus 60, version 2.0). It never goes into the repo.
