// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.view.View;
import io.whiterecomp.android.core.ImportedMod;
import io.whiterecomp.android.core.ModImport;
import java.io.IOException;
import java.util.List;

/**
 * The page of a Mod that is made on a PC, while it isn't here: how to make it there, and the two ways to bring it over, "Receive from a
 * PC" and a folder that was copied. Each of the three says its own words.
 */
abstract class FromPcSection extends ImportedModSection {
    private static final String MAKE = "1. Make it on your PC", ADD = "Add the folder";

    private final ImportedMod mod;
    private final ModAdding adding;
    private final Runnable receive;

    /** @param receive opens the page "Receive from a PC" */
    FromPcSection(Activity activity, ImportedMod mod, RuntimeConfigFile file, ModAdding adding, Runnable receive) {
        super(activity, mod, file, adding);
        this.mod = mod;
        this.adding = adding;
        this.receive = receive;
    }

    /** What to do in WhiteRecomp for Windows. */
    abstract String make();

    /** Which folder that leaves on the PC. */
    abstract String folder();

    /** What else there is to know of adding the folder; empty for nothing. */
    String more() {
        return "";
    }

    /** A folder that was found and only has to be taken; false when there is none. */
    boolean offer(List<View> rows, String focus) {
        return false;
    }

    @Override
    final void missing(List<View> rows, String focus) throws IOException {
        if (ImportService.adding().equals(mod.name())) {
            super.missing(rows, focus);
            return;
        }
        long part = mod.partBytes();
        if (part > 0) {
            Ui.below(pane(), Ui.section(activity, "Not finished"), 18);
            Ui.below(pane(), Ui.body(activity, ModImport.size(part) + " of it is here already. Add the same folder again, and it goes on from there."), 4);
            offer(rows, focus);
            addFolder(rows, focus);
            Ui.below(pane(), ends(part, rows), 14);
            return;
        }
        Ui.below(pane(), Ui.section(activity, "How to get it"), 18);
        rows.add(add(Ui.leads(Ui.row(activity, MAKE, "In WhiteRecomp for Windows, under \u201cFeatures & Mods\u201d. " + make(), "", this::openPage),
                R.drawable.ic_open), MAKE, focus, 8));
        Ui.below(pane(), Ui.section(activity, "2. Bring it here, one way or the other"), 18);
        offer(rows, focus);
        rows.add(add(Ui.leads(Ui.row(activity, ReceiveSection.NAME, "A small program there sends it over your network.", "", receive), R.drawable.ic_chevron),
                ReceiveSection.NAME, focus, 8));
        addFolder(rows, focus);
        if (!more().isEmpty()) Ui.below(pane(), Ui.text(activity, more(), 13, R.color.text_quiet, 400), 10);
    }

    private void addFolder(List<View> rows, String focus) {
        rows.add(add(Ui.leads(Ui.row(activity, ADD, "Copied here by USB, a card or the network. It is " + folder(), "", adding::askFolder), R.drawable.ic_chevron),
                ADD, focus, 8));
    }
}
