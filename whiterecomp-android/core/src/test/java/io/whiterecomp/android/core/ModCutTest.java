// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the process ends at three moments of an add, a replace, a removal, a switch, a moving in or a receiving (moments,
// Folders.before), the Mods page is opened, another Mod is added, and the same is added again and cancelled. What a Mod is after
// the cut is what it was before or what it would have been, never a part of either (tickets 58 to 60, 65, 66: "a set or an import
// that is cut off at any moment is never in use, and never looks whole").
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Folders;
import org.junit.jupiter.api.Test;

class ModCutTest extends ModCutRig {
    @Test
    void addingHdTexturesWithTheirFonts() throws Exception {
        cuts(w -> {}, w -> w.add(textures(100, true)), textures(100, true));
    }

    @Test
    void replacingHdTexturesAndTheirFonts() throws Exception {
        cuts(w -> w.add(textures(100, true)), w -> w.add(textures(160, true)), textures(160, true));
    }

    @Test
    void replacingHdFontsBesideHdTextures() throws Exception {
        cuts(w -> {
            w.add(textures(100, false));
            w.add(fonts(10));
        }, w -> w.add(fonts(20)), fonts(20));
    }

    @Test
    void removingHdTextures() throws Exception {
        cuts(w -> w.add(textures(100, true)), w -> w.remove(HdTextures.FOLDER), textures(100, true));
    }

    @Test
    void removingHdFontsThatAreOffBesideHdTextures() throws Exception {
        cuts(w -> {
            w.add(textures(100, true));
            w.mod(HdFonts.class).setOn(false);
        }, w -> w.remove(HdFonts.FOLDER), fonts(100));
    }

    @Test
    void switchingHdTexturesAndHdFontsOffAndOn() throws Exception {
        Act both = w -> w.add(textures(100, true));
        cuts(both, w -> w.mod(HdTextures.class).setOn(false), textures(100, true));
        cuts(both, w -> w.mod(HdFonts.class).setOn(false), textures(100, true));
        cuts(w -> {
            both.on(w);
            w.mod(HdTextures.class).setOn(false);
        }, w -> w.mod(HdTextures.class).setOn(true), textures(100, true));
        cuts(w -> {
            both.on(w);
            w.mod(HdFonts.class).setOn(false);
        }, w -> w.mod(HdFonts.class).setOn(true), textures(100, true));
    }

    @Test
    void movingHdTexturesIn() throws Exception {
        cuts(w -> {
            w.add(textures(100, false));
            w.moves = true;
        }, w -> w.add(textures(160, true)), textures(160, true));
    }
}
