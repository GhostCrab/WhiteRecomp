# 61: The Seventh Ark fixes, and the game's data changed without touching it

**What to build:** With the Airship option on, the Seventh Ark has a complete map and its texts. It is the smallest Mod that changes entries of the game's archives, so the way to do that comes with it: read an entry, change it, and lay it beside the archive for the Runtime.

**Stories:** 14, 16, 17, 37, 50, 51

**Blocked by:** 58 (The Mods page, with Hard Mode)

**Blocks:** 62 (Translation packs), 63 (Randomizer: the Crystarium and enemies), 65 (HD Textures from a folder)

**Status:** ready-for-agent

- [ ] (Ticket 70 of the shaders needs the same reading. If it was built first, that is used and only the writing is added)
- [ ] The core reads the game's lists of files and single entries out of the archives, within the small memory an App has, and writes a changed set as the Runtime takes it. The game's files are only read
- [ ] For the Airship option on, the set has the Seventh Ark's map pieces and texts, for both voice languages when both are there. With it off, there is no set
- [ ] The set is made in the background after a change, looked at again at Play, and made anew only when what it was made from has changed: the choices, the archives' sizes and dates. A repair or a move of the game is such a change
- [ ] Never while the game runs. A change made then waits for its end
- [ ] When it can't be made, Play says why and offers to play without it. Nothing half made is ever in use
- [ ] The Runtime's log says that it took the set; if it didn't, the Mods page or the option says so after that start
- [ ] **Against Upstream's launcher on the owner's PC:** the same game and option, every changed entry the same byte for byte once unpacked. A command of the PC module makes the App's side. How the launcher was set up is noted, in a folder of its own, with the Steam game unchanged by checksums
- [ ] JVM tests with small made-up archives: reading, changing, writing, reading back; made anew and not made anew; cut short; too little space
- [ ] The formats relied on are in the ledger
- [ ] That the game starts and plays with the set is tried on a handheld. The Seventh Ark itself can only be reached after the ending, so seeing it is the owner's, some day
