# 16: Steam sign-in

**What to build:** The Steam step of setup: signing in with a QR code or a password, and the check that the account owns the game. From ff9-recomp-android's JavaSteam code, behind the core's SteamPort. The last checks need the owner at the device and their Steam account.

**Stories:** 12, 13, 14, 15, 16, 17, 18

**Blocked by:** 15 (The setup flow and the storage step)

**Status:** ready-for-agent

- [ ] QR sign-in, with the code renewed before it runs out; password sign-in with Steam Guard (approved in the Steam app, or a typed code)
- [ ] Only a sign-in token is kept, never the password, and neither appears in a log. Other Steam sessions stay signed in
- [ ] Ownership is checked, with a clear message for another regional edition
- [ ] A token Steam revoked signs the Player out and asks again
- [ ] JVM tests with a scripted SteamPort for each path and failure
- [ ] The owner signs in both ways on the Nova
- [ ] New network endpoints and libraries are in the Release notes, with the libraries' licences
