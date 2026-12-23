# 52: The Companion, with turbo and speed

**What to build:** While the game runs on the main screen, the Thor Max's lower screen shows the **Companion**, with two switches: turbo and the game speed. It can be hidden there, shown again from the **Dock**, and switched off in the options. The controller and the sound stay with the game.

**Stories:** 1 to 6, 8 to 11, 17, 31 to 37

**Blocked by:** None (can start immediately)

**Blocks:** 53 (Quick actions and dimming), 54 (The party page), 57 (The metrics page)

**Status:** ready-for-agent

- [ ] The Companion comes up by itself on the device's own second screen once the game draws, laid out for 1240x1080 and thumbs. TVs and cast displays get none
- [ ] It takes touches and never the focus: after taps, the controller still plays the game, with no press lost or added. The game's sound is as loud as without it
- [ ] Gone on Home and when the game ends, back with the game as it was. A second screen that goes away and comes back takes nothing from the game
- [ ] "Hide" gives the screen back to Android. The Dock's first page then has "Show second screen", and "Hide" while it is up; it has neither on a device with one screen or with the option off. The next game begins with it shown
- [ ] The options page has "Second screen", on by default, only where there is one
- [ ] With the App opened on the lower screen, Play starts the game on the upper one while the option is on, and leaves things as they are now while it is off
- [ ] **Turbo:** a tap has Accept pressed 10 times a second until the next tap. Clearly lit while on. It waits while the Dock is open, and is off at a game's start, after Home, and when the Companion is hidden or gone. The turbo button works by itself as before
- [ ] **Speed:** a tap goes between normal and the picked speed, 2x if none was. The switch shows the speed the game runs at, also after a change by a button or in the Dock. With "Boosters" off it works too, and no other booster goes on
- [ ] With a game Built before this, the switches say that a new Build is needed, and Home says that the Build is out of date
- [ ] The core decides what is shown and what a tap does; JVM tests for turbo's and the speed's every way on and off, hiding, the display coming and going, and one screen
- [ ] The hooks' own tests have turbo held from outside and the speed switched with "Boosters" off; the ledger has its rows and the Android constraints what the second display does
- [ ] On the Nova nothing of it is seen. The owner gets a screenshot of the lower screen
