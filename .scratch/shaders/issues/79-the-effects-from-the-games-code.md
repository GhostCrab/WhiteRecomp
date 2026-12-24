# 79: The effects, from the game's code

**What to build:** The combinations of the game's effects told from the game itself, as the models' are, so that a new attack doesn't pop in the first time.

**From:** the owner, 2026-12-24, at the end of the run over tickets 69 to 74

**Stories:** 1, 39

**Blocked by:** None

**Status:** backlog

**Limit:** one session, begun only when the owner names it.

- What there is: the files give the effects' shader pairs and most vertex shapes (`ModelCombinations.effects`). Their drawing state was never traced: 24 states are taken, chosen by what the lists show. That gives 130 of the 217 recorded ones, and 12 of the 27 new ones in a place the owner played on the Thor Max
- [ ] The game's code is followed from where it draws an effect, as ticket 70 did for the materials: which bytes of the effect's data set blending, depth, culling and alpha test, and where the vertex shape comes from when the data has none (36 of the 87 missing)
- [ ] Checked against every recorded effect, with a part held back. Or what stands in the way
- [ ] The number of combinations before and after: the 24 states for every pair are 9,312, and the true ones may be fewer
- [ ] The Player's pack takes in what is new at the next Play
