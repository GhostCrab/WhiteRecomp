# 60: HD Fonts and GUI

**What to build:** The Player picks the mod's archive and gets sharp fonts and menus. The archive is large and a RAR, so the import learns to check the space, show how far it is, go on with the screen off, and be cancelled.

**Stories:** 10, 11, 34, 52

**Blocked by:** 59 (Better Button Icons, picked from a file)

**Blocks:** 65 (HD Textures from a folder)

**Status:** ready-for-agent

- [ ] First: a reader for RAR 5 whose license fits GPL-3.0-or-later and that runs on Android 10 and newer. libarchive's is the first to look at. Upstream's own reader has no license and isn't taken over. If none fits, only an unpacked folder or a ZIP of it is taken, and the page says how to make one
- [ ] Before it begins, the import says how much space it takes and what is free, and refuses with a sentence when it doesn't fit
- [ ] It runs with a notification and progress, goes on with the App out of sight and the screen off, and can be cancelled. A cancelled one or one that was cut short leaves nothing in use, and picking the file again goes on with what is whole
- [ ] Each file is checked against the archive's own checksum
- [ ] In the game, fonts and menus are the sharp ones; the log's line of the Runtime says how many it knows. Switched off, they are the game's own
- [ ] It works with Better Button Icons on at the same time
- [ ] On the Nova: memory and frame rate with it and without, in a menu, the field and a battle, by the frames check there is. A clear cost is said on the page
- [ ] JVM tests: space, cancelling, going on, a broken file
- [ ] The owner gets screenshots of the same menu with and without it

**From the owner:** the file of HD Fonts and GUI (Nexus 67). It never goes into the repo.

## Comments

### The RAR reader

Built 2026-12-24, without a handheld: `io.whiterecomp.android.core.rar` in the core. The ticket stays open; its first item is to be ticked once the reader has run on a device, which is unseen.

**Routes**

| Route | License | RAR 5 | Android 10+ | Size and build | Upkeep | Came of it |
|---|---|---|---|---|---|---|
| libarchive in C | BSD-2 for `archive_read_support_format_rar5.c`, its `COPYING` BSD too: fits | yes | would compile with the NDK; the NDK has no libarchive to link | a second native library (the rar5 source alone is 4363 lines and needs libarchive's core, a `config.h`, zlib); `scripts/check-release-apk.sh` refuses it until named; compiled size not measured | follow its releases (3.8.12 is of 2026-12-22) | not taken |
| junrar (Java, exists) | UnRAR's license (its `LICENSE`): doesn't fit GPL-3.0-or-later | 8.x has RAR 5 classes | not tried | | | not taken: license |
| 7-Zip-JBinding-4Android (native, exists) | LGPL-2.1 by GitHub, and it wraps 7-Zip, whose RAR code carries UnRAR's restriction | yes | yes | native | last push 2025-09 | not taken: license |
| Upstream's `launcher_src/rar5` | none | | | | | not opened |
| Own reader in Java, after the published format and libarchive's decompression | GPL-3.0-or-later, with libarchive's BSD-2 notice in `Unpacker.java` and in the APK (`assets/licenses/rar-reader.txt`) | yes | Animal Sniffer passes; unseen on a device | about 1200 lines, 50 KB of classes before dexing, no dependency | ours; the format has had one change (RAR 7) since 2013 | **taken** |

**The real archive** (HD Fonts and GUI 4.1, standalone; 431,917,625 bytes): RAR 5 (compression version 0), 2248 entries (2199 files, 49 folders), 3,362,281,256 bytes unpacked, the largest file 33,554,560. Not solid, not encrypted, one volume. 2199 files of method 3 with a 32 MiB dictionary, the folders stored. CRC32 on every file, no BLAKE2sp. A quick-open record, no recovery record. 2196 `.dds`, 2 `.txt`, 1 `.dll`; all but `version.dll` and `README.txt` lie in `hd_textures/`.

**Measured on the PC** (`./gradlew :pc:rar --args="ARCHIVE [FOLDER]"`, JDK 17): listing 0.04 to 0.2 s; unpacking and checking without writing 4.4 to 4.9 s (690 to 760 MB/s), writing the files 7.3 s; it runs in a 40 MB heap. Every checksum fits, and the 2199 unpacked files and 50 folders are byte for byte those of 7-Zip 24.09 and, the files, of Windows' `tar.exe` (bsdtar, libarchive 3.8.9). On a handheld: unseen.

**Other archives:** libarchive 3.8.1's test files of RAR 5 (read from the PC's temporary folder, none in the repo). Those that are whole (solid ones, ARM filter, BLAKE2sp, made on Windows and Unix) came out as 7-Zip's; each file of the two solid ones, unpacked alone, too. Volumes and passwords were refused with their reasons; the damaged ones each ended in a `RarException`. Three differed at first (old versions of files, hard links): now refused.

