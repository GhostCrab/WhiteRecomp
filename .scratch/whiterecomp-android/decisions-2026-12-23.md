# Decisions waiting for the owner, 2026-12-23

Tickets 16, 17 and 19 to 23 were built overnight. Everything below already has something built, so nothing stands still until you answer. **Answer by number, for example "1: ask first, 4: yes".** What you don't mention stays as built. The ticket in brackets has the details, and where in the code each one is changed.

## Decide these first

They can cost you something, or get harder to change later.

1. **Mobile data** (17). A download runs over it without asking, and it is 19 to 62 GB. *Other:* ask first, or wait for Wi-Fi.
2. **The Build without its last proof** (19, 09). Both your handhelds only log what stricter Android devices would refuse, so nobody knows yet whether the Build runs on such a device. *Built:* as if it does. *Other:* hold v1 until it was tried on a borrowed phone: install the App, Builds, Build, about 6 minutes. No game files are needed.
3. **When the repo goes private** (21, 22). A GitHub fork can't be made private, so it means a new repo. Easiest before the first release: Apps released earlier go on asking the old one, and private releases need a token in every App.
4. **The libraries' licenses** (21) are shown nowhere yet. Several ask for their text to go along with the APK, so this comes before anybody but you gets one. *Suggested:* a page under Settings, Help.
5. **Save sync, on by default later?** (20) *Built:* off until it is switched on under Settings, Saves. *Other:* on for everyone who signs in, or asked once in setup. Decide after your first run (below).

## Saves and Steam Cloud (20)

6. **Both sides changed:** the newer save wins without asking, and the other one is kept as a backup. *Other:* ask which.
7. **Played before the first sync has happened:** Steam's save still wins that first sync, as the spec says, and what was just played is put aside. *Other:* the newer one wins.
8. **Switching the sync on** does nothing by itself: it begins with Sync now or Play. *Other:* sync at once.
9. **Play waits for the sync,** 20 seconds at most, with Play now beside it. A failed sync never stops the game. *Other:* no wait, or a question when it failed.
10. **Problems with the sync** show on the Saves page alone. *Other:* a line on Home too.
11. **Backups:** a save that lost to the other side is kept for good; of the ordinary earlier versions, the newest 10 for each save. Uninstalling the App deletes them.
11a. **A newer save in `WhiteRecomp Saves`** (the folder all WhiteRecomps share) is left alone, here and on Steam, until the next game has taken it in; the sync after that game settles it, and the Saves page says so. Before, an older save on Steam won. On the very first sync Steam's still wins. *Other:* no wait, and Steam's wins as before; or the App copies the newer save in itself.

## Download and repair (17), signing in (16)

12. **A repair that finds something wrong** makes Home say Download until it is fixed, so nobody plays on damaged files. Cutscenes don't count. *Other:* leave the game playable.
13. **Cutscenes can be added later, not taken away.** *Other:* a button that frees their 43 GB.
14. **An account without the game, or with another regional edition,** isn't kept, and the page says why. *Other:* stay signed in.
14a. **A download or repair while the game runs** waits for the game's end with everything but new cutscenes, says so, and goes on by itself. Before, it could change files under the game, or stopped with "Close the game first". If a repair sets the game aside just as Play is pressed, Home comes back with Download. *Other:* Play asks whether to pause the repair, or isn't offered during one.

## The Build (19)

15. **What stays after a Build:** everything, 0.93 GB, so an App update can Build again in seconds and offline. *Other:* delete it, and download 111 MB again for each Build.
16. **In setup, the Build waits for a press.** *Other:* it begins by itself after Prepare.
17. **A Build that was cut short goes on by itself** when the App is opened. *Other:* ask.
18. **The game can be played while a new Build runs,** and will stutter. *Other:* pause the Build, or ask.
19. **No notification when a Build is done or failed.** *Other:* one for each.
20. **An App update that changes the fork's own C files** calls the Build out of date, though Upstream's release is the same.
21. **A Build is offered before the game is downloaded,** on the Builds page, so that both can run at once.
22. **Low battery** pauses a Build at 15 % with no charger.

## Releases and updates (21, 22)

23. **A pushed version tag publishes at once.** *Other:* it leaves a draft that you publish by hand.
24. **"What's new"** is the tag's own message. *Other:* a file in the repo.
25. **Making the APK smaller** (32 MB now) is off: it may break the Steam parts in ways only a real sign-in shows.
26. **The App asks GitHub for updates by itself,** at most every 6 hours, when it is opened. *Other:* only on a press, or a switch for it.
27. **Download and Install are two presses,** there is no "skip this version", and the Update button is in Home's header.
28. **An update also waits** for a download, a move, Prepare and a save sync, not only for a game or a Build.

## The device check and the logs (23)

29. **A device that can't run the game** is told so, and can still press "Set up anyway". *Other:* no way on.
30. **Only a missing Vulkan 1.1 counts as "can't run".** Under 4 GB of memory, another chip or another graphics maker is "best effort". "Supported" is a list: 8 Gen 2, 8 Gen 3, 8 Elite, 8 Gen 5, 8 Elite Gen 5.
31. **Too little free space** has its own line and doesn't change "This device is supported."
32. **Sharing the logs** is on the Help page alone. *Other:* on Home too, after a crash.
33. **The shared file** has the device's model, folder names and the save files' names and dates in it. Your account, tokens and saves aren't in it (checked with your real account on the Thor Max).
33a. **One Build's log,** shared from the Builds page, goes as a file too, with your account and tokens taken out. Before, it went as text, as it was. *Other:* only the one file on the Help page.

## Wording to look at

34. Settings: Steam, Saves, Updates and Help; Builds; setup's Steam sign-in, Download and Build steps

## A line for CLAUDE.md

35. Its list of the fork's own files lacks `.github/workflows/app-release.yml`. Left for you, since it is your instructions file: say yes and it is added.

## Only you can do

Each has its steps in the ticket.

- **Sign in by password on the Nova** (16), then Repair there (17): it should download nothing
- **The first save sync** (20), after copying both sides. **Don't switch the sync on before that:** it works on your real saves
- **The signing key, its backup and GitHub's secrets** (21), then the first tag
- **The first update by hand on the Nova** (22). It needs two releases, and the first one means uninstalling the test App, which deletes its folder: game, options and saves. Copy what you want to keep
- **What only play shows** (09)
