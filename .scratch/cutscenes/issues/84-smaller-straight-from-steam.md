# 84: Smaller, straight from Steam

**What to build:** A Player without cutscenes picks Smaller, and the handheld gets them one file at a time: download, convert, check, delete the original. The 21 GB never have to fit.

**Stories:** 1, 3, 4, 17, 19, 20

**Blocked by:** 83 (Make smaller)

**Blocks:** 85 (Smaller in setup and on Home)

**Status:** resolved

- [x] The Cutscenes page has Smaller beside Original and None, with both sizes: what is downloaded and what stays *(seen on the Nova)*
- [x] One original at a time is on the device beside the smaller ones. The next is downloaded when there is room for it, so that the converter needn't wait where there is space for two *(JVM: `theNextIsDownloadedMeanwhileWhereThereIsRoomForTwo`)*
- [x] The space needed is that of the result, the largest original with its smaller ones, and a margin. It is said before, and looked at again before each file *(JVM: `theSpaceForTheDownloadIsLookedAtBefore`, `theRoomThatIsAskedForIsEnoughForAll`)*
- [x] On a metered connection it asks once, with the whole amount to come. A yes counts to the end *(JVM; the question itself is the one of the game's download)*
- [x] A lost connection is waited for as in the game's download, and what is there is converted meanwhile *(JVM; Wi-Fi off belongs to the last item)*
- [x] While the game runs, neither downloading nor converting goes on *(JVM: `nothingChangesWhileTheGameRuns`)*
- [x] Not signed in to Steam any more: it says so, and goes on after the sign-in *(JVM, and seen on the Nova in the test App, whose sign-in was taken away and put back: no real one was ended)*
- [x] Cut short in a download, between download and converting, or in converting, it goes on from there *(JVM: `cutShortAnywhereItGoesOnWhereItWas`)*
- [x] Originals that are there already are used, and only the rest is downloaded *(JVM)*
- [x] JVM tests with a Steam of the test's own: each of the above, and that never more originals are there than allowed
- [x] On one handheld: two short files from Steam to playing, with Wi-Fi off once *(the Nova, from the real Steam, below. The press itself was tried in the test App: it is for all 18 files)*

## Comments

Seen on the Nova: `z020_us` and `z022_us` from the real Steam to playing, with Wi-Fi off for 40 s in between; the rest in the test App with a folder as its Steam.

- Never more than two originals at once beside those that were there. The space is looked at before each file
- A metered connection is asked about once, with all that is to come. A no before anything has changed takes the choice back; later it pauses
- After 40 tries without a connection, 20 minutes or more, it stops and says so
- A part of an original stays and is gone on with

**Not seen on a device:** a game, a low battery or too little room during a download; a sign-in that Steam itself ended.

**Open (owner):** the new words, from the pictures `84-*.png`.

The full notes are in git: `git show 1ca9384:.scratch/cutscenes/issues/84-smaller-straight-from-steam.md`.
