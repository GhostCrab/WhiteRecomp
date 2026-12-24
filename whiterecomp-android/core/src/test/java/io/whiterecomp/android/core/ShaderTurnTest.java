// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: whether Play, setup or a Build has shaders to prepare first, for each thing that can change, and a skip that holds or ends.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.ShaderTurn.Verdict;
import io.whiterecomp.android.core.build.BuildHistory;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShaderTurnTest {
    @TempDir Path shaders;

    private String driver = ShaderPack.SYSTEM;
    private String version = "a";
    private String antiAliasing = "fxaa4";
    private boolean interlaced;
    private String lists = "3";
    private String library = "lib-1";

    private boolean prepares = true;
    private List<ShaderList.Combination> brought = combinations(new long[] {1, 2, 1}, new long[] {1, 3, 1});
    private List<ShaderList.Combination> own = List.of();
    private int asked; // (how often the lists were read)
    private boolean listWanted;

    private final ShaderTurn.Facts facts = new ShaderTurn.Facts() {
        @Override
        public boolean prepares() {
            return prepares;
        }

        @Override
        public boolean listWanted() {
            return listWanted;
        }

        @Override
        public List<ShaderList.Combination> brought() {
            asked++;
            return ShaderNeeds.of(antiAliasing, false, list(brought));
        }

        @Override
        public List<ShaderList.Combination> all() {
            return ShaderNeeds.of(antiAliasing, false, list(brought), list(own));
        }
    };

    private static ShaderList list(List<ShaderList.Combination> some) {
        return ShaderList.of(some);
    }

    private static List<ShaderList.Combination> combinations(long[]... each) {
        return ShaderList.read(MadeUpShaderList.combining(each)).orElseThrow().combinations();
    }

    private ShaderTurn turn() {
        return new ShaderTurn(shaders, new ShaderTurn.State(driver, new ShaderPack.Version(version, version), antiAliasing, interlaced, lists, library));
    }

    private Verdict look() throws IOException {
        return turn().look(facts);
    }

    /** As a preparing that ran to its end leaves the pack. */
    private void prepare() throws IOException {
        ShaderPack pack = ShaderPack.open(shaders, driver, new ShaderPack.Version(version, version));
        pack.gameSettings();
        ShaderPreparationTest.writeCache(pack.cacheFile(), "a", 1000);
        pack.made(list(facts.all()), 0, 1);
        pack.finished(antiAliasing);
        asked = 0;
    }

    @Test
    void aFreshDeviceHasShadersToPrepareAndAPreparedOneNothing() throws Exception {
        assertEquals(Verdict.PREPARE, look());
        prepare();
        assertEquals(Verdict.NOTHING, look());
    }

    @Test
    void withNothingMissingTheListsAreNotReadTwice() throws Exception {
        prepare();
        look();
        asked = 0;
        assertEquals(Verdict.NOTHING, look());
        assertEquals(0, asked);
    }

    @Test
    void whatPlayItselfHasMetDoesNotHoldUpTheNextPlay() throws Exception {
        prepare();
        look();
        own = combinations(new long[] {1, 9, 1});
        assertEquals(Verdict.NOTHING, look());
    }

    @Test
    void anotherDriverHasItsOwnPackAndTheFirstKeepsIts() throws Exception {
        prepare();
        driver = ShaderPack.TURNIP;
        assertEquals(Verdict.PREPARE, look());
        driver = ShaderPack.SYSTEM;
        assertEquals(Verdict.NOTHING, look());
    }

    @Test
    void anotherVersionAnotherOptionAndALongerListEachHaveSomethingToPrepare() throws Exception {
        brought = combinations(new long[] {1, 2, 1}, new long[] {1, 4, 4});
        prepare();
        look();
        version = "b";
        assertEquals(Verdict.PREPARE, look());
        version = "a";
        antiAliasing = "msaa4";
        assertEquals(Verdict.PREPARE, look());
        antiAliasing = "fxaa4";
        brought = combinations(new long[] {1, 2, 1}, new long[] {1, 4, 4}, new long[] {1, 5, 1});
        lists = "4";
        assertEquals(Verdict.PREPARE, look());
    }

    /** No list of the App's has a variant for this anti-aliasing, but the device's own does, and nothing was ever prepared for it. */
    @Test
    void anOptionNeverPreparedForGoesByTheDevicesOwnListToo() throws Exception {
        own = combinations(new long[] {1, 7, 4});
        prepare();
        antiAliasing = "msaa4";
        assertEquals(Verdict.PREPARE, look());
    }

    @Test
    void aListStillToBeMadeFromTheGamesFilesIsSomethingToPrepare() throws Exception {
        prepare();
        look();
        listWanted = true;
        lists = "3 unread other-files";
        assertEquals(Verdict.PREPARE, look());
        turn().skip();
        assertEquals(Verdict.SKIPPED, look());
    }

    @Test
    void aPurgedPackIsOfferedAgain() throws Exception {
        prepare();
        look();
        ShaderPack.purge(shaders, ShaderPack.SYSTEM);
        assertEquals(Verdict.PREPARE, look());
    }

    @Test
    void aSkipHoldsAndReadsNothing() throws Exception {
        assertEquals(Verdict.PREPARE, look());
        turn().skip();
        assertEquals(Verdict.SKIPPED, look()); // (looked at once: whether something is missing)
        asked = 0;
        assertEquals(Verdict.SKIPPED, look());
        assertEquals(0, asked);
        own = combinations(new long[] {1, 9, 1}); // (played meanwhile)
        antiAliasing = "fxaa2"; // (needs the same as before)
        library = "lib-2"; // (the game was Built anew: the packs stay through that)
        assertEquals(Verdict.SKIPPED, look());
    }

    @Test
    void aSkipEndsWithTheFirstChangeAndDoesNotComeBack() throws Exception {
        Runnable[] changes = {
            () -> driver = ShaderPack.TURNIP,
            () -> version = "b",
            () -> antiAliasing = "msaa4",
            () -> interlaced = true,
            () -> lists = "4",
        };
        brought = combinations(new long[] {1, 2, 1});
        for (Runnable change : changes) {
            driver = ShaderPack.SYSTEM;
            version = "a";
            antiAliasing = "fxaa4";
            interlaced = false;
            lists = "3";
            turn().skip();
            assertEquals(Verdict.SKIPPED, look());
            change.run();
            assertEquals(Verdict.PREPARE, look());
            driver = ShaderPack.SYSTEM;
            version = "a";
            antiAliasing = "fxaa4";
            interlaced = false;
            lists = "3";
            assertEquals(Verdict.PREPARE, look());
        }
    }

    /** A rebuild that is cut off has purged first. */
    @Test
    void aPurgeEndsASkip() throws Exception {
        turn().skip();
        ShaderPack.purge(shaders, ShaderPack.TURNIP);
        assertEquals(Verdict.PREPARE, look());
    }

    @Test
    void afterAPreparingNothingIsLeftOfASkip() throws Exception {
        turn().skip();
        prepare();
        ShaderTurn.prepared(shaders);
        assertEquals(Verdict.NOTHING, look());
    }

    /** The last batch is noted and the record of a skip deleted, and only then does the press of "Skip" note one. */
    @Test
    void aSkipPressedAsAPreparingEndsLeavesNothingBehind() throws Exception {
        assertEquals(Verdict.PREPARE, look());
        prepare();
        ShaderTurn.prepared(shaders);
        turn().skip();
        assertEquals(Verdict.NOTHING, look());
        asked = 0;
        assertEquals(Verdict.NOTHING, look());
        assertEquals(0, asked);
    }

    /** As after play has compiled the rest. */
    @Test
    void aSkipOfWhatIsNoLongerMissingIsNotKept() throws Exception {
        turn().skip();
        assertEquals(Verdict.SKIPPED, look());
        prepare();
        assertEquals(Verdict.NOTHING, look());
    }

    @Test
    void aGameLibraryThatCannotPrepareHoldsNothingUpUntilItIsBuiltAnew() throws Exception {
        prepares = false;
        assertEquals(Verdict.NOTHING, look());
        prepares = true;
        assertEquals(Verdict.NOTHING, look()); // (the same library: not read again)
        library = "lib-2";
        assertEquals(Verdict.PREPARE, look());
    }

    /** A Build's record: one that began at that time and ended so. */
    private static Optional<BuildHistory.Entry> ended(long began, BuildHistory.Result result) {
        return Optional.of(new BuildHistory.Entry(began, null, 0, 0, 0, Map.of(), result, ""));
    }

    @Test
    void aBuildIsFollowedByTheShadersOnce() throws Exception {
        assertEquals(ShaderTurn.AfterBuild.NONE, ShaderTurn.afterBuild(shaders, false, ended(5, BuildHistory.Result.DONE)));
        ShaderTurn.buildBegan(shaders, 100);
        assertEquals(ShaderTurn.AfterBuild.NONE, ShaderTurn.afterBuild(shaders, true, ended(50, BuildHistory.Result.DONE)));
        assertEquals(ShaderTurn.AfterBuild.SHADERS, ShaderTurn.afterBuild(shaders, false, ended(101, BuildHistory.Result.DONE)));
        assertEquals(ShaderTurn.AfterBuild.NONE, ShaderTurn.afterBuild(shaders, false, ended(101, BuildHistory.Result.DONE)));
    }

    /** Failed, cancelled, or never begun (a metered download declined, which leaves an earlier Build's record the newest). */
    @Test
    void aBuildThatEndsAnyOtherWayIsFollowedByNothingAndForgotten() throws Exception {
        for (Optional<BuildHistory.Entry> last : List.of(ended(101, BuildHistory.Result.FAILED), ended(101, BuildHistory.Result.CANCELLED),
                ended(50, BuildHistory.Result.DONE), Optional.<BuildHistory.Entry>empty())) {
            ShaderTurn.buildBegan(shaders, 100);
            assertEquals(ShaderTurn.AfterBuild.NOTHING, ShaderTurn.afterBuild(shaders, false, last));
            assertEquals(ShaderTurn.AfterBuild.NONE, ShaderTurn.afterBuild(shaders, false, last));
        }
    }
}
