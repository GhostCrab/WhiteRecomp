# Decisions: smaller cutscenes (interview of 2026-12-24)

The owner's answers, from which the spec is written. Vocabulary: `GLOSSARY.md` (**Cutscene**, **Smaller cutscene**).

## Decided by the owner

1. **Three choices** in place of today's "Include cutscenes": Original, Smaller, None. Smaller becomes the default once the trial shows that it works and looks good. No limit is set on how long converting may take.
2. **Language:** Original fetches only the cutscenes of the language set under Voices, the other language as an extra. **Smaller is English only for now,** on the handheld and on the PC.
3. **Quality:** two levels, Good (about Upstream's) and Smallest, and no technical settings. The owner picks them from sample clips of the trial. If no difference is seen, there is one level.
4. **When the handheld converts:** in setup after the Build and the shaders, in the background, with the screen off too. The game is playable meanwhile. Converting pauses while it runs, and on a low battery as the Build does. A cutscene that isn't ready is skipped. Home shows how many are done.
5. **The original is deleted** as soon as its smaller one has been checked. A Player who has the originals gets "Make smaller", which says that going back means downloading them again.
6. **The PC program converts,** with tools that the Player downloads: Upstream's converter and FFmpeg. It looks for them on the PC, and otherwise says where to get them. We ship neither.
7. **The App tells the PC program the quality** when it connects. The program shows it and lets the Player change it.
8. **On the PC** the game's folder stays untouched. One cutscene at a time is converted into a folder of the program's own, and deleted there once the handheld has it. MP4s that Upstream's launcher made already can be sent as they are.
9. **Voices changed later:** the option says when that language's cutscenes aren't there, offers to get them (for Japanese the originals), and asks whether to delete the others, with the space that frees. Until then they are skipped.
10. **None deletes** the cutscenes that are there, originals and smaller ones, after a question that names the space.
11. **Repair** counts a smaller cutscene as whole and makes only a damaged one anew.
12. **Before the download** setup names both sizes, what is downloaded and what is left, and offers "I'll send them from my PC", which skips the download. The question about mobile data counts the whole download.
13. **An update changes nothing by itself** for Players who have the App already. The choices are in Settings.
14. **Order:** the trial, then converting on the handheld, then the PC program, as a ticket of its own after the Mods' ticket 67. If the trial fails, the PC program comes first and is the only way to Smaller. Picking a folder of MP4s by hand is dropped.

## Facts found

- **Size and length:** 18 files with 106 cutscenes and 21.4 GB for each language, 3.7 hours, all 1280x720 (stored as 1280x736) at 29.97 frames a second. The largest file has 3 GB. The shortest, `z020_us`, has 28 s and 46 MB. No upscaling: there is no more detail to show.
- **The size to expect** is 7 to 10 GB for one language at Upstream's quality. The opening movie went from 273 to 132 MB; Upstream speaks of 15 GB for both languages.
- **The decoder on the device** is the game's own `bink2w32.dll`, translated, and part of the Build. So converting comes after a Build. Feeding an encoder with it is unproven. Ticket 69's way of running the game's library without playing is the model for it.
- **On the PC** FFmpeg 9.0.2 reads these files' container and sound but not their picture. Upstream's `bink2mp4.exe` does, with the DLL of the Player's own game; it names the options `--dll`, `--ffmpeg`, `--crf`, `--preset`, `--threads`. Upstream's launcher unpacks it and an `ffmpeg.exe` into `WhiteRecomp_data/tools` at a Build for the PC or at Convert Movies, not before.
- **Its `probe` command writes `probe_bgr.raw`** into the folder it is started in.

## Why the owner's first APK had no cutscenes

- The Runtime's log on both handhelds says of the opening movie "skipped (no MP4 (not converted); Bink2 did not open it either)". Upstream's Android packer takes only MP4s that Convert Movies has made, and a 4 KB stand-in for each original. The app was installed on 2026-12-20; the PC's first MP4s are from 2026-12-22.
- **Format that plays:** H.264, 8 bits, 4:2:0, limited range BT.601, 1280x720, with AAC sound in 5.1, as Upstream's converter makes it. On a Snapdragon 8 Gen 2 it plays at full speed, and only the chosen language's files are needed (ps4star/WhiteRecomp issue 20). The Runtime opens Android's decoder by the file's own type, so H.265 may play too: untested.
- **A `.heads` file is needed beside each stand-in,** by the Runtime's code (`host_movie_convert.c`, `hle_bink.c`): without it only the first cutscene of a file is found, and 88 of the 106 English ones would be skipped although their MP4s are there. Upstream's launcher writes it only at Discard Movies. The App and the PC program always write it. Untested.
- **No MP4 cutscene has played on the owner's handhelds yet.** So the trial begins with two that Upstream's converter made: the opening movie, and one from the middle of a file.

## For the trial

It waits until the Mods' run of 2026-12-24 is done with the handhelds. In this order: the two MP4s play on both handhelds; `z020_us` is converted on the Nova; time, heat, size and picture are measured; sample clips of the quality levels for the owner.
