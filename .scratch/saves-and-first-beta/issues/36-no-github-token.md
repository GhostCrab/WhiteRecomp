# 36: The GitHub token and the private repo's plan go

**What to build:** Updates and downloads need no token, and nothing in the App or the docs speaks of a private repo any more.

**Stories:** 61, 62

**Blocked by:** None (can start immediately)

**Blocks:** 42 (The signing key and the first beta)

**Status:** backlog

**Don't start this ticket,** also when its blockers are resolved or a run is to build the whole spec. The owner put going public off on 2026-12-23 and takes it up again by naming this ticket.

- [ ] The Updates page has no token row or page, and no sentence of the App's asks for one
- [ ] Release lists, the App's updates and the Toolchain kit are read and downloaded without one; the code that carried it is gone
- [ ] A token that an older App kept is deleted from the device the first time the new one runs, and the beta choice in the same file stays
- [ ] A shared log still loses anything that looks like a GitHub token
- [ ] Too many questions to GitHub from one address get a sentence that says to try later. A token used to raise that limit
- [ ] The docs and comments that plan a private repo are corrected or point to ADR 0005: the App's README, ADR 0001's line that the App may never be public, and v1's open items
- [ ] The project's instructions for agents list the App's release workflow among the fork's own files (the owner approved it) and name this feature's spec beside v1's
- [ ] JVM tests: the kept file loses its token, and releases are read without one. On a handheld: the kit's download and the check for updates work
