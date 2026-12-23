# 37: The App shows the licenses of what it contains

**What to build:** Settings' Help has a page with every library in the App, its version and its license's full text, the App's own license and where its source code is.

**Stories:** 60

**Blocked by:** None (can start immediately)

**Blocks:** 42 (The signing key and the first beta)

**Status:** backlog

**Don't start this ticket,** also when its blockers are resolved or a run is to build the whole spec. The owner put going public off on 2026-12-23 and takes it up again by naming this ticket.

- [ ] Every library in the release APK is listed, those that others brought along included, each with its version, its license and the full text, read from that library's own files or repository
- [ ] The App's own license (GPL-3.0-or-later) and the address of its source code are on the page
- [ ] It says that the Runtime comes from Upstream and the Toolchain kit from LLVM, that both are fetched on the device, and where their own license lists are
- [ ] Each license fits with the App's GPL-3.0-or-later. One that doesn't goes to the owner at once
- [ ] The release check fails when a library is in the APK and not on the page. That is shown once by leaving one out
- [ ] The release check still passes: contents and size, whose limit may grow
- [ ] The page can be read with the controller, long texts included. The owner gets a screenshot
