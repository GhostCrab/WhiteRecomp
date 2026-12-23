# Spec: Saves the Player manages, and the first public beta

Status: ready-for-agent

**Going public is in the backlog (the owner, 2026-12-23):** tickets 36, 37, 38, 41, 42, 43 and 44. A run over this spec (`/implement-spec`) leaves them alone, blockers resolved or not, and is complete when the other tickets are resolved. Only the owner takes one up, by naming it. What this spec says about going public stays the plan for then.

Vocabulary: `GLOSSARY.md` (above all **Save**, **Backup**, **Sync**, **Conflict**, **Shared save folder**). Decisions on record: ADR 0001 (the **Bundle** is fetched on the device), ADR 0002 (hooks before patches), ADR 0003 (the **Toolchain kit**), ADR 0005 (public from this fork). It builds on v1's spec, `.scratch/whiterecomp-android/spec.md`, which holds wherever this one doesn't say otherwise. The owner's answers behind it: `.scratch/whiterecomp-android/decisions-2026-12-23.md`.

## Problem Statement

The **App** does everything v1 set out to do on my handhelds: it signs in to Steam, downloads the game, **Builds** it and plays it. Two things keep me from relying on it and from giving it to anyone else.

**I can't trust it with my Saves.** I have played on my PC and on two handhelds, so the same Save numbers hold different games: on Steam, 12 hours in chapters 7 and 8; on the handhelds, my starts in chapter 1. The Sync as built picks a winner by itself. The first time, Steam's Saves would replace those of the handheld; after that the newer one wins, which could as well put a 4-minute start over 12 hours. What was replaced is put aside, but only in a list that tells me neither the chapter nor the play time, and that goes when I uninstall the App. I can't make a copy myself, can't take one to another device, can't see which Saves differ from Steam, and can't sync a single one. So the Sync is switched off on both handhelds.

**Nobody else can get the App.** There is no release, and nothing an App for everyone needs: a name and an icon that can't be taken for **Upstream**'s, the licenses of the libraries in it, a signing key. Upstream's maintainer hasn't been asked. The App still offers a page for a GitHub token that only a private repo needs. It has never run under the strict security rules that most Android phones enforce. And some later parts of the game, such as paradigms, have never been checked, because no Save on the handhelds reached them.

## Solution

**Saves become mine to manage.** Settings' Saves page lists every Save by chapter, place, play time and date. I can make **Backups**, name them, restore and delete them, export them to a folder and import them from one, and they outlive an uninstall. Each Save says how it stands with Steam. I can sync all of them at a press, or send one to Steam or get one from there, also with the automatic Sync switched off. When a Save differs on both sides and neither is simply the later one, the App asks me, showing both. I keep one, keep both, or decide later and play. Whatever is replaced becomes a Backup first.

**The App becomes something others can install.** It is called "WhiteRecomp for Android (unofficial)" and has an icon of its own. It shows the licenses of what it contains and needs no token. Upstream's maintainer is asked first; then a signed beta comes out on this fork's Releases, and later a normal release, once it has proved itself. On the way, the App gets a few things a new Player notices: it asks before a big download on a metered connection, goes from Prepare into the Build by itself, says when a Build is done, and says on **Home** when the Sync needs me.

## User Stories

### Seeing my Saves

1. As a Player, I want the Saves page to list each of my Saves by chapter, place, play time and date, so that I know which is which without starting the game.
2. As a Player, I want each Save to carry the name the game's own list gives it ("Save Data 03"), so that I find the same one in both.
3. As a Player, I want the date to be when the Save was written in the game, also for one that came from Steam, so that the date tells me which is the later game.
4. As a Player with the game in another language, I want the chapter and place shown as my game wrote them, so that they match what I see there.
5. As a Player, I want a Save whose description can't be read to be listed all the same, so that I never think it is gone.
6. As a Player without a Steam sign-in, I want the list and the Backups to work, so that managing my Saves doesn't depend on Steam.

### Backups

