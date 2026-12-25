// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/**
 * A step of the Randomizer's: a change to tables for the parts it holds. {@link Randomizer} has them in the order that they
 * are done in, which matters where two change one table. A new part adds its file and a line there.
 */
interface RandoStep {
    /** Whether it changes the table at this path with these choices. */
    boolean changes(String path, RandoChoices choices);

    /** @param moved the list of what moved where, which the step adds to (the first region's only, others get one to throw away) */
    void apply(Wpd table, String path, RandoChoices choices, StringBuilder moved);
}
