// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import java.util.Optional;

/**
 * What Home says of the cutscenes while some that the Player asked for are missing, in the one line it has about them: how many can be seen
 * already, and why the rest waits. Setup's end says the same. There is none when all are there, when none are wanted, and when nothing that the
 * Player began is under way: a game from before the App asked about cutscenes gets no line that asks for something.
 */
public record CutscenesLine(String text) {
    /**
     * What becomes of the rest now.
     *
     * @param running it is being worked on
     * @param progress of making them smaller; null while there is nothing to say, and for originals
     * @param problem why the last run ended too early; empty when nothing is wrong
     */
    public record Work(boolean running, CutsceneConversion.Progress progress, String problem) {}

    private static final String GOES_ON = "The others come one after the other, and are skipped until then.";

    /**
     * @param conversion the work on smaller ones, and {@code download} the game's download, which gets originals
     * @param spoken the language of the game's voices: it is about those where any of them are wanted, else about the others
     */
    public static Optional<CutscenesLine> of(Cutscenes there, GameDownload.Records downloads, CutsceneConversion.Records records, Work conversion, Work download, Language spoken) {
        Optional<GameDownload> last = GameDownload.last(downloads);
        if (!last.isPresent()) return Optional.empty();
        CutsceneChoice wanted = last.get().cutscenes();
        Language language = wanted.wants(spoken) ? spoken : spoken.other();
        if (wanted.fromPc(language)) return CutscenesPage.awaited(there, language).map(CutscenesLine::new);
        if (wanted.smaller(language) != null) return line(there, language, whyNotYet(records, conversion));
        if (!wanted.originals().contains(language) || last.get().state() == GameDownload.State.DONE) return Optional.empty();
        String why = !download.problem().isEmpty() ? download.problem() : last.get().state() == GameDownload.State.PAUSED ? "The download of the others is paused." : GOES_ON;
        return line(there, language, why);
    }

    private static Optional<CutscenesLine> line(Cutscenes there, Language language, String why) {
        Cutscenes.Count n = there.count(language);
        if (n.missing() == 0) return Optional.empty();
        return Optional.of(new CutscenesLine((n.all() - n.missing() + " of " + n.all() + " are ready. " + why).trim()));
    }

    private static String whyNotYet(CutsceneConversion.Records records, Work work) {
        if (!work.running()) {
            if (!work.problem().isEmpty()) return work.problem();
            if (CutsceneConversion.paused(records)) return "Making the others is paused.";
            if (CutsceneConversion.done(records)) return "The Cutscenes page makes the others again."; // (they went since)
            return CutsceneConversion.afterShaders(records) ? "The others come once the shaders are prepared." : GOES_ON;
        }
        CutsceneConversion.Progress progress = work.progress();
        if (progress == null) return GOES_ON;
        switch (progress.stage()) {
            case WAITING:
            case BATTERY: return progress.line();
            default: return progress.held().isEmpty() ? GOES_ON : progress.held();
        }
    }
}