7. As a Player, I want to make a Backup of one Save, so that I can go back to it after trying something.
8. As a Player, I want "Back up all", so that one press covers me before I change something bigger.
9. As a Player, I want to give a Backup a name, when I make it or later, so that I recognize it among others.
10. As a Player, I want each Backup to show its chapter, place, play time and date, and why it was made, so that I pick the right one.
11. As a Player, I want to restore a Backup, so that it is the game's Save again.
12. As a Player, I want the Save that a restore replaces to be backed up first, so that restoring can be undone.
13. As a Player, I want to delete a Backup, after being asked once, so that the list stays short.
14. As a Player, I want my own Backups and those of a Conflict to stay until I delete them, so that the App never throws away something I chose to keep or might miss.
15. As a Player, I want the App to keep only the newest 10 of its own for each Save, so that they don't pile up.
16. As a Player, I want my Backups to outlive an uninstall, so that removing the App doesn't cost me my game.
17. As a Player who installed the App again, I want my earlier Backups back in the list, so that I can restore them.
18. As a Player who has used the App before, I want the Saves it already put aside to be in the new list, so that the change loses nothing.
19. As a Player, I want to export one Backup or all of them to a folder I pick, so that I can keep them on a card or carry them to another device.
20. As a Player, I want to import Backups from a folder, so that I can bring them from another device.
21. As a Player, I want to import a Save file taken straight from a PC, so that I can carry on from there without Steam Cloud.
22. As a Player, I want an import to become Backups, never to replace a Save, so that I decide which one the game gets.
23. As a Player, I want files that aren't whole Saves passed over at an import, and to be told how many, so that nothing broken reaches the game.
24. As a Player, I want no restore while the game runs, with a sentence saying why, so that the game's Saves don't change under it.

### Conflicts

25. As a Player, I want to be asked when a Save differs here and on Steam and neither is simply the later one, so that the App never picks for me.
26. As a Player, I want to be asked on the very first Sync too, so that starting to use it costs me nothing.
27. As a Player, I want both sides shown with chapter, place, play time and date, so that I can decide at a glance.
28. As a Player, I want to keep the one on this device or the one on Steam, so that both sides then have it.
29. As a Player, I want the one that loses to become a Backup that stays, so that a wrong choice can be undone.
30. As a Player, I want to keep both, with one of them moved to a free number, so that I don't have to give up either game.
31. As a Player, I want to be asked before Play, so that I don't carry on in the wrong game.
32. As a Player, I want to put the decision off and play at once, so that a Conflict never keeps me from the game.
33. As a Player who put it off, I want that Save left alone on both sides until I decide, so that waiting is safe.
34. As a Player, I want my other Saves synced while one waits for my decision, so that one Conflict doesn't stop everything.
35. As a Player whose Save here or on Steam changed while I was deciding, I want to be asked again with the new facts, so that my answer is never applied to something I haven't seen.
36. As a Player, I want no question when both sides hold the same Save, or only one side changed since the last Sync, so that I'm asked only when it matters.
37. As a Player, I want a Conflict that turns up while I play to wait until I'm back in the **Launcher**, so that the game isn't interrupted.

### Steam Cloud on the Saves page

38. As a Player, I want each Save to say whether it is in step with Steam, only on this device, only on Steam, changed on one side, or in Conflict, so that I know where I stand.
39. As a Player, I want Saves that exist only on Steam to be listed with their chapter and play time, so that I can decide whether to get them.
40. As a Player, I want "Sync now" to bring all Saves into step, so that I needn't wait for a game to start or end.
41. As a Player, I want "Send to Steam" for one Save, so that I can move that one alone to my PC.
42. As a Player, I want "Get from Steam" for one Save, so that I can take that one alone from my PC.
43. As a Player, I want these three with the automatic Sync switched off, so that I can use Steam Cloud only when I say so.
44. As a Player, I want whatever they replace, here or on Steam, backed up first, so that a wrong press can be undone.
45. As a Player who keeps the automatic Sync off, I want nothing moved without a press of mine, so that off means off.
46. As a Player, I want to see when Steam was last looked at, and that it can't be reached now, so that I don't take an old state for the present one.
47. As a Player, I want a line on Home when the Sync has a problem that I must fix, so that I don't find out weeks later that nothing was synced.
48. As a Player, I want no such line for merely being offline, so that offline play stays quiet.
49. As a Player who used Upstream's own Android build, I want a newer Save in the Shared save folder to be taken in by the game before it is synced, as now, so that it isn't lost to an older one on Steam.

### Downloading and Building

