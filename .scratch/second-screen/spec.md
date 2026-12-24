# Spec: the Companion on the second screen

Status: resolved

**Built on 2026-12-23 and 24,** tickets 51 to 57. The shift goes by the game's own function. What is left for the owner to see, hear and decide is in each ticket under "Open decisions (owner)" and beside its unticked items.

Vocabulary: `GLOSSARY.md` (**Companion**, **Metrics display**, **Dock**, **Operation**, **Launcher**, **Build**, **Runtime**, **Player**, **Save**). Decisions on record: ADR 0002 (hooks before patches, the touchpoints ledger). It builds on v1's spec, `.scratch/whiterecomp-android/spec.md`, and on the Metrics display's, `.scratch/metrics-on-screen/spec.md`. The owner's answers behind it: `.scratch/whiterecomp-android/decisions-2026-12-23-metrics-second-screen-mods.md`. The models are ff9-recomp-android's bottom screen and, for metrics, peanuts-native's.

## Problem Statement

My AYN Thor Max has two screens, and the lower one does nothing while I play. In a battle, changing the paradigm means opening a list and finding my way through it while the fight goes on, although I know which one I want. Whether my party needs help, how much CP I have, who wears what: for all that I open a menu that stops the game. Turbo needs a finger that holds a button, and the game speed is a button I have to give up or a page in the **Dock**. Other handheld ports I use, the one of FINAL FANTASY IX above all, put such things on the second screen, one tap away.

## Solution

A **Companion**: while the game runs on the main screen, the second screen shows pages that belong to what I'm doing.

- **Battle:** my paradigm deck, with the active one marked. One tap shifts. Beside it each party member's HP and role
- **Party:** play time and gil, and each character's CP, roles and equipment, to look at
- **Quick actions:** the game speed to use, the boosters, pause, and the options
- **Metrics:** the frame rate, its graph and the device's numbers in large
- **Always in sight,** on every page: a switch for turbo and one for the game speed

It changes to the battle page by itself when a battle begins and back when it ends, unless I pin a page. It is there by default on a device with a second screen, never takes the controller from the game, and can be hidden when I want that screen for something else.

```
+--------------------------------------------------+   (made-up contents)
| Battle   Party   Actions   Metrics         [pin] |
|--------------------------------------------------|
| +--------------------+  +----------------------+ |
| | Relentless Assault |  | Lightning   RAV      | |
| | RAV · COM · RAV  * |  | 1840 / 2100  ======- | |
| +--------------------+  | Hope        RAV      | |
| +--------------------+  |  920 / 1350  ====--- | |
| | Combat Clinic      |  | Fang        COM      | |
| | MED · SEN · MED    |  | 2410 / 2410  ======= | |
| +--------------------+  +----------------------+ |
|   ... up to six                                  |
|--------------------------------------------------|
|   [ TURBO  off ]      [ SPEED  1x ]       [Hide] |
+--------------------------------------------------+
```

## User Stories

### The second screen

1. As a Player with two screens, I want the second one used while I play, without setting anything up, so that I notice it is there.
2. As a Player, I want my controller to stay with the game when I tap the second screen, so that a tap never costs me a hit.
3. As a Player, I want the game to sound as before, so that using the second screen has no price.
4. As a Player, I want to hide the Companion with a button on it, so that I can use that screen for something else.
5. As a Player, I want to bring it back from the Dock, so that hiding it is no one-way street.
6. As a Player, I want to switch it off for good in the options, so that a game never begins with it if I don't want it.
7. As a Player, I want it dimmed during cutscenes, so that nothing glows below a scene, and awake at a tap.
8. As a Player, I want the second screen to be Android's again when I leave the game or press Home, so that the App never keeps what it doesn't use.
9. As a Player who comes back to the game, I want the Companion back as I left it, so that I needn't set it up again.
10. As a Player whose second screen goes away while I play, I want the game to go on, and the Companion back when the screen is, so that nothing breaks.
11. As a Player with one screen, I want to notice nothing of this, so that no page or setting makes promises my device can't keep.

### Pages

