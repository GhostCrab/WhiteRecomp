# 33: Each Save's state on Steam, and Syncs the Player starts

**What to build:** The Saves page says how each Save stands with Steam, and lets the Player act on it: "Sync now" for all, "Send to Steam" and "Get from Steam" for one, also with the automatic Sync switched off. Home has a line when the Sync needs the Player.

**Stories:** 38 to 48

**Blocked by:** 31 (A Conflict is asked about)

**Blocks:** 34 (The first real Sync)

**Status:** ready-for-agent

- [ ] Each Save says whether it is in step, only on this device, only on Steam, changed here, changed on Steam, in Conflict, or waiting for the game to take in a newer one
- [ ] Saves that are only on Steam are listed with their chapter, place, play time and date
- [ ] Opening the page asks Steam for its list if the Player is signed in and online, and changes nothing. The page says when Steam was last looked at, and when it can't be reached now
- [ ] "Sync now" brings all into step and then asks about Conflicts
- [ ] "Send to Steam" and "Get from Steam" say what they will replace before they do it, back that up first, and don't ask about the Conflict they settle
- [ ] "Get from Steam" is refused while the game runs, with a sentence why; "Send to Steam" isn't
- [ ] All three work with the automatic Sync off. With it off, nothing but the Player's visit to the page or press there connects to Steam's cloud, and a test holds that
- [ ] What was last in step is remembered for the Steam account, by both kinds of Sync, whatever the switch says
- [ ] Home's line shows, with the automatic Sync on, that Steam ended the sign-in, a Conflict waits, the storage is full, or Steam keeps the Saves in a way the App doesn't know. It leads to where that can be fixed. Being offline shows nothing
- [ ] JVM tests for each state, each press and each of Home's reasons. The owner gets screenshots

**Care:** On the Thor Max the App is signed in to the owner's account, so opening the finished page there is the first real call to their Steam Cloud, though it only reads. Tell the owner before that. The same goes for the Nova since 2026-12-23, 08:47 (found in ticket 26). The three buttons aren't pressed on a real account before ticket 34.
