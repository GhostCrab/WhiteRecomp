// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: when a download asks the Player about a metered connection, what a yes and a no bring about, and how long a yes holds.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MeteredQuestionTest {
    @TempDir
    Path dir;

    private boolean metered;

    /** One run of the download of {@code what}, as after a restart of the App. */
    private MeteredQuestion run(String what) {
        return new MeteredQuestion(() -> metered, new MeteredYes(dir.resolve("metered.txt"), what));
    }

    @Test
    void anotherConnectionIsNotAskedAbout() {
        MeteredQuestion question = run("a");
        assertTrue(question.mayDownload(500));
        assertEquals(OptionalLong.empty(), question.open());
    }

    @Test
    void aMeteredOneWaitsForAYesAndSaysHowMuchIsStillToCome() throws IOException {
        metered = true;
        MeteredQuestion question = run("a");
        assertFalse(question.mayDownload(500));
        assertEquals(OptionalLong.of(500), question.open());
        question.yes();
        assertEquals(OptionalLong.empty(), question.open());
        assertTrue(question.mayDownload(500));
    }

    @Test
    void aDownloadThatFindsItselfOnAMeteredConnectionAsksThen() {
        MeteredQuestion question = run("a");
        assertTrue(question.mayDownload(500));
        metered = true;
        assertFalse(question.mayDownload(300));
        assertEquals(OptionalLong.of(300), question.open());
    }

    @Test
    void anotherConnectionTakesTheQuestionBack() {
        metered = true;
        MeteredQuestion question = run("a");
        question.mayDownload(500);
        metered = false;
        assertTrue(question.mayDownload(500));
        assertEquals(OptionalLong.empty(), question.open());
    }

    @Test
    void aYesHoldsForThatDownloadAfterARestartToo() throws IOException {
        metered = true;
        MeteredQuestion question = run("a");
        question.mayDownload(500);
        question.yes();
        assertTrue(run("a").mayDownload(400));
        assertFalse(run("b").mayDownload(400)); // (another one)
    }

    @Test
    void aNoIsNotAskedAgainInThatRunButInTheNext() {
        metered = true;
        MeteredQuestion question = run("a");
        question.mayDownload(500);
        assertFalse(question.declined());
        question.no();
        assertTrue(question.declined());
        assertFalse(question.mayDownload(500)); // (by a thread that hasn't heard of it)
        assertEquals(OptionalLong.empty(), question.open());
        assertFalse(run("a").mayDownload(500));
    }

    /** Setup's Prepare runs beside the game's download: the game's question is for both. */
    @Test
    void theYesToTheGamesQuestionIsForWhatTheBuildNeedsToo() throws IOException {
        MeteredYes game = new MeteredYes(dir.resolve("game.txt"), "game"), build = new MeteredYes(dir.resolve("build.txt"), "build");
        MeteredQuestion both = new MeteredQuestion(() -> metered, MeteredQuestion.yesToBoth(game, build));
        MeteredQuestion prepare = new MeteredQuestion(() -> metered, build);
        assertTrue(prepare.mayDownload(100));
        metered = true; // (in the middle of both)
        assertFalse(both.mayDownload(600));
        assertFalse(prepare.mayDownload(100));
        assertTrue(both.unanswered());
        both.yes();
        assertFalse(both.unanswered());
        assertTrue(prepare.mayDownload(100)); // (nobody asks for it)
        assertEquals(OptionalLong.empty(), prepare.open());
        assertTrue(new MeteredQuestion(() -> true, game).mayDownload(1));
    }

    @Test
    void theGamesQuestionNamesWhatTheBuildNeeds() {
        assertEquals("Download the game over this connection?", MeteredQuestion.ofTheGame(0));
        assertEquals("Download the game and what its Build needs over this connection?", MeteredQuestion.ofTheGame(112_000_000));
    }

    /** An answer can come as the question is taken back: a press on what was still on the screen. */
    @Test
    void aNoToAQuestionTakenBackEndsNothing() {
        metered = true;
        MeteredQuestion question = run("a");
        question.mayDownload(500);
        metered = false;
        question.mayDownload(500);
        question.no();
        assertFalse(question.declined());
        assertTrue(question.mayDownload(500));
    }

    /** The answer can't be written down: it holds as long as the App runs. */
    @Test
    void aYesOnAFullStorageHoldsForThisRun() {
        metered = true;
        MeteredQuestion question = new MeteredQuestion(() -> metered, new MeteredQuestion.Kept() {
            @Override
            public boolean yes() {
                return false;
            }

            @Override
            public void keepYes() throws IOException {
                throw new IOException("ENOSPC");
            }
        });
        question.mayDownload(500);
        org.junit.jupiter.api.Assertions.assertThrows(IOException.class, question::yes);
        assertTrue(question.mayDownload(500));
    }

    @Test
    void theYesIsForgottenWithItsFile() throws IOException {
        MeteredYes kept = new MeteredYes(dir.resolve("metered.txt"), "a");
        kept.keepYes();
        assertTrue(kept.yes());
        kept.forget();
        assertFalse(kept.yes());
        assertFalse(Files.exists(dir.resolve("metered.txt")));
        kept.forget(); // (there is none)
    }

    @Test
    void theQuestionNamesTheSizeStillToCome() {
        assertTrue(MeteredQuestion.text(111_478_619L).contains(" 112 MB "), MeteredQuestion.text(111_478_619L));
        assertTrue(MeteredQuestion.text(999_000_001L).contains(" 1.0 GB "), MeteredQuestion.text(999_000_001L));
        assertTrue(MeteredQuestion.text(18_934_000_000L).contains(" 19 GB "), MeteredQuestion.text(18_934_000_000L));
        assertTrue(MeteredQuestion.text(12).contains(" 1 MB "));
    }
}