12. As a Player, I want the battle page to come up by itself in a battle and go when it is over, so that the right thing is there without a tap.
13. As a Player, I want to pin a page, so that the metrics, for example, stay whatever happens.
14. As a Player, I want to look at another page with a tap, so that I can check something during a battle too.
15. As a Player at the title menu, I want no made-up or old party, so that what I see is always the game I'm in.
16. As a Player, I want names in the language my game runs in, so that they match what I see there.
17. As a Player, I want buttons large enough for a thumb, so that I hit them without looking for long.

### Battle

18. As a Player, I want my whole paradigm deck in view with each one's name and roles, so that I know what I can pick.
19. As a Player, I want the active paradigm marked, also after I shifted with the controller, so that both ways agree.
20. As a Player, I want to shift with one tap, with no question, so that it is faster than the game's list.
21. As a Player, I want paradigms greyed out while the game wouldn't allow a shift, so that I don't tap for nothing.
22. As a Player, I want a tap that came too late or too early to do nothing, so that no shift comes at a moment I didn't mean.
23. As a Player, I want each member's HP, as a number and a bar, and their present role, so that I see who needs help.
24. As a Player, I want a member who is low or down to stand out, so that I notice it from the corner of my eye.
25. As a Player early in the story, before there are paradigms, I want the page to show my party alone, so that it doesn't tell of what is to come.

### Party

26. As a Player, I want my play time and gil, so that I needn't open a menu for them.
27. As a Player, I want each character's CP, so that I see when a visit to the Crystarium pays.
28. As a Player, I want each character's roles and their levels, so that I can plan a deck.
29. As a Player, I want what each character has equipped, so that I know who wears what before I change it in the game.
30. As a Player, I want only characters I have met, so that the page gives nothing of the story away.

### Turbo and speed

31. As a Player, I want a turbo switch in sight on every page, so that I can let go of the button.
32. As a Player, I want turbo to stay on after one tap until the next, so that my hands are free.
33. As a Player, I want to see at a glance that turbo is on, so that I'm never surprised by it.
34. As a Player, I want turbo off when a game starts, when I hide the Companion and when I leave the game, so that it never presses while I can't see its switch.
35. As a Player, I want a speed switch in sight on every page that goes between normal and my speed, so that I can hurry through what I know.
36. As a Player, I want the switch to show the speed the game runs at, also when I changed it by a button or in the Dock, so that it never lies.
37. As a Player who never touched the boosters, I want the speed switch to work all the same and turn no other booster on, so that one tap does one thing.

### Quick actions

38. As a Player, I want to pick the speed the switch uses, so that it fits me.
39. As a Player, I want each booster as a switch, showing what is on, so that I can change one in the middle of a fight.
40. As a Player, I want to pause the game from the second screen and see that it is paused, so that I can put the handheld down.
41. As a Player, I want a way to the options there, so that everything I can change is one tap away.

### Metrics

42. As a Player, I want the frame rate, the graph and the device's numbers in large on the second screen, so that nothing covers the game.
43. As a Player, I want the **Metrics display** gone from the main screen while that page is up, and back afterwards, so that I don't see everything twice.

### The fork owner

44. As the fork owner, I want the direct paradigm shift tried on the device before a page is built on it, so that we don't build on a guess.
45. As the fork owner, I want the Companion to cost the game no frames, so that it is no trade against the picture.
46. As the fork owner, I want every place in the game's memory that we read or call listed in the ledger, with what to check, so that a new Upstream release can't break it in silence.
47. As the fork owner, I want a game that isn't as we expect to leave the affected page empty, so that a wrong address never ends a game or spoils a **Save**.

## Implementation Decisions

### First, the trial

- **The question:** can a hook of ours read the deck and shift straight to a chosen paradigm by the game's own function? Read in the code: the battle keeps a deck with a count, the active entry and three roles for each; one function takes the number of an entry, refuses while either of two flags is set, and starts the shift with its camera and sounds. The game itself reaches it through a message to the battle.
- **It is throwaway,** on a branch of its own, on the Thor Max, with a copy of a later Save under a number nobody uses, the automatic **Sync** off, and no saving in the game. The App and the game library there are put back afterwards.
- **It has to answer:** does the shift happen with its usual scene; do the game's own list and display agree afterwards; what happens during a shift, an attack, a tutorial, an Eidolon, with one member down, twice in a row; and when do the two flags stand.
- **If the function doesn't hold up,** the hook presses the buttons for the Player (the paradigm button, the D-pad, Accept). If that isn't dependable either, the page shows the deck without the tap, and the owner decides whether that is worth having.

