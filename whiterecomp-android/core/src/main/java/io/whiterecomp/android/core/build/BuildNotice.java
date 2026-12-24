// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.build.BuildHistory.Entry;
import java.util.Optional;

/**
 * What a notification says of a Build that has ended (BuildService puts it up), for a Player who does something else meanwhile.
 *
 * @param page what pressing it opens
 */
public record BuildNotice(String title, String text, LauncherPage page) {
    /**
     * Empty for a Build that nobody has to be told of: with the App in front the Player sees it, a cancelled one was their own
     * doing, and one that was cut short goes on.
     *
     * @param shadersFollow shaders are to be prepared next, which starts with the App in front alone
     */
    public static Optional<BuildNotice> of(Entry ended, boolean appInFront, boolean shadersFollow) {
        if (appInFront) return Optional.empty();
        switch (ended.result()) {
            case DONE: return Optional.of(new BuildNotice("The Build is done", "FINAL FANTASY XIII is Built for this device."
                    + (shadersFollow ? " Open WhiteRecomp to prepare its shaders." : ""), LauncherPage.OPENED));
            case FAILED: return Optional.of(new BuildNotice("The Build failed", ended.problem(), LauncherPage.BUILD_NOW));
            default: return Optional.empty();
        }
    }
}
