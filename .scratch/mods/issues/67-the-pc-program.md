# 67: The PC program that finds and sends Mods

**What to build:** A small program for Windows that finds the Mods which Upstream's launcher has finished, and sends them to the App over the home network. The Player types an address and a code, ticks what to send, and can walk away.

**Stories:** 40 to 46, 49

**Blocked by:** 66 (HD Models+ and Body Sculpting)

**Status:** ready-for-agent

- [ ] One file that runs on Windows 10 and 11 without an install, without administrator rights and without developer mode on the handheld
- [ ] It finds the launcher's data folder by the launcher's own rules, or lets the Player pick it, and lists the finished Mods with their size. It changes nothing on the PC
- [ ] The App's "Receive from a PC" shows an address and a code that is new each time, and listens only while that page is open or a transfer runs
- [ ] The program calls the App, so that Windows asks for no exception. It also looks for the App in the network by itself; where that doesn't work, the address is typed
- [ ] It works over Wi-Fi, and over a USB cable with the handheld's connection shared. Both are tried, with their speeds in Comments
- [ ] Without the right code nothing is taken and nothing told. After a few wrong ones the App stops listening
- [ ] The App takes only the kinds of files that these Mods have, only into their own place, whatever path is sent, and never more than was announced
- [ ] Each file is checked by size and SHA-256. A transfer that broke off goes on where it was, after either side was closed too
- [ ] The space is checked before it begins. Both sides show how far it is, and the handheld goes on with the screen off
- [ ] Afterwards the Mod is ready on the Mods page, as if it had been picked as a folder
- [ ] JVM tests for the App's side: a wrong code, a wrong checksum, a path that leads elsewhere, too much data, a break. A test of the program against the App's side on the PC
- [ ] HD Textures whole to the Thor Max, broken off once by Wi-Fi off and once by closing the program
- [ ] The program holds nothing of Upstream's code and nothing of a mod's or the game's. Its source and how to build it are in the repo; publishing it is the owner's decision
- [ ] A security review of the App's listening side
- [ ] The owner sends one Mod themselves, by the page's words alone
