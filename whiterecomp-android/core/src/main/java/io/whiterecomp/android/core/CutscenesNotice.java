// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.List;
import java.util.Optional;

/**
 * What a notification says once the work on the smaller cutscenes has ended (ConversionService puts it up), for a Player who does something else
 * meanwhile: that they are there, or what it needs the Player for. What only waits, and goes on by itself, is in the notification of its progress.
 *
 * @param page what pressing it opens
 */
public record CutscenesNotice(String title, String text, LauncherPage page) {
    /**
     * Empty for an end that nobody has to be told of: with the App in front the Player sees it, a pause was their own doing, and what Android cut
     * short goes on by itself.
     *
     * @param wanted the Player's choice
     * @param problem why it ended too early; empty when nothing is wrong
     * @param signedOut that was because Steam ended the sign-in
     */
    public static Optional<CutscenesNotice> of(CutsceneConversion.Records records, Cutscenes there, CutsceneChoice wanted, String problem, boolean signedOut, boolean appInFront) {
        if (appInFront) return Optional.empty();
        if (!problem.isEmpty()) return Optional.of(new CutscenesNotice("The cutscenes need you", problem, signedOut ? LauncherPage.STEAM : LauncherPage.CUTSCENES));
        if (!CutsceneConversion.done(records)) return Optional.empty();
        List<String> givenUp = CutsceneConversion.givenUp(records);
        Cutscenes.Count n = there.count(wanted.made()::containsKey);
        String ready = n.all() - n.missing() + " of " + n.all() + " are ready to be seen in the game.";
        return Optional.of(CutscenesPage.givenUp(givenUp).map(names -> new CutscenesNotice("Some cutscenes couldn't be made smaller", names, LauncherPage.CUTSCENES))
                .orElse(new CutscenesNotice("The cutscenes are ready", ready, LauncherPage.CUTSCENES)));
    }
}