### The Companion's place

- **A window on the second display that takes touches and never the focus,** made by the game's own Activity (Android's `Presentation`). Not an Activity of its own: on the Thor that would have that screen's own volume, 0 when new, and mute the game.
- **The second display** is one that Android names for presentations and that is part of the device. TVs and other displays that are plugged in or cast to get no Companion.
- **Only while the game is on the main display.** Android allows no such window on the main one. If the Launcher was opened on the second screen, Play starts the game on the main screen, as long as the Companion is on. With it off, the game starts where the Launcher is, as now.
- **It follows the game:** there once the game draws, gone on Home and at the end, back with the game. A display that goes is listened for, and so is one that comes.
- **It has no controller focus.** Everything on it is made for touch.

### What the game tells, and how

- **A new hook reads the game on the game's own thread,** at a point once a frame, checks every pointer on its way, and leaves a snapshot of plain numbers and names for the App: whether a game is loaded, whether a battle is on, the deck, the party, gil, play time, the characters' records. The App asks for it ten times a second, and only while the Companion is there. Nothing is read for a page that isn't shown.
- **Names** (paradigms, characters, equipment) come from the game's own text, in its language, by the function the game uses. Each is asked for once and kept, since a call leaves a few bytes behind.
- **Actions go the other way through a short queue** that the same point empties. Each carries what the Player saw: a shift carries the deck and the battle it was tapped in. It is dropped when that has changed, or after half a second. Nothing is tried again.
- **"Allowed now"** is part of the snapshot, by the same flags the game's function looks at, and is looked at again before the call.
- **The game's data is never written** but by the game's own functions.
- **The pinned Upstream release is checked for:** the hook compares a few places in the game's code before it reads or calls anything. If they differ, that part gives nothing, and the page says that it isn't available in this Build.

### What the core decides

- **A new core module for the Companion:** given the snapshot, the choices and the time, it says which page is up, what is on it, what can be tapped, whether it is dimmed, and what a tap does. The shell draws it and passes taps on.
- **Which page:** battle while the game's battle display is up, else party; a pinned page always. A page picked by hand during a battle stays until the battle ends. The pin is kept for the next game.
- **Before a game is loaded,** battle and party say so and show nothing else.
- **Battle page:** up to as many paradigms as the deck has, in its order; names, roles, the active one marked from the game's own state, never from the last tap. HP turns its color below a third, and a member at 0 is marked as down. No deck yet: no place for one either.
- **Party page:** the characters the game has marked as present. Equipment is by name. If the names of items can't be had safely, equipment comes later and the rest of the page doesn't wait for it.
- **Quick actions** use the paths the Dock has: the same options, the same hold for a pause, which lasts here until it is taken back or the Dock is closed. "Options" opens the Dock's options page on the main screen.
- **Metrics page:** the items of the Metrics display at Full, from the same core module, in large. While it is up, the Metrics display is hidden; the choice there isn't changed.

### Turbo and speed

- **Turbo** presses Accept 10 times a second by the hook there is, as if its button were held. It waits while the Dock is open or the game is held. It goes off at a game's start, when the Companion is hidden or gone, and on Home. The turbo button goes on working by itself.
- **Speed** goes between normal and the picked speed, 2x if none was picked, as the button for it does. It shows the speed the game really runs at.
- **With the option "Boosters" off,** the switch works too, and the other boosters stay off.

### Options and the Dock

- **The options page gets one row,** "Second screen", on or off, shown only on a device that has one. On by default.
- **The Dock's first page gets one action,** to show or hide the Companion, only there and only while it is on.
- **A game Built before this** has a Companion with the metrics, without the graph, and says that a new Build brings the rest. Home says that the Build is out of date, as it does today.

## Testing Decisions

- **A good test checks external behaviour only:** what the pages show and what a tap does for a given state of the game, not how the module gets there.
- **The seams are the two there are. No new one.**
- **Seam 1, the core behind its ports (JVM tests),** with made-up snapshots:
  - which page is up: a battle's beginning and end, a pin, a page picked by hand, no game loaded
  - the battle page: decks of none to six, the active one after a shift by controller, allowed and not, HP at its limits
  - taps: what goes into the queue, and what is no longer sent
  - the party page: characters not met, a missing name
  - turbo and speed: each way on and off, each thing that switches turbo off, a speed changed elsewhere
  - hiding, dimming, the display going and coming, the options row on a device with one screen
