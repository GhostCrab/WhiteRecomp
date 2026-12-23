# 39: The Build and the game under Android's strict rules

**What to build:** Nothing new: the proof that the App works where Android enforces its security rules (SELinux "enforcing"), as most phones do. Both handhelds only log what those rules would refuse. The Nova is switched to enforce them for this, and back afterwards. It ends the open proof of v1's ticket 09.

**Stories:** 64

**Blocked by:** None (can start immediately)

**Blocks:** 44 (The first normal release)

**Status:** ready-for-human (the owner beside the Nova, with a USB cable; steps in the Comments)

- [x] The maker's own switch is found in the Nova's settings, and what it does is written down before it is used. No other way of forcing the rules is tried. **Found and written down, not used**
- [ ] With the rules enforced, and checked to be: the App opens, a whole Build runs in it, and the game starts and plays from it
- [ ] There too: the Dock with its numbers, the Shared save folder, "All files" access for a game on the SD card, and sharing a log
- [ ] Whatever Android refused the App is listed, with what it cost. What a Player would notice becomes a ticket of its own
- [ ] The Android constraints lose their "to verify" marks where this settled them
- [ ] The switch is back where it was, and the Nova starts and is reachable over adb as before
- [ ] If the Nova has no such switch on the screen, or it doesn't work, the owner is told and decides what device to use

**Care:** Wireless adb may be gone after a restart, and the owner then has to plug the Nova in once. Say so before anything that restarts it, and don't do it while they are away.

## Comments

### 2026-12-23: the switch is there, and was left alone

**Nothing was switched, and nothing was proved about the strict rules.** The switch can probably be turned on over the screen but not off again without a restart, and the owner is away.

**Where:** the Nova's "Handheld Settings" (not Android's own settings), Advanced, near the end: **"Force SeLinux"**, off. It has no explanation beside it. No restart is mentioned, neither on the page nor in the app's texts for it.

**What it does,** read in the maker's settings app (`com.rp.settings`, 2.0 of 2026-07-20) and not seen happening:

- It keeps `enforce_switch_selinux` (0 or 1), and at each change writes that number to `/sys/fs/selinux/enforce_start`, a file of the maker's own kernel. So it should count at once
- The settings app may not write there itself. It asks the maker's root service (`pservice`) to do it

**Why it is probably a one-way switch:** the Nova's own rulebook (`/system`, `/system_ext`, `/product` and `/vendor`, `etc/selinux/*.cil`) lets the settings app neither look that service up nor call it, and lets the service neither open nor write files under `/sys/fs/selinux`. Today all of that passes, because the rules are only logged. Once they are enforced, "off" would still move on the screen, but nobody could carry it out. The Nova seems to start with the rules not enforced and to apply the kept number later, so "off" and then a restart should bring back today's state. That too is a conclusion, not a test.

**What else would stop meanwhile, by the same rulebook:** the maker's fan control (its app writes the fan's speed to `/sys/class/gpio5_pwm2`) and the performance modes (`pservice` writes the clocks). The fan may stay at the speed it had, and a Build heats the processor to 96 °C.

**What a restart costs:** adb over Wi-Fi. Its port 5555 is set only until the next start, so the Nova has to be plugged into the PC once.

**Steps for the owner,** about 45 minutes, most of it the Build:

1. Charge the Nova, have its USB cable at the PC, and tell the agent: "ticket 39, I'm beside the Nova". The agent notes the state of the Saves first
2. Set the Nova's fan to its strongest
3. Handheld Settings, Advanced, "Force SeLinux" on. Press nothing else there: "Re-enter Setup Wizard", "Factory settings" and "Run script as Root" are its neighbours
4. The agent checks that adb still answers and that the rules are enforced: the 9th byte of `/sys/fs/selinux/status` is 1 (0 today; adb may read it under the strict rules too), and refusals in the log say `permissive=0`
5. The agent does the items above once each, one Build included, and watches the temperature. Over 100 °C, or with the fan standing still, it stops the Build
6. "Force SeLinux" off. The agent looks at that byte again. If it is still 1, restart the Nova, plug it into the PC, and allow USB debugging if it asks. The agent puts adb back on Wi-Fi (`adb tcpip 5555`), looks at the byte once more and compares the Saves
7. If the Nova can't be reached or acts up under the strict rules: switch off as in 6, and restart

**Or another device:** any phone with a Snapdragon and Android 13 or newer that enforces the rules, as nearly all do, proves the same without touching the Nova. The Build needs no game files there; playing does.

**Release notes:** nothing; no code changed. The first normal release (ticket 44) still waits for this.

**Open decisions (owner)**

1. The Nova by the steps above, or a borrowed phone.

**Decided without asking**

- **The switch wasn't tried,** though nothing on the screen asks for a restart: the rulebook says that the way back is shut.
- **"Run script as Root",** the row below, would be another way than the maker's switch. It wasn't opened.
