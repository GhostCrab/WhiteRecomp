# Shaders before they are needed: findings of 2026-12-23

The owner sees things pop in and asked whether shaders can be compiled ahead, as other apps do in a "build shaders" step. **Nothing is built.** Written for `/to-spec` and `/to-tickets`; ticket numbers go on from 68.

## Found out

**What the Runtime does** (read in v0.0.43's `vk_d3d9.c`)

- What the driver compiles is a **pipeline:** a vertex and a pixel shader with the drawing's settings (blending, depth, formats, vertex layout, samples)
- A pipeline that isn't ready when something is drawn is made in the background, and **that thing is left out of the picture until then.** So things pop in. `XRC_VK_PIPE_WAIT_MS` and `XRC_VK_PIPE_BURST_MS` make the game wait for it instead, up to so many milliseconds a frame or a burst; 0 since Upstream's 2026-12-20, 100 before. Waiting had cost up to 1.5 s at 7 fps in one encounter on Upstream's PC
- `vk_pipelist.bin` keeps every pipeline the game has needed: hashes of the two shaders and the settings, 272 bytes each, no shader code. When the game loads a shader, all listed pipelines whose two shaders are there are made at once, before anything asks. `vk_pipelines.bin` is the driver's own cache, only good for the same driver and chip
- `XRC_VK_PLIST_SEED` names **a second list, read only,** meant for one "recorded playing through the game". Neither Upstream's launcher nor its Bundle has one. It takes a line in `ff13.cfg` and no hook or Build
- On Android the builders are as many as the small background cores, 4 on both handhelds

**What the handhelds have collected,** by the App and by Upstream's own app, all in chapter 1: 1,018 and 681 on the Nova, 220 and 426 on the Thor Max, 1,287 different ones together. 353 of them are for anti-aliasing. Of the App's lists, 213 of the Thor's 220 are in the Nova's too, though the screens' sizes differ. The Nova's cache has 15 MB for its 1,018

**What the game's files have** (the owner's Steam copy, only read; hashes compared with the lists)

- The shaders lie there as they are given to the Runtime: 127 vertex and 20,641 pixel shaders in the whole game, found in seconds once the archives are read. Of those in the lists, 33 of 33 and 455 of 457
- For all 424 known pairs whose pixel shader is in the archives, the vertex shader is in the same entry. Taking every vertex shader of an entry gives 85,490 pairs
- **The settings aren't known from this.** Guessing them from what other pixel shaders with the same vertex shader use foresees half (357 of 934 with two guesses each, 501 with eight). They must be somewhere in the models' materials or the game's code

**Not known**

- How many pipelines the whole game needs. At the ratio of the lists (about two for each pixel shader, without anti-aliasing) it would be some 40,000, and at the Nova's 15 KB each some 600 MB. The Runtime reads the whole cache into memory at its start, which the Nova may not have room for
- Whether the Runtime can be brought to make pipelines without the game being on the screen. The likely way: the game's library runs in a mode of ours and is given every shader of the files, and its own list and builders do the rest
- How long a pipeline takes on the handhelds, and whether those of an area are ready before it is seen when the list has them

## Decided

The owner answered [1], [4], what "everything" means and the page. The rest are suggestions of the agent's that they didn't object to, marked (s).

- **The cause is shaders** [1]: things pop in the first time only, and never again, also after a restart
- **The Launcher prepares every shader in the game before play.** "Everything means every shader in the game", not only those that somebody has met. How long it takes is seen in testing. So finding out the drawing settings for all of them is a part of the feature, not an extra: from the materials in the game's files if they are there, else by preparing each likely setting
- **It is on by default, and can be skipped** by a Player who wants to start right away
- **Changing the graphics driver makes it run again**
- **The Launcher has a page for the prepared shaders:** size, how many are ready of how many, when; Prepare now (what is missing), Rebuild (delete and make again), Purge (delete)
- (s) In setup it comes right after the Build. Later it comes at Play when something is missing, with progress and "Skip and play", and then starts the game. Skipped, it doesn't ask again until something has changed
- (s) Each driver has a set of its own, so that going back costs nothing. Today the Runtime overwrites the one with the other. Each can be purged by itself
- (s) A new driver version, another anti-aliasing setting and a longer list are treated alike: only what is missing is made. It prepares for the anti-aliasing setting in use
- (s) Purge keeps the small list of what the device has learned
- (s) The App stays open with the screen on; leaving pauses it. If it can run in the background, it does, with a notification
- (s) The App brings a starter list: what the two handhelds have, then what the owner's play and the agent's runs with the test Saves add. It is what there is until every shader is covered, and a check on that afterwards. Other Players' lists only once the App is public
- (s) What isn't prepared still pops in, as now. An option makes the game wait for it instead
- **First a measurement:** time and size for a pipeline, how long the known ones take, and what a whole cache does to memory and the game's start on the Nova. If the whole set doesn't fit there, the owner gets the numbers
- A spec of its own, after the others. It depends on none of them
