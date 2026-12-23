# Triage Labels

The skills speak in terms of five canonical triage roles. This file maps those roles to the actual label strings used in this repo's issue tracker.

| Label in mattpocock/skills | Label in our tracker | Meaning                                  |
| -------------------------- | -------------------- | ---------------------------------------- |
| `needs-triage`             | `needs-triage`       | Maintainer needs to evaluate this issue  |
| `needs-info`               | `needs-info`         | Waiting on reporter for more information |
| `ready-for-agent`          | `ready-for-agent`    | Fully specified, ready for an AFK agent  |
| `ready-for-human`          | `ready-for-human`    | Requires human implementation            |
| `wontfix`                  | `wontfix`            | Will not be actioned                     |

When a skill mentions a role (e.g. "apply the AFK-ready triage label"), use the corresponding label string from this table.

One status more is this repo's own: `backlog`, for a ticket that is specified but that the owner has put off. No agent starts one, by itself or in a run over the whole spec (`/implement-spec`), even with all its blockers resolved; it isn't on the frontier, and a spec's run is complete without it. Only the owner takes it up, by naming the ticket.

Edit the "Label in our tracker" column to match whatever vocabulary you actually use.
