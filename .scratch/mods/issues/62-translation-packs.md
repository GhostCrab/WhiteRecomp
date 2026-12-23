# 62: Translation packs

**What to build:** The Player adds translation packs, chooses one, and the game's menus, texts and subtitles are in that language.

**Stories:** 15 (texts and pictures together), 35, 36

**Blocked by:** 59 (Better Button Icons, picked from a file), 61 (The Seventh Ark fixes)

**Status:** ready-for-agent

- [ ] A pack in Upstream's format is recognized as a ZIP or a folder, and listed with its name, author, version and base language. One for another game is refused with a sentence
- [ ] Several can be there, one or none is on, and each can be removed
- [ ] Texts, subtitles and whole files of the pack are in the changed set. Lines and files that it leaves out stay the game's own
- [ ] The game's text option goes to the pack's base language when it is switched on, and back to the Player's choice when it is switched off. Meanwhile the options page says why it can't be changed
- [ ] A line that the game couldn't show is named, and the rest of the pack still works
- [ ] It works together with the Seventh Ark fixes, HD fonts and button icons
- [ ] **Against Upstream's launcher on the owner's PC:** a small pack made for the test, every changed entry the same byte for byte once unpacked
- [ ] JVM tests: the text there and back with its codes, accents and Japanese; a pack with missing lines; a broken one
- [ ] On a handheld: a menu and a subtitle in the changed language. The ledger has its rows. The owner gets a screenshot