50. As a Player on a metered connection, I want to be asked once before a download, with its size, so that it doesn't use up my data plan.
51. As a Player whose Wi-Fi goes away in the middle of a download, I want it to stop and ask before it goes on over a metered connection, so that the question can't be bypassed.
52. As a Player on a metered connection, I want my Saves synced without a question, so that a few hundred kilobytes don't bother me.
53. As a new Player, I want the Build to begin by itself after Prepare during setup, so that I can put the handheld down until the game is ready.
54. As a Player who already has a game, I want a later Build to wait for my press, so that it never surprises me.
55. As a Player, I want a notification when a Build is done, so that I know I can play.
56. As a Player, I want a notification when a Build has failed, so that I don't wait for nothing.
57. As a Player who has the App in front or cancelled the Build, I want no such notification, so that I'm not told what I already see.

### An App for everyone

58. As a Player, I want the App's name to say that it is unofficial, so that I know whom to turn to.
59. As a Player with Upstream's own Android build installed, I want an icon and a name that differ from it, so that I start the right one.
60. As a Player, I want to read the licenses of what the App contains, and where its source code is, so that I know what I installed and what I may do with it.
61. As a Player, I want downloads and updates to need no token or account of GitHub's, so that installing is just installing.
62. As a Player who once typed a GitHub token into the App, I want it deleted from the device, so that no unused secret stays there.
63. As a Player, I want to install a beta from the fork's Releases and update from there to the next one, keeping my game, Saves and settings, so that I don't start over.
64. As a Player on a phone that enforces Android's strict rules, I want the App proved to Build and play there before a normal release, so that it works on more than two handhelds.

### The fork owner

65. As the fork owner, I want ps4star asked before anything is published, in words I approved, so that Upstream isn't surprised by it.
66. As the fork owner, I want nothing published after a no, and the decision back with me after four weeks of silence, so that nobody publishes on an assumption.
67. As the fork owner, I want to pick the icon from three, seen as Android shows them, so that I choose what Players see.
68. As the fork owner, I want the signing key made with me, kept outside the repo and backed up, so that I can always release an update.
69. As the fork owner, I want releases to begin as betas, and the first normal one to wait for a longer playtest, a first real Sync and the strict-rules test, so that "normal" means something.
70. As the fork owner, I want both sides of my Saves copied before my first real Sync, and to be there for it, so that no hour of play can be lost.
71. As the fork owner, I want test Saves only ever as copies under unused numbers, and gone afterwards, so that my own stay as they are.
72. As the fork owner, I want what only a later Save shows checked with those copies, so that I needn't play 12 hours on a handheld to find a fault.
73. As the fork owner, I want nothing of Upstream's code, the game, my Saves or my accounts in any commit, release or shared log, so that going public exposes nothing.

## Implementation Decisions

### Saves

- **A Save describes itself.** A new core module reads a Save's description from its own bytes: from byte 8 on, plain text of up to three parts (chapter with its title, place, "Play Time: 011:48:30"), ended by a zero. It is shown as the game wrote it, whatever the language: only the play time is taken apart, and only when it has the known shape. Between the parts of a place stand two bytes of the game's own (`85 57`), a dash to the Player. A Save it can't read is listed by its name alone. Read in all eight of the owner's Saves, all English.
- **The date isn't in the Save.** The device's file gives it for one written here. A Save that came from Steam has the time it arrived here, on purpose: otherwise the **Runtime** would put the one it replaced back. So the record of the Sync keeps the date Steam gave it, for as long as the file is still that one.
- **The number inside a Save** ("Save Data 01") stays as it was when the Save is kept under another number, until the Player saves over it in the game, which writes the right one (ticket 26). The App goes by the file's number everywhere.
- **A Save itself is never deleted by the App,** here or on Steam. Only Backups are.

### Backups

