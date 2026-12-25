// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/**
 * The enemies' resistances in the list of what moved, once both parts that change them have had their turn. It changes
 * nothing, and comes after the drops, as Upstream's list has them.
 */
final class ResistanceList implements RandoStep {
    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(EnemyTable.PATH) && (choices.does(ElementalResistances.PART) || choices.does(PhysicalMagicResistances.PART));
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        moved.append("\n== Enemy resistances (0 normal, 1 weak, 2 halved, 3 resistant, 4 immune, 5 absorbs: fire ice thunder water wind earth | physical magic)\n");
        int[][] places = {{0x128, 4}, {0x12f, 0}, {0x12f, 4}, {0x12e, 0}, {0x12e, 4}, {0x12d, 0}};
        for (Wpd.Record e : EnemyTable.enemies(w)) {
            moved.append(e.name).append(':');
            for (int[] p : places) moved.append(' ').append(w.byte8(e.at + p[0]) >> p[1] & 15);
            moved.append(" | ").append(w.byte8(e.at + 0x100) >> 3 & 7).append(' ').append(w.byte8(e.at + 0x128) & 15).append('\n');
        }
    }
}
