// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: Home's one line about the cutscenes (CutscenesLine) in each state, and what a notification says when the work on them has ended
// (CutscenesNotice), over real files in the game's folder and the two records.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.CutsceneConversion.Download;
import io.whiterecomp.android.core.CutsceneConversion.Progress;
import io.whiterecomp.android.core.CutsceneConversion.Stage;
import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.CutscenesLine.Work;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@ParameterizedClass(name = "{0}")
@EnumSource(Language.class)
class CutscenesLineTest extends InEachLanguage {
    private static final Work NOTHING = new Work(false, null, "");
    private static final String GOES_ON = " The others come one after the other, and are skipped until then.";

    @TempDir Path temp;

    CutscenesLineTest(Language language) {
        super(language);
    }
    private CutsceneConversionTest.World w; // (its folder and records)

    @BeforeEach
    void aGameWithStandIns() throws IOException {
        w = new CutsceneConversionTest.World(temp, language);
    }

    private String line(Work conversion, Work download, Language spoken) {
        return CutscenesLine.of(Cutscenes.look(w.game), w.files, w, conversion, download, spoken).map(CutscenesLine::text).orElse("");
    }

    private String line(Work conversion) {
        return line(conversion, NOTHING, language);
    }

    private static Work at(Stage stage, String waitsFor, Download download, String problem) {
        return new Work(true, new Progress(stage, waitsFor, 0, 106, 0, 1, download, problem, false), "");
    }

    /** z016_us has 8 of the 106. */
    @Test
    void whileSmallerOnesAreMadeItSaysHowManyAreReadyOrWhyTheyWait() throws IOException {
        w.files.record = in("cutscenes=smaller:good\nstate=DONE\n");
        w.record = in("from steam\n");
        MadeUpCutscenes.original(file("016").in(w.game)); // (it plays from its original until it is made)
        String ready = "8 of 106 are ready.";
        assertEquals(ready + GOES_ON, line(NOTHING)); // (just before it is gone on with)
        assertEquals(ready + GOES_ON, line(new Work(true, null, "")));
        assertEquals(ready + GOES_ON, line(at(Stage.MAKING, null, null, null)));
        assertEquals(ready + GOES_ON, line(at(Stage.DOWNLOADING, null, new Download(file("000"), GameDownload.Stage.DOWNLOADING, 1, 2), null)));
        assertEquals(ready + " Waits: shaders are being prepared.", line(at(Stage.WAITING, "shaders are being prepared", null, null)));
        assertEquals(ready + " Paused: the battery is low. It goes on once a charger is plugged in.", line(at(Stage.BATTERY, null, null, null)));
        assertEquals(ready + " " + MeteredQuestion.WAITS, line(at(Stage.DOWNLOADING, null, new Download(file("000"), GameDownload.Stage.METERED, 0, 2), null)));
        assertEquals(ready + " Steam can't be reached now. The download goes on by itself when it can.",
                line(at(Stage.DOWNLOADING, null, new Download(file("000"), GameDownload.Stage.WAITING, 0, 2), null)));
        assertEquals(ready + " Steam ended this sign-in. Sign in again.", line(at(Stage.MAKING, null, null, "Steam ended this sign-in. Sign in again.")));
        assertEquals(ready + " No room.", line(new Work(false, null, "No room.")));
        w.record = in("paused\nfrom steam\n");
        assertEquals(ready + " Making the others is paused.", line(NOTHING));
        w.record = in("after the shaders\nfrom steam\n");
        assertEquals(ready + " The others come once the shaders are prepared.", line(NOTHING));
        w.record = in("done\nfrom steam\n"); // (the others went since)
        assertEquals(ready + " The Cutscenes page makes the others again.", line(NOTHING));
    }

    @Test
    void thoseThatAPcSendsAreAwaited() throws IOException {
        w.files.record = in("cutscenes=from-pc\nstate=DONE\n");
        assertEquals("0 of 106 have come from your PC.", line(NOTHING));
        for (Cutscenes.Original file : Cutscenes.ALL) {
            if (file.language() != language) continue;
            for (SmallerCutscenes.Cutscene cutscene : SmallerCutscenes.of(file)) {
                Path mp4 = java.nio.file.Files.write(cutscene.made(w.game, SmallerLevel.GOOD), new byte[] {1}); // (its look is the record's: PcCutscenesTest has whole ones)
                SmallerCutscenes.put(w.game, cutscene, mp4, new SmallerCutscenes.Checked(cutscene.name(), 1, "0".repeat(64), SmallerCutscenes.FOUND));
                if (file.number().equals("016") && cutscene.number() == 2) assertEquals(Cutscenes.look(w.game).count(language).smaller() + " of 106 have come from your PC.", line(NOTHING));
            }
        }
        assertEquals("", line(NOTHING));
    }

