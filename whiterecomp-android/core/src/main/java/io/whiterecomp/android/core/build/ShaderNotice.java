// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.ShaderPreparation;
import java.util.Optional;

/**
 * What a notification says of a preparing of shaders that has ended (ShaderService puts it up), for a Player who does something else
 * meanwhile; a Build's is BuildNotice. A preparing is over once: a compiling process that ends while the next one goes on doesn't end it,
 * and one that waits for a charger or for the App isn't over.
 *
 * @param page what pressing it opens
 */
public record ShaderNotice(String title, String text, LauncherPage page) {
    /**
     * Empty for one that nobody has to be told of: with the App in front the Player sees it, and one that they stopped or skipped was
     * their own doing.
     *
     * @param byPlayer it was asked to end, by Stop or Skip: how it then ended says nothing more
     */
    public static Optional<ShaderNotice> of(ShaderPreparation.Result ended, boolean byPlayer, boolean appInFront) {
        if (byPlayer || appInFront) return Optional.empty();
        switch (ended.kind()) {
            case DONE: return Optional.of(new ShaderNotice("The shaders are ready", "FINAL FANTASY XIII can be played.", LauncherPage.OPENED));
            case PROBLEM: return Optional.of(new ShaderNotice("Preparing the shaders failed", ended.problem(), LauncherPage.SHADERS));
            default: return Optional.empty();
        }
    }
}
