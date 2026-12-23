# 42: The signing key and the first beta, with the owner

**What to build:** The first version that anyone can install: a signed beta on the fork's Releases. The owner makes the signing key, with the steps in v1's ticket 21, and decides the moment. It ends that ticket.

**Stories:** 63 (installing), 68, 69, 73

**Blocked by:** 31 (A Conflict is asked about), 36 (The GitHub token goes), 37 (Licenses), 38 (Name and icon), 41 (ps4star is asked)

**Blocks:** 43 (An update from one beta to the next)

**Status:** backlog

**Don't start this ticket,** also when its blockers are resolved or a run is to build the whole spec. The owner put going public off on 2026-12-23 and takes it up again by naming this ticket.

- [ ] ps4star's answer allows it, or the owner decided after four weeks without one
- [ ] The key is made by the owner, kept outside the repo and backed up in a second place. Its password is in no file, log or message
- [ ] The repo and its history are looked through once more for game files, Saves, Upstream's code, keys, tokens and the owner's private data
- [ ] The release's notes say that it is a beta, for which devices, what isn't proved yet (the strict rules, if ticket 39 is still open; the first real Sync, if 34 is), how to report a fault, and which Upstream release it pins
- [ ] The full check and the device checks pass on the version to be released
- [ ] The owner pushes the tag, or tells the agent to. The workflow publishes the APK with its size and SHA-256
- [ ] The published APK is downloaded and installed on a handheld as a stranger would, up to the start of a game, with no token and no adb

**Care:** The test App on the handhelds has another key, so Android refuses the release over it. Uninstalling the test App deletes its Saves and a game in App storage: copy the Saves first, and ask the owner which handheld to use.