- **One module owns them,** grown out of the one that keeps the replaced Saves now. Its interface: list, make (for one or for all), name, restore, delete, export, import. Each Backup is one whole Save with its number, when and why it was made, the Player's name for it if there is one, and the date of the Save in it.
- **Why it was made** is one of: the Player made it; it lost a Conflict; the App made it before a Sync, a restore or a manual press replaced a Save; it was imported. The Runtime's own copies, in its folder beside the game's Saves, are listed and can be restored as now. They stay where the Runtime keeps them, so an uninstall takes them.
- **What stays:** the Player's, a Conflict's and imported ones until the Player deletes them. Of the App's own, the newest 10 for each Save.
- **Where they are kept:** a folder on shared storage that needs no permission and outlives an uninstall. Which one is a fact to find first (Further Notes). When that folder can't be written to, Backups go into App storage as now, and the page says that those go with the App.
- **After the App was installed again,** it lists the earlier Backups by itself where Android lets it read them. Where it doesn't, the Player points at the folder once in Android's folder picker. No "All files" access is asked for this.
- **Those there are now are brought along:** the ones that had lost to the other side count as a Conflict's and stay, the ones that were in step count as the App's own.
- **Nothing is replaced before its Backup is whole on the storage.** When it can't be written, the replacement doesn't happen. That holds now and stays.
- **Exported files** keep enough in or beside them that importing them again gives the same Backups: number, reason, name and dates. A plain Save file of the PC game (`ff13-NN.dat`, 300,600 bytes) can be imported too. The same bytes for the same number aren't kept twice.

### Sync and Conflicts

- **What is decided without a question:** the same bytes on both sides are in step; a side that alone changed since the last Sync wins; a Save that one side doesn't have comes from the other. **Everything else is a Conflict:** both changed, or they differ and were never in step. "Steam's copy wins on the first Sync" and "the newer one wins" are gone, and with them the special case of a first Sync.
- **A Sync doesn't wait for an answer.** It settles what it can and returns the Conflicts as data: for each Save, both sides' description, date and SHA-1. The Launcher asks, and gives the core the answer: keep this device's, keep Steam's, keep both.
- **An answer holds only for what was shown.** The core compares both sides' SHA-1 again before it acts. If one has changed, nothing happens and the question comes again with the new facts.
- **Keep one:** the other becomes a Conflict's Backup, then both sides get the chosen one.
- **Keep both:** Steam's Save keeps its number, since a PC may be using it, and this device's gets the lowest number that is free here, on Steam and in the Shared save folder. Then both Saves go to both sides. Cut short anywhere, the next Sync finishes it, without a second copy. When no number is free, keeping both isn't offered. The Runtime copies the moved Save into the Shared save folder by itself.
- **Later:** that Save is left alone on both sides. The record remembers it, so Home and the Saves page can say so without asking Steam, and it is asked about again before the next Play.
- **Before Play,** with the automatic Sync on, the Launcher syncs as now, then shows the Conflicts one after the other. "Decide later and play" leaves all that are left and starts the game.
- **While the game runs** nothing is asked and nothing here is replaced. A Save written during play still goes to Steam when only this device changed. If Steam's changed too, it is a Conflict and waits for the Launcher.
- **A newer Save in the Shared save folder,** one that the Runtime will take in before the next game, holds its number back, as now: no Sync, no question and no manual press touches it until a game has run. The page says so.
- **The Shared save folder stays the Runtime's.** The App never writes there.

### Syncs the Player starts

- **How each Save stands** is worked out by the core from the device, the list on Steam and the record: in step, only here, only on Steam, changed here, changed on Steam, in Conflict, or waiting for the game to take in a newer one.
- **The Saves page asks Steam for its list when it is opened,** if the Player is signed in and online, with the automatic Sync on or off. It only reads. For a Conflict, or a Save that is only on Steam, it also fetches that Save to describe it, and keeps it by its SHA-1, so it is fetched once. The page says when Steam was last looked at.
- **"Sync now"** is for all Saves, and asks about Conflicts afterwards. **"Send to Steam"** and **"Get from Steam"** are for one: the press is the decision, so a Conflict isn't asked about again, but the page says what will be replaced before it happens. What is replaced becomes a Backup.
- **All of them work with the automatic Sync off.** The core's rule "while it is off, nothing connects to Steam's cloud" becomes "while it is off, only the Player's own visit to the Saves page or press there does". The record of what was last in step belongs to the Steam account, not to the switch, so both kinds of Sync share it.
- **They are refused while the game runs** when they would replace a Save here; sending is allowed.
- **Home's line** appears when the Player has to act: Steam ended the sign-in, a Conflict waits, the storage is full, or Steam keeps the Saves in a way that the App doesn't know. Not for being offline, and not with the automatic Sync off. It leads to the page where it can be fixed.

### Downloads and Builds

