# 85: Smaller in setup and on Home

**What to build:** A new Player gets the smaller cutscenes without doing anything: setup goes on into them after the shaders, the game can be played at once, and Home says how many are ready.

**Stories:** 2, 10, 11, 13, 14, 22

**Blocked by:** 84 (Smaller, straight from Steam)

**Blocks:** 86 (Changing the choice, and repairing it)

**Status:** ready-for-agent

**Goes with** ticket 89 (`.scratch/faster-setup/`): its progress bar at the top of the Launcher and its way of going on with setup while cutscenes are missing are there to be used here, so that Home has one line about cutscenes, not two.

- [ ] Setup's Download step has the three choices. Smaller is chosen where it fits, else None. For Japanese voices it says what there is
- [ ] Setup's words on space and time count the choice: what is downloaded, what stays, and about how long converting takes by ticket 81's figures
- [ ] With Smaller, the game is downloaded with stand-ins and Built first. After the shaders, or a skip of them, the cutscenes begin by themselves
- [ ] Setup is done then: Home says Play, and the game starts
- [ ] Home has a line while cutscenes are missing: how many of 106 are ready, or why it waits, and leads to the Cutscenes page. With all there, or with None, there is no line
- [ ] Notifications: the progress, and one at the end if the App isn't in front. One too when it needs the Player: space, sign-in, a failure
- [ ] A cutscene that isn't ready is skipped cleanly, also one in the middle of a file of which others are ready
- [ ] A Player who has the App already meets no new default and no line that asks for something
- [ ] JVM tests for setup's steps with each choice, the default by space, and Home's line in each state
- [ ] On one handheld: the way from the Build to the first smaller cutscene in play. The owner gets screenshots of setup's step and of Home
