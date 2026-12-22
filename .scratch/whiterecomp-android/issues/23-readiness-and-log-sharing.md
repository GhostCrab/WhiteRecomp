# 23: The readiness check and log sharing

**What to build:** A page that says whether this device can run the game, before the **Player** spends hours on a download, and a button that shares the logs.

**Stories:** 34, 75, 76, 77

**Blocked by:** 10 (The Launcher's Home)

**Status:** ready-for-agent

- [ ] Readiness in the core: supported, best effort, or unable to run, from Vulkan (1.1 needed), the driver, RAM and free space; JVM tests for each
- [ ] A device that can't run the game is told so at setup's start
- [ ] Sharing sends one file with the App's version, the readiness report, the last Build's log and `ff13.log`, through Android's share sheet
- [ ] After a crash, the log shared is the crashed game's: the Runtime starts `ff13.log` over at each start, so it has to be kept before the next one (ticket 11). Home shows only its last 60 lines, and the crash report's first lines (the signal, the address) are often above them
- [ ] Nothing private goes in: no Steam account, token or save. A test checks it
- [ ] Shown on the Nova