    @Test
    void withAllThereOrNoneWantedThereIsNoLine() throws IOException {
        w.files.record = "cutscenes=no\nstate=DONE\n";
        assertEquals("", line(NOTHING));
        w.files.record = "cutscenes=no\nstate=PAUSED\n";
        assertEquals("", line(NOTHING));
        w.files.record = in("cutscenes=smaller:good\nstate=DONE\n");
        MadeUpCutscenes.originals(w.game, language); // (all of them play, and are being made smaller)
        assertEquals("", line(at(Stage.MAKING, null, null, null)));
    }

    /** What a Player had before this App: a game put there by hand, and both kinds of record, with files that are missing. */
    @Test
    void whoeverHasTheAppAlreadyGetsNoLine() {
        for (String record : List.of("", "cutscenes=yes\nstate=DONE\n", "cutscenes=no\nstate=DONE\n", "cutscenes=with\nstate=DONE\n", in("cutscenes=english\nstate=DONE\n"))) {
            w.files.record = record;
            for (Language spoken : Language.values()) assertEquals("", line(NOTHING, NOTHING, spoken), record);
        }
    }

    @Test
    void whileOriginalsAreDownloadedOverAGameItCountsThemToo() throws IOException {
        w.files.record = in("cutscenes=english\nstate=RUNNING\ncutscenes alone=yes\n");
        MadeUpCutscenes.original(file("020").in(w.game));
        assertEquals("1 of 106 are ready." + GOES_ON, line(NOTHING, new Work(true, null, ""), language));
        assertEquals("1 of 106 are ready." + GOES_ON, line(NOTHING, new Work(true, null, ""), language.other())); // (the voices were switched back)
        assertEquals("1 of 106 are ready. No room.", line(NOTHING, new Work(false, null, "No room."), language));
        w.files.record = in("cutscenes=english\nstate=PAUSED\ncutscenes alone=yes\n");
        assertEquals("1 of 106 are ready. The download of the others is paused.", line(NOTHING));
    }

    // ---- the notification at the end

    private Optional<CutscenesNotice> notice(String problem, boolean signedOut, boolean appInFront) {
        return CutscenesNotice.of(w, Cutscenes.look(w.game), CutsceneChoice.NONE.made(language, SmallerLevel.GOOD), problem, signedOut, appInFront);
    }

    @Test
    void theEndIsToldWhereTheAppIsNotInFront() throws IOException {
        MadeUpCutscenes.originals(w.game, language);
        w.record = in("done\nfrom steam\n");
        assertEquals(Optional.of(new CutscenesNotice("The cutscenes are ready", "106 of 106 are ready to be seen in the game.", LauncherPage.CUTSCENES)), notice("", false, false));
        w.record = in("done\nfrom steam\nfailed=z020_us.win32.mp4 2 too few\n");
        assertEquals(Optional.of(new CutscenesNotice("Some cutscenes couldn't be made smaller", in("Couldn't be made smaller: z020_us. Its original file stays and plays."), LauncherPage.CUTSCENES)),
                notice("", false, false));
        assertEquals(Optional.empty(), notice("", false, true));
    }

    @Test
    void soIsWhatNeedsThePlayer() {
        w.record = in("from steam\n");
        assertEquals(Optional.of(new CutscenesNotice("The cutscenes need you", "No room.", LauncherPage.CUTSCENES)), notice("No room.", false, false));
        assertEquals(LauncherPage.STEAM, notice("Steam ended this sign-in. Sign in again.", true, false).get().page());
        assertEquals(Optional.empty(), notice("No room.", false, true));
    }

    /** Paused by the Player, ended by Android, or the choice is another one. */
    @Test
    void anEndThatIsNoneIsNotTold() {
        for (String record : List.of(in("paused\nfrom steam\n"), in("from steam\n"), in("after the shaders\nfrom steam\n"), "")) {
            w.record = record;
            assertEquals(Optional.empty(), notice("", false, false));
        }
    }
}
