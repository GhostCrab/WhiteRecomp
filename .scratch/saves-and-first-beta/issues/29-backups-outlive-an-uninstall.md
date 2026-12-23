# 29: Backups outlive an uninstall

**What to build:** Backups lie in a folder on shared storage that stays when the App is uninstalled. After installing it again, the Player finds the earlier Backups in the list, at most after pointing at the folder once.

**Stories:** 16, 17

**Blocked by:** 28 (Backups the Player makes, names, restores and deletes)

**Status:** ready-for-agent

- [ ] First the fact, with its source: where an app may write without a permission, what outlives an uninstall, and what the App can read there after it was installed again, on Android 10, 11 and newer. It goes into the Android constraints. Expected, not checked: a folder in `Documents` from Android 11 on, whose old files need the folder picker once after a new install; Android 10 has rules of its own
- [ ] New Backups go there. Those there are now move there, and being cut short in the middle loses none
- [ ] After a new install the earlier Backups are listed by themselves where Android lets the App read them. Where it doesn't, the page offers to point at the folder in Android's folder picker, once, and then lists them
- [ ] No permission is asked for, "All files" access included
- [ ] When the folder can't be written to, Backups go into App storage as now, and the page says that those go with the App
- [ ] Shown on the Nova with a real uninstall and install, once by a build with an ID of its own
- [ ] JVM tests for the choice of the folder, the move, and a folder that can't be read or written

**Care:** Never uninstall `io.whiterecomp.android` on a handheld for this: its game, its Build and the owner's Saves go with it. A test build with another ID has nothing to lose. Neither handheld runs Android 10 or 11, so what those do stays marked as not seen.