**Interface**

- `RarArchive.open(RarSource)`: reads all headers, unpacks nothing. `RarSource.open()` gives a new `InputStream` each time, so any document of Android's picker works; data is passed over with `skip`, which is a seek for a local file.
- `entries()`: `name()` (relative, "/", checked), `kind()` FILE, DIRECTORY or LINK, `size()`, `checksum()`, `solid()`, `isContent(InputStream)`. `unpackedSize()`.
- `extract(wanted, sink, cancelled)`: `RarSink.open(entry)` gives the stream, `complete(entry)` comes only when the file is whole and its checksum fits.
- `RarException` with `reason()`: NOT_RAR, OLD_VERSION, ENCRYPTED, VOLUMES, DICTIONARY_TOO_LARGE, NEWER_COMPRESSION, UNSUPPORTED, UNSAFE_NAME, BROKEN, CHECKSUM, CANCELLED. A failure of the source or sink stays its own `IOException`.

**Going on after a break:** leave out in `wanted` what is whole already. A file that isn't solid is then passed over unread. In a solid group the files before a wanted one are unpacked again without being written: it costs their unpacking time (about 5 s on the PC for this archive's size, were it solid) and no storage.

**Limits:** dictionary 64 MiB; 100,000 entries and 4 Mi characters of names. Refused: RAR 4, RAR 7's compression, passwords, volumes, hard links and files saved as references, older versions kept beside files, an entry without a checksum or a size. Symbolic links and junctions are listed and never made. A self-extracting `.exe` isn't searched for an archive. Recovery records aren't used.

**Memory:** the window is at most 64 MiB, 32 MiB for this archive; buffers beside it under 1 MiB for what WinRAR writes, 24 MiB at the format's most. All on the Java heap.

**For the import**

- `complete` is the only sign that a file is whole: write beside its place and move it there on `complete`. A file opened and never completed is broken.
- Ask `unpackedSize()` against the free space before `extract`. It is the headers' word; a file never gets more than its own.
- Two entries may differ only in the case of letters, or be a file and a folder of one name: Android's shared storage takes the first for one. The reader doesn't look for that.
- The archive holds `version.dll` and `README.txt` beside `hd_textures/`: they are not for the handheld.
- Make no folders or files for a LINK.

**Claims of the review that fall to the reader** (`RarArchiveTest`)

- "an archive can't write outside its place": `namesThatLeadOutOfTheFolder`, `linksAreListedAndNeverGiveBytes`. The sink makes the paths: that they stay inside is the import's to keep for what it derives itself.
- "nor more than was checked for": `neverMoreBytesThanTheHeaderSays`, `neverAByteMoreThanTheHeaderSaysAlsoWhereNoMatchRunsOver`, `aSizeThatPromisesMoreThanTheDataHoldsIsBroken`.
- "cut off at any moment never looks whole": `anArchiveCutOffAnywhereIsRefused`, `aWrongChecksumIsRefusedAndTheFileNotSaidToBeWhole`, `cancellingStopsBetweenBlocks`. A killed App: the import's.

The tests write their archives themselves (`RarWriter`, `RarBlocks`). They passed at once with the code, so eight faults were planted in a copy under `.tmp/`: each fails a test (one, the bound on literals, only after its test was added).

**Decided without asking**

- The reader in Java instead of libarchive: no native library, no NDK build, runs in the JVM tests, and its speed and memory are no problem.
- Hard links and references, and archives with old file versions, are refused rather than copied or left out in silence.
- The license notice lies in `app/src/main/assets/licenses/`, which `check-release-apk.sh` now lets through; ticket 37's page can show it from there. No screen shows it yet.
