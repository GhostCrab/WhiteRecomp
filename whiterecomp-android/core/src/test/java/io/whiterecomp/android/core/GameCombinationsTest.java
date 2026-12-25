// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static io.whiterecomp.android.core.MadeUpGame.PIXEL;
import static io.whiterecomp.android.core.MadeUpGame.flagged;
import static io.whiterecomp.android.core.MadeUpGame.join;
import static io.whiterecomp.android.core.MadeUpGame.mesh;
import static io.whiterecomp.android.core.MadeUpGame.model;
import static io.whiterecomp.android.core.MadeUpGame.reading;
import static io.whiterecomp.android.core.MadeUpGame.shader;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameCombinationsTest {
    private static final byte[] VS = reading(1, new int[] {0, 0}, new int[] {5, 0});
    private static final byte[] PS = shader(PIXEL, 2);
    private static final int[][] SHAPE = {{0, 4, 4, 0}, {8, 2, 2, 8}};

    @TempDir Path folder;

    private Path game() {
        return folder.resolve("game");
    }

    private Path shaders() {
        return folder.resolve("shaders");
    }

    /** A game with one material of these flags on a mesh. */
    private void write(int flags) throws IOException {
        new MadeUpGame().file("a.trb", join(flagged("m", flags, VS, PS), model(mesh("m", "", 0, 12, SHAPE)))).write(game());
    }

    private GameCombinations combinations() {
        return new GameCombinations(shaders(), game(), GameCombinations.Models.NONE);
    }

    private List<Long> make() throws IOException {
        List<Long> given = new ArrayList<>();
        assertTrue(combinations().make(s -> given.add(s.hash()), (done, of) -> {}));
        return given;
    }

    @Test
    void madeOnceFromTheGamesFilesAndKeptAndEveryShaderGivenAlong() throws IOException {
        write(0x812);
        assertFalse(combinations().current());
        assertEquals(0, combinations().list(1, false).size());

        assertEquals(2, make().size());

        assertTrue(combinations().current());
        assertEquals(1, combinations().list(1, false).size());
    }

    @Test
    void theOptionsVariantsFollowFromTheKeptList() throws IOException {
        write(0x812);
        make();
        ShaderList interlaced = combinations().list(1, true);
        ShaderList four = combinations().list(4, false);

        assertEquals(2, interlaced.size());
        assertEquals(3, four.size()); // without, with four samples, and with coverage in place of the test
        assertEquals(3, combinations().list(8, false).size());
        assertEquals(1, ShaderNeeds.of("off", false, four).size());
        assertEquals(3, ShaderNeeds.of("msaa4", false, four).size());
    }

    @Test
    void madeAgainWhenTheGamesFilesHaveChanged() throws IOException {
        write(0x812);
        make();
        new MadeUpGame().file("a.trb", join(flagged("m", 0x812, VS, PS), model(mesh("m", "", 0, 12, SHAPE))))
                .file("b.trb", flagged("n", 0x812, VS, shader(PIXEL, 3))).write(game());

        assertFalse(combinations().current());
        assertEquals(1, combinations().list(1, false).size(), "the old one serves until then");
        make();
        assertTrue(combinations().current());
    }

    /** A Mod's model with a material of its own. */
    private GameCombinations.Model modModel() throws IOException {
        Path file = folder.resolve("mod.trb");
        Files.write(file, join(flagged("other", 0x810, VS, shader(PIXEL, 9)), model(mesh("other", "", 0, 12, SHAPE))));
        return new GameCombinations.Model("abc", file);
    }

    private GameCombinations with(GameCombinations.Model... on) {
        return new GameCombinations(shaders(), game(), new GameCombinations.Models(List.of(on), List.of(on)));
    }

    @Test
    void madeAgainForModelsItWasNotMadeWithAndServingAsItIsWithFewer() throws IOException {
        write(0x812);
        make();
        int own = combinations().list(1, false).size();
        GameCombinations.Model mod = modModel();
        assertFalse(with(mod).current());

        List<Long> given = new ArrayList<>();
        assertTrue(with(mod).make(s -> given.add(s.hash()), (done, of) -> {}));
        assertEquals(3, given.size(), "the Mod's own shader is read for it");
        assertTrue(with(mod).current());
        assertTrue(with(mod).list(1, false).size() > own);
        String stamp = with(mod).stamp();

        // switched off, still there
        GameCombinations off = new GameCombinations(shaders(), game(), new GameCombinations.Models(List.of(), List.of(mod)));
        assertTrue(off.current(), "it covers the game without the Mod");
        assertEquals(stamp, off.stamp(), "and nothing follows");
        assertEquals(with(mod).files(), off.files());

        // taken away: what of it was left out as absent is looked for again once it is back
        assertTrue(combinations().current());
        assertNotEquals(with(mod).files(), combinations().files());

        assertFalse(with(new GameCombinations.Model("def", mod.file())).current(), "other models");
    }

    @Test
    void madeAgainForANewerRule() throws IOException {
        write(0x812);
        make();
        Path note = shaders().resolve(GameCombinations.FOLDER).resolve("list.txt");
        Files.writeString(note, Files.readString(note).replace("rule=" + ModelCombinations.RULE, "rule=0"));
        assertFalse(combinations().current());
    }

    @Test
    void itsStampChangesWhenTheListIsMadeAndWithTheFiles() throws IOException {
        write(0x812);
        String unread = combinations().stamp();
        make();
        String made = combinations().stamp();
        assertNotEquals(unread, made);
        assertEquals(made, combinations().stamp());
        new MadeUpGame().file("b.trb", PS).write(game());
        assertNotEquals(made, combinations().stamp());
    }

    @Test
    void cutOffInTheReadingNothingCountsAsMade() throws IOException {
        write(0x812);
        make();
        write(0x818);
        try {
            combinations().make(s -> {
                throw new ShaderPreparation.Stopped();
            }, (done, of) -> {});
        } catch (ShaderPreparation.Stopped e) {
            // (the Player stopped it)
        }
        assertFalse(combinations().current());
    }

    /** After the reading too, while the list is put together and written: the game is to start. */
    @Test
    void stoppedWhileTheListIsPutTogetherNothingCountsAsMade() throws IOException {
        write(0x812);
        Path first = shaders().resolve(GameCombinations.FOLDER).resolve("models.bin");
        try {
            combinations().make(s -> {}, (done, of) -> {
                if (Files.exists(first)) throw new ShaderPreparation.Stopped();
            });
        } catch (ShaderPreparation.Stopped e) {
            // (stopped)
        }
        assertTrue(Files.exists(first));
        assertFalse(combinations().current());
    }

    /** Play asks for it: with no file another, none is read again. */
    @Test
    void theStampReadsNoFileAgainWhileSizesAndTimesAreAsTheyWere() throws IOException {
        write(0x812);
        String before = combinations().stamp();
        Path list = game().resolve("white_data/sys/filelistu.win32.bin");
        if (!Files.exists(list)) list = game().resolve("white_data/sys/filelistc.win32.bin");
        java.nio.file.attribute.FileTime time = Files.getLastModifiedTime(list);
        byte[] bytes = Files.readAllBytes(list);
        bytes[bytes.length - 1] ^= 1;
        Files.write(list, bytes);
        Files.setLastModifiedTime(list, time);
        assertEquals(before, combinations().stamp());
        Files.setLastModifiedTime(list, java.nio.file.attribute.FileTime.fromMillis(time.toMillis() + 5000));
        assertNotEquals(before, combinations().stamp());
    }
}
