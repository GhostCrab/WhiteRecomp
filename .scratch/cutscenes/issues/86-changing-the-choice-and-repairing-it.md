# 86: Changing the choice, and repairing it

**What to build:** No choice is for ever: from Smaller to Original, to the other quality or to None, a damaged cutscene made again, and the cutscenes taken along when the game moves. Ends with one run over all English cutscenes.

**Stories:** 23, 24, 26, 32 to 35, 37, 38

**Blocked by:** 85 (Smaller in setup and on Home)

**Blocks:** None

**Status:** ready-for-agent

- [ ] From Smaller to Original: the size of the download and the space are said before. Each smaller one goes when its file's original is whole, and plays until then
- [ ] To the other quality: the originals are downloaded one at a time again, which is said before. The present ones play until they are replaced
- [ ] From Smaller to None: deleted after the question, with their index
- [ ] A choice changed while work is going on: it ends cleanly and the new one begins from what is there
- [ ] Voices changed to Japanese with Smaller there: the option leads to the page, which offers the Japanese originals and asks about the English ones
- [ ] Repair finds a damaged or missing smaller cutscene by the noted size and SHA-256, and makes only that file's again
- [ ] A move of the game takes the smaller cutscenes, their index and what is known of them along. A move that is cancelled leaves them whole
- [ ] JVM tests for each of these, each cut short once
- [ ] **One run over all English cutscenes,** once, on one handheld, begun with None: time, temperature, size, failures, whether anything needed a hand. The numbers in setup's words, on the page and in the spec are set by it
- [ ] By the Runtime's log, the first, a middle and the last cutscene of three large files play from their MP4s
- [ ] The owner watches a few, with subtitles, in both levels
- [ ] Release notes for the spec: storage, network, new failures and how each ends
