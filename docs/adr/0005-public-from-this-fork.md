# The App goes public from this fork, under its own name, after Upstream was asked

The **App** is meant for everyone in the end. So it stays in this public fork and is released here, in place of the private repo the spec had planned: people need downloads that take no token. Because it fetches the **Bundle** from **Upstream**'s releases, whose code has no license, ps4star is asked before the first release of any kind, betas included, since a release here is visible to everyone. If they say no, nothing is published and the owner goes on using the App alone. With no answer after four weeks, the owner decides again.

A draft release isn't such a release (the owner, 2026-12-25): only accounts with write access to the repo see it, so the owner may make one to try the App before ps4star is asked.

What is hard to take back once a release is out: Android knows the App by its ID, `io.whiterecomp.android`, and installed copies ask `GhostCrab/WhiteRecomp` for updates. The App is called "WhiteRecomp for Android (unofficial)" and has an icon of its own, so nobody takes it for Upstream's (`com.whiterecomp.ff13`).

## Considered Options

- **A private repo with a token in the App.** The earlier plan. Every **Player** would need a token, and a fork can't be made private.
- **Publish without asking.** Nothing of Upstream's is redistributed (ADR 0001), but the App depends on their releases and their goodwill.
- **A neutral GitHub organization.** It would keep the owner's account out of the update address. The owner is fine with the account being seen.
