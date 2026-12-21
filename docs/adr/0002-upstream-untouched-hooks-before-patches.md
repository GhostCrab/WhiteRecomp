# Upstream stays untouched: hooks before patches, every touchpoint in a ledger

This fork must be able to pull **Upstream** releases cleanly. So no mirrored file is ever edited (`CLAUDE.md` has the table), and the fork's work lives in its own folders. When the **Runtime** must behave differently (for example, frame statistics for the **Dock**), the fork prefers, in order: (1) fork-owned C files compiled alongside Upstream's, (2) link-time wrapping of Upstream functions (`-Wl,--wrap=<symbol>`, already used by Upstream's Android link), (3) a text patch applied to the unpacked **Bundle** before the **Build**. The touchpoints ledger (`docs/upstream-touchpoints.md`) lists every Upstream internal the fork relies on: Bundle format, Runtime symbols and `.cfg` keys, hooks, patches. It is checked on each Upstream upgrade.

## Considered Options

- **Edit Upstream files in place and resolve conflicts at merge.** Rejected: Upstream rewrites `launcher_src/` wholesale on every release, so every sync would conflict, and Runtime edits can't live in this repo at all.
- **Text patches as the default.** Rejected: a patch carries Upstream's lines as context, and it breaks whenever Upstream edits nearby lines.
