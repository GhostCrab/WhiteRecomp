# 69: Compiling without playing, tried out

**What to build:** A trial that answers whether every shader can be prepared ahead at all: can a hook of ours give the Runtime shaders to compile without the game being played, how long does it take, how large does it get, and what does it do to the memory?

**Stories:** 38

**Blocked by:** None (can start immediately)

**Blocks:** 71 (Prepare now, on a Shaders page)

**Status:** ready-for-agent

**From ticket 68, as a first figure:** on the Nova with Turnip and an empty cache, the four small cores made about 80 combinations a second as an area loaded beside the running game (205 in 2.6 s). At that rate the starter list's 1,725 take some 22 seconds, and 40,000 some 8 minutes. A copy of the Runtime's `vk_d3d9.c` with one counting line, compiled on the PC with the NDK and linked on the device, gave the numbers in seconds; how is in that ticket's Comments.

- [ ] The game's library starts in a mode of ours as far as its graphics, a hook gives it shaders from the Player's files, and its own list and builders compile the combinations. Or what stands in the way, and what else there is
- [ ] Nothing of the game is heard or seen, its own start isn't reached, and no Save and no option is read or written
- [ ] Whether it works with no picture on the screen, so that it could run in the background
- [ ] On both handhelds, with Turnip and with the device's own driver: time for a combination with the four small cores and with all of them, and bytes for a combination in the cache
- [ ] What a cache of 1,000, 10,000 and 40,000 combinations does to the game's start, to its memory in play and to the frame rate, on the Nova first. For the large ones, made-up variants of known combinations will do
- [ ] Whether a compiled combination is found again by the game: a walk through chapter 1 after the trial adds nothing new and has nothing popping in
- [ ] Which options need other combinations than the default: each graphics option that could, tried once, by the device's list
- [ ] What happens when the driver can't take one: the process ends, or an error comes back
- [ ] The figures are in Comments, with what they mean for 40,000 and for the Nova. **If the whole set won't fit there, the owner gets the numbers and the two ways on of the spec before ticket 74 is begun**
- [ ] The trial's code is on a branch of its own, named here, unless it is good enough to go on with in ticket 71. The handhelds have the App, the game library, the lists and the caches of before
