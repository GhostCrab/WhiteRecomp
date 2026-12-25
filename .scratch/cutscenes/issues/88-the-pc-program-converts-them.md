# 88: The PC program converts them

**What to build:** The Player connects the handheld and presses Start. The PC converts the cutscenes of the game that is on it, in the quality set on the handheld, and sends each as it is ready.

**Stories:** 40, 42 to 45, 48 to 50, 54

**Blocked by:** 81 (Converting on the handheld, tried out: the two levels), 87 (The PC program sends finished cutscenes)

**Blocks:** None

**Status:** ready-for-agent

- [ ] The program finds Upstream's converter in the data folder of Upstream's launcher, by the launcher's own rules, and FFmpeg there or where Windows finds programs. Each can be picked by hand
- [ ] If one is missing, it says in a few steps what to download, from where, and what to press: the launcher unpacks both at its first Convert Movies, which can be stopped at once. The way back to Start needs no restart. **We ship and download neither**
- [ ] An FFmpeg that lacks what is needed, and a converter of another version that takes other options, are named as the reason
- [ ] The App tells it the quality when it connects. It is shown and can be changed, with the values of ticket 81 that look like the handheld's
- [ ] One cutscene at a time is converted into a folder of its own, sent, and deleted once the App has confirmed it. The next is converted while one is sent
- [ ] The space on the PC is checked before. Nothing is left behind at the end, after Stop, or after the next start if it was ended
- [ ] The game's folder is only read, and nothing appears in it or in the folder that the program was started from: Upstream's converter writes a file where it is started for one of its commands
- [ ] Finished cutscenes beside the game are offered first, as in ticket 87
- [ ] A break on either side, or the handheld gone for a while: it goes on, and converts nothing again that has arrived
- [ ] One that can't be converted is named, and the others go on
- [ ] The computer stays usable: the converter leaves it one core at least and runs at low priority
- [ ] A test on the PC with the shortest cutscene: tools found, tools missing, a break, Stop
- [ ] On one handheld: two files from the PC to playing. One look at the same scene from the PC and from the handheld in both levels
- [ ] The time for all English cutscenes on the owner's PC, once, with what is left behind on both sides
- [ ] The owner does it once by the program's words alone. The ledger has a row on the converter's options and where the launcher keeps it