- **A metered connection** is what Android calls one. The question names the size still to come, and is asked for the game's download and repair, for Prepare and for an update of the App. A yes holds for that download, pauses and restarts included. A download that began on another connection and finds itself on a metered one pauses and asks. The core decides; the shell only reports what Android says.
- **In setup the Build begins as soon as Prepare is done,** in the same way as after a press. Once there is a game library, a Build waits for a press.
- **The two notifications** (done, failed) are shown when the App isn't in front. They use the permission that is already asked for with the first download, and nothing more is asked. A Build that the Player cancelled gives none.

### Going public

- **The GitHub token goes,** everywhere: its page, its setting, its way through the release source, its error sentences and the filter's reason to ask for it. A token that an older App kept is deleted from the device. The log filter goes on taking out anything that looks like one. Every mention of a private repo in the docs and comments goes too, or points to ADR 0005; ADR 0001's line that the App may never be public gets the same pointer.
- **The name** "WhiteRecomp for Android (unofficial)" stands wherever Android or GitHub shows the App: under its icon, in Android's settings and installer, in the release's title and notes, and once in the App, on its Help page. The Launcher's own headline may stay short. The ID stays `io.whiterecomp.android`.
- **The icon:** three designs, drawn for this, each in Android's round and square shapes and in small. The owner picks one. None uses the game's logo, its lettering or Upstream's icon. Today's icon and the mark on Home's game card are a "XIII" in the style of the game's logo, so the owner decides about the card's mark at the same time.
- **The licenses page** is in Settings, under Help. It lists each library with its version, its license and the full text, the fork's own license (GPL-3.0-or-later) and the address of the source code. The list is made from what is really in the APK, and the release check fails when a library is missing from it. It also says that the Runtime comes from Upstream and the Toolchain kit from LLVM, and that both are fetched on the device.
- **The release check's size limit** may grow for the Steam libraries. Making the APK smaller is left for later.
- **Asking Upstream:** the agent drafts the message; the owner approves the text and sends it, or doesn't. A no means nothing is published, betas included. Four weeks without an answer put the decision back to the owner. Until then nobody contacts Upstream.
- **Releases** are made by the workflow there is: a pushed version tag publishes at once, and pushing one is the owner's decision each time. The signing key is made with the owner, as v1's ticket 21 describes. First `-beta.N`, then the first normal release.
- **The fork's own list of files** in the project's instructions for agents gets the release workflow, and points to this spec.
- **Commits** use GitHub's private address for the owner. The history and the name stay as they are.

## Testing Decisions

- **A good test checks external behaviour only:** what the core decides or leaves on the storage and on Steam, given the state and the ports' answers, never how a module does it.
- **The seams are v1's two. No new one.**
- **Seam 1, the core behind its ports (JVM tests),** with the scripted Steam and the scripted cloud there are, and real files in a temporary folder:
  - **The Save's description:** the known shape, the dash, another language, a play time of an unknown shape, garbage, a file of the wrong size. Made-up Saves only, never one of the owner's
  - **Backups:** every operation; what stays and what goes; bringing the old ones along, also when cut short; the folder that can't be written to; an export that is imported again; a PC file; foreign and broken files; a restore refused under a running game
  - **Conflicts:** every branch of the comparison; a first Sync; each answer; an answer that has gone stale; keep both, cut short after each step, and with no free number; later; several at once with other Saves going through; one found during play
  - **Syncs by press:** the state of each Save; send and get for one, also with the automatic Sync off; off with no press connects to nothing; what is replaced is always backed up; the Shared save folder's waiting Save
  - **Home's line,** the metered question, setup's step from Prepare into the Build, and when a Build notifies
  - **The token's removal:** the kept file loses it; releases are read without one
- **Tests that hold the old rules** ("Steam's wins on the first Sync", "the newer one wins") are replaced by their opposite, not deleted without a successor. Those that guard the Saves (nothing deleted, nothing replaced under a running game, nothing replaced by a damaged download, a Sync cut short anywhere) stay as they are.
- **Seam 2, the handhelds,** by hand or with the adb scripts there are: about five minutes for each change, as the ticket workflow says. There: the Backups' folder after a real uninstall and install, on a test copy of the App's data; both notifications; the Saves page with a controller; the game loading a Save kept under another number; the strict-rules run; the checks with a later Save.
- **The real Steam Cloud** is tried first by the owner, with both sides copied before. Until then every Sync stays off on both handhelds. Opening the Saves page there reads Steam's list, which is the first real call; the owner is told before that.
- **Test Saves** are copies of the owner's Steam Saves (chapters 7 and 8), under numbers nobody uses and with the automatic Sync off. Afterwards they are removed from the game's folder and from the Shared save folder, and the owner's are compared by SHA-1 with before.
- **The release check** runs on every signed APK before it is published: contents, size, and now the licenses.
- **Prior art:** the core's tests of the Sync, the download, the updater and Home, and the release check's script.