- **Seam 2, the handhelds:**
  - the new hook's own test in seconds, as the others have, against a made-up memory: good data, a pointer that leads nowhere, another Upstream release, an action that is too old
  - on the Thor Max: a battle with a deck of six shifted through by tap and by controller in turn; taps during a shift; Home and back; the screen locked and opened; the Companion hidden and shown; the game's sound and controller after taps; the Launcher opened on the second screen
  - the cost, once, with the frames check there is: the battle page up against the Companion switched off
  - on the Nova: nothing of it is seen
- **Later Saves:** paradigms come in chapter 3. The checks use copies of the owner's Steam Saves from chapters 7 and 8 by the rules for test Saves; ticket 26 shows first whether they load. What a fight feels like with it is the owner's to say.
- **Prior art:** the core's tests of the Dock and the options while playing; the hooks' own tests; the frames check.

## Out of Scope

- **A guide page** (the owner's decision), and save states, which the game has nothing for.
- **Enemies:** their HP, chain, stagger and weaknesses. They come after the first version, and then only with what the game itself shows the Player.
- **The map, the inventory, the Crystarium, the Datalog:** their data hasn't been found yet.
- **Changing equipment, buying in the Crystarium, using items,** and choosing battle commands.
- **Pictures** such as portraits and role icons: where the game keeps them isn't known. Names and colors do.
- **ATB gauges:** not found in the game's memory yet.
- **Swapped screens,** with the game below and the Companion above, and the Companion on a device with one screen, a TV or a folding phone's halves.
- **Operating the Companion by controller.**
- **Editing the paradigm deck,** and Upstream's "13-2 Paradigms", which its releases switch off.
- **Protection against burn-in** beyond a dark ground, such as shifting pixels or dimming after some minutes.

## Further Notes

**Read before building:** in `%LOCALAPPDATA%\whiterecomp\research-2026-12-23` on the owner's PC, outside the repo: `ffxiii-memory-and-paradigm-shift.md` (each address and function for the deck, the shift, the party and the units, with file and line in the unpacked Bundle), `ff9-second-screen.md` and `peanuts-native-metrics-and-screens.md` (how both use a second screen, and the Thor's quirks). Read in the code, not tried.

**Settled while writing this, for the owner to look over:**

1. If the Launcher was opened on the lower screen, Play starts the game on the upper one while the Companion is on. The Thor's own lower screen can't show it otherwise, since Android allows this kind of window on the second display alone
2. The Companion shows on the device's own second screen, not on a TV
3. Turbo goes off by itself when the Companion is hidden, on Home and at every start
4. The speed switch works with "Boosters" off, and turns nothing else on
5. A tap on a paradigm counts for half a second. If the game doesn't allow the shift by then, nothing happens
6. A page picked by hand during a battle stays until that battle ends; a pin is kept for the next game; hiding lasts until it is shown again or the next game starts
7. "Dims in cutscenes" is certain for the film cutscenes. For scenes made by the game's own engine no dependable sign has been found yet; if none is, the Companion stays lit there

**Turbo presses Accept wherever the Player is,** in a shop or at a question too. That is what the turbo button does as well; the lit switch is the warning.

**Found out for this, on 2026-12-23:**

- The Thor Max names its lower screen "Screen-2", built in, 1240x1080, touch, and marks it for presentations. Its App was open on that screen at the time, so point 1 above does happen
- In the game's code: the deck's count, active entry and roles, each battle unit's HP and highest HP, each character's record with CP, role levels and equipment, gil, play time, and the sign that a battle's display is up. Read, not tried
- ff9-recomp-android is GPL-3.0, like the App, so its way of finding the display and keeping the focus may be taken over with its notice. Its pages can't be: they are made for that game

**Order.** After the Saves tickets, as the owner wants, and the metrics page after ticket 46. The trial comes first of all here, and the battle page waits for its answer; the window, party, turbo and speed don't. The tickets are 51 to 57, in `issues/` beside this file.
