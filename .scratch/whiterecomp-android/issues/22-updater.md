# 22: The updater

**What to build:** UpdateCheck in the core and the update offer in the App: the fork's releases, an opt-in beta channel, and a read-only GitHub token for a private repo.

**Stories:** 61, 62, 63, 64, 65

**Blocked by:** 21 (App releases from CI)

**Status:** ready-for-agent

- [ ] Reads only `vX.Y.Z` tags from the release list, never `releases/latest` (ticket 02)
- [ ] Downloads resume, come only from GitHub's own hosts, and are checked by size and SHA-256; JVM tests for each refusal
- [ ] Installs through Android's installer, never while the game or a Build runs, and leads to Android's "install unknown apps" setting when it is off
- [ ] The token is entered in Settings, kept in the App's private storage, and sent to no host but GitHub's. The kit's download (ticket 18, `UrlHttp`) uses it too, and the redirect to GitHub's asset host doesn't get it
- [ ] The owner installs one update by hand on the Nova
