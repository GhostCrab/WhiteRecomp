# The owner's decisions of 2026-12-23, and a draft for the next spec

Notes from the interview after tickets 16, 17 and 19 to 23. **Nothing here is built yet.** The spec made from it is `.scratch/saves-and-first-beta/spec.md`, which counts where the two differ; its tickets are 26 to 44 beside it, in place of the draft A to P below. The earlier list of open decisions is in this file's history (`8bf9633`); its numbers are in brackets. ADR 0005 and `GLOSSARY.md` (Save, Backup, Sync, Conflict) hold what belongs there.

## Decided

**Saves**

- **A Conflict is always asked about** [6, 7, 11a]: on the first Sync, on a later one and before Play. The question shows both sides' chapter, place, play time and date. The Player keeps one, keeps both, or skips it: then the game can be played, and that Save isn't synced yet. The one that loses becomes a Backup. This replaces "Steam's copy wins on the first sync" and "the newer one wins"
- **Keep both** gives one of them a free number
- **The App has a Saves page to manage Saves and Backups:** make, name, restore, delete, export to a folder, import from one, and "Back up all". A Backup is of one Save. Restoring backs up the present one first
- **Backups that the Player made, and those of a Conflict,** stay until the Player deletes them. Of the App's own, the newest 10 for each Save stay [11]
- **Backups outlive an uninstall**
- **Steam Cloud is part of that page,** with Syncs the Player starts. The agent's reading, **to be confirmed:** each Save says whether it is in step with Steam, only on one side or in Conflict; "Sync now" is for all, "Send to Steam" and "Get from Steam" for one; these work with the automatic Sync switched off, and back up whatever they replace

**Going public** (ADR 0005)

- For everyone in the end [3]. It stays in this repo; the page for a GitHub token and the plan of a private repo go
- ps4star is asked before the first beta. The owner approves the text. No means nothing is published; four weeks without an answer means the owner decides again
- Name "WhiteRecomp for Android (unofficial)", an icon of its own that the owner picks from three, the ID stays `io.whiterecomp.android`
- Releases begin as betas, with a page of the libraries' licenses in the App [4]. The first normal release waits for a longer playtest, the first real Sync and the test under strict rules
- New commits use GitHub's private address for the owner's email. The name `rpielow` stays, and so does the history
- `.github/workflows/app-release.yml` goes into CLAUDE.md's list [35]

**The owner's Steam Saves serve as test Saves** (the owner's idea)

- They are in chapters 7 and 8, at 12 hours, where the handhelds' are in chapter 1. That opens paradigms, the Crystarium and later battles to the checks. They aren't late game: the story has 13 chapters
- **Always copies, under numbers that nobody uses,** and with the automatic Sync off. A copy may be saved over, unlike the owner's own. Afterwards it goes from the game's folder and from the Shared save folder, where the Runtime puts it too, and the owner's are compared with before
- They are the owner's: never in the repo, a release or a shared log

**The rest**

- A download asks once when Android calls the connection metered [1]
- In setup the Build begins by itself after Prepare; a later one waits for a press [16]
- A notification when a Build is done, and one when it failed [19]
- Home has a line for a problem with the Sync that the Player has to fix, not for being offline [10]
- The strict rules are tried on the Nova with its maker's own switch, then switched off again [2]
- Everything else stays as built: [8, 9, 11 to 15, 17, 18, 20 to 33a]. A pushed tag publishes at once [23]
- **Left for later:** whether the Sync is on by default [5], after the first real one; a smaller APK [25]; the wording [34]

## Found out

- **The owner's Saves clash in every number that both sides have.** Steam has 00 to 03: chapters 7 and 8, 11 h 48 min to 12 h 18 min, from 2015 and 2022. The Thor Max has 00 (chapter 1, 4 min) and the Nova 00 to 02 (chapter 1, up to 3 h 10 min), all of December 2026. The rules as built would have replaced those of the handhelds, and "the newest wins" those on Steam. **The Sync stays off on both until Conflicts are asked about**
- **A Save names itself:** from byte 8 on, plain text with the chapter's number and title, the place and "Play Time: 011:48:30" (read in eight of the owner's)
- **The game loads a Save under another number:** a copy of 00 as 05 was listed first by its date and loaded on the Nova. It still calls itself "Save Data 01", so that number is inside the file. The copy is deleted again, and the owner's Saves are as they were
- **The Runtime copied that new Save into the Shared save folder by itself,** at once. So "Keep both" and an import show up there too
- **Both handhelds have a system setting `enforce_switch_selinux`,** 0 now, so the maker's settings app should have a switch. Not found on the screen yet, and never tried
- **Upstream still has no license.** GitHub's "Other" is its list of third-party licenses

- **Copies of all eight Saves, from both sides,** are on the owner's PC in `%LOCALAPPDATA%\whiterecomp\saves-2026-12-23` (`steam`, `thor`, `nova`, with their SHA-1 in `sha1.txt`). They are test Saves, and the copy of both sides that ticket F needs, unless the owner plays on before that

## Still to find out, by the agent

- Whether a Save of the PC game loads on the handhelds. The Runtime is made for it, and nobody has tried it here
- Which folder an app may write to without a permission that outlives an uninstall, and whether the App can read it after it was installed again (Android 10, 11 and newer)
- Which file the game writes when the Player saves over one whose number inside differs from its name
- How many numbers the game knows, for "Keep both" when none is free

## Draft of the tickets

Seams: the two there are. Seam 1, the core's JVM tests with a scripted Steam, a scripted cloud and real files in a temporary folder; seam 2, the handhelds. No new one.

| | Ticket | Blocked by |
|---|---|---|
| A | The Saves page lists each Save by chapter, place, play time and date | none |
| B | Backups: make, back up all, name, restore, delete; in a folder that outlives an uninstall, with those there are brought along | A |
| C | Backups exported to a folder and imported from one | B |
| D | A Conflict is asked about: keep one, keep both, skip; also before Play | A, B |
| E | Each Save's state on Steam, "Sync now", "Send to Steam" and "Get from Steam", also with the automatic Sync off; Home's line for a problem to fix | D |
| F | The first real Sync, with the owner, after a copy of both sides (from ticket 20) | D, E |
| G | A metered connection is asked about; the Build begins by itself in setup; its two notifications | none |
| H | The token's page and the private repo's plan go | none |
| I | The name and the icon, picked by the owner | none |
| J | The libraries' licenses in the App | none |
| K | The Build and the game under strict rules on the Nova (from ticket 09) | none |
| P | What only a later Save shows, with copies of the owner's Steam Saves: paradigms and the quick paradigm option, the button for them (L1), four times the CP, item drops, max CP, and the Dock's options in a battle (from ticket 09) | none |
| L | The message to ps4star, approved and sent by the owner | none |
| M | The signing key and the first beta, with the owner (from ticket 21) | H, I, J, L |
| N | An update from one beta to the next, by the owner on the Nova (from ticket 22) | M |
| O | The first normal release | F, K, N, a longer playtest |

## Hands-on, by the owner

- **Done:** a while of play on the Thor Max, "it looked good"
- **When there is time:** sign in by password on the Nova, then Repair there with cutscenes off; the Dock by hand, and a pause with sound in a battle and in a cutscene; Home and back into the game; the Power line unplugged, on both; the game with the Nova's Wi-Fi off; the wording. With P done by the agent, what is left for the owner is how it feels
- **Later:** F, I, L, M, N