## Out of Scope

- Deleting a Save, here or on Steam, and changing what is in one.
- Backups on Steam or in any other cloud. A Backup never leaves the device but by an export.
- Syncing the Shared save folder, or achievements.
- A question that covers several Conflicts with one answer. Each is decided by itself.
- Whether the automatic Sync is on from the start: decided after the first real one. It stays off.
- A smaller APK, and a pass over all the App's wording.
- A private repo, a repo or organization of its own, the Play Store, and any other place to publish.
- Rewriting the history for the owner's email address.
- Any change to a mirrored Upstream file, and any contact with Upstream that the owner didn't approve.
- What v1's spec leaves out: mods, a second screen, other chips than the Snapdragon 8 Gen 2 and newer beyond best effort.

## Further Notes

**Facts to find first, by the agent.** Each can change a ticket, so it is settled at that ticket's start:

- **The Backups' folder.** Which place on shared storage an app may write to without a permission, and what the App can read there after it was installed again, on Android 10, 11 and newer. What is expected, not checked: a folder in `Documents` works from Android 11 on, and after an uninstall Android no longer counts those files as the App's own, so the folder picker is needed once. Android 10 has its own rules. Both handhelds run Android 13.
- **A moved Save.** Which file the game writes when the Player saves over one whose number inside differs from the file's. If it writes to the inner number, "keep both" could overwrite the other Save, and the owner is asked again before it is built. **Found (ticket 26):** it writes to the file it was loaded from.
- **How many numbers the game knows,** for the free one. **Found (ticket 26):** 99, from 00 to 98.
- **Whether a Save of the PC game loads on the handhelds.** Made for it, never tried. If it doesn't, syncing with a PC has no point, so this comes before anything else in the Sync. **Found (ticket 26):** it loads, seen with one from chapter 8 on the Nova.

**Settled while writing this, for the owner to look over.** They follow from the answers but weren't asked one by one:

1. "Manual sync" means what the section above says: "Sync now" for all, "Send to Steam" and "Get from Steam" for one, each Save with its state, all of it with the automatic Sync off too. The notes had it as to be confirmed; the owner ran `/to-spec` on them without a change
2. Opening the Saves page asks Steam for its list, also with the automatic Sync off. Nothing is changed by that
3. With "keep both", Steam's Save keeps its number and this device's moves
4. A Conflict that was put off is asked about again before each Play, and stands on Home until it is decided
5. An import becomes Backups and never replaces a Save
6. After a new install, the folder may have to be pointed at once
7. The metered question also covers Prepare and updates, and a download that slips from Wi-Fi onto a metered connection
8. A Build notifies only when the App isn't in front

**Order.** The tickets are 26 to 44, in `issues/` beside this file. Saves come first (26 to 34), and 35, 39 and 40 can go beside them. The first beta also waits for ticket 31, so that nobody outside gets a Sync that picks a winner by itself. The rest is in the backlog; once the owner takes it up, the message to ps4star comes first, since the answer may take weeks. The strict-rules run doesn't block a beta, but most phones enforce those rules, so it is worth having before the first one.

**Ticket numbers** go on from 26: "ticket 20" in code, docs and commits always means v1's.

**v1's open items** that are done here: ticket 20's first real Sync, ticket 21's signing key and going public (its item about a private repo is void), ticket 22's update by the owner, and from ticket 09 the strict-rules proof and what needs a later Save. What needs the owner's hands on a finished App stays in ticket 09.

**Found on the way:** the owner's Saves clash in every number that both sides have: Steam 00 to 03, the Thor Max 00, the Nova 00 to 02. Copies of all eight, of 2026-12-23, are on the owner's PC, outside the repo. They have to be taken anew if the owner plays before the first real Sync.
