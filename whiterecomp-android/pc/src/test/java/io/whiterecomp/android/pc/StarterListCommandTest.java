// SPDX-License-Identifier: GPL-3.0-or-later
// The command that puts handhelds' shader lists into the starter list, and the starter list the App brings: nothing but whole records is
// in it.
package io.whiterecomp.android.pc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.ShaderList;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StarterListCommandTest {
    private static final Path BROUGHT = Path.of("../app/src/main/assets", ShaderList.STARTER);

    @TempDir
    Path dir;

    /** The list the App brings, cut to {@code records} of its records from {@code from} on. */
    private Path part(String name, int from, int records) throws Exception {
        byte[] all = Files.readAllBytes(BROUGHT);
        byte[] part = Arrays.copyOf(all, 12 + 272 * records);
        System.arraycopy(all, 12 + 272 * from, part, 12, 272 * records);
        return Files.write(dir.resolve(name), part);
    }

    @Test
    void theListTheAppBringsHoldsRecordsAlone() throws Exception {
        byte[] file = Files.readAllBytes(BROUGHT);
        ShaderList list = ShaderList.read(file).orElseThrow();
        assertEquals(0, list.broken());
        assertTrue(list.size() >= 1725, "what the two handhelds had on 2026-12-23");
        assertArrayEquals(file, list.bytes()); // (so no two the same, and not a byte besides them)
    }

    @Test
    void newListsGoBehindWhatIsThere() throws Exception {
        Path starter = part("starter", 0, 10);
        String said = StarterListCommand.add(starter, Arrays.asList(part("nova", 5, 10), part("thor", 8, 10)));
        assertArrayEquals(Files.readAllBytes(part("all", 0, 18)), Files.readAllBytes(starter));
        assertEquals("nova: 10 combinations, 5 of them new\nthor: 10 combinations, 3 of them new\nstarter: 18 combinations, 10 before\n", said);
    }

    @Test
    void theFirstListsMakeAStarterList() throws Exception {
        Path starter = dir.resolve("starter");
        StarterListCommand.add(starter, Arrays.asList(part("nova", 0, 3)));
        assertArrayEquals(Files.readAllBytes(dir.resolve("nova")), Files.readAllBytes(starter));
    }

    @Test
    void whatIsLeftOutIsSaid() throws Exception {
        Path cut = Files.write(dir.resolve("cut"), Arrays.copyOf(Files.readAllBytes(part("nova", 0, 3)), 12 + 272 * 2 + 50));
        assertEquals("cut: 2 combinations, 2 of them new, 1 broken one left out\nstarter: 2 combinations, 0 before\n",
                StarterListCommand.add(dir.resolve("starter"), Arrays.asList(cut)));
    }

    @Test
    void aListOfAnotherVersionChangesNothing() throws Exception {
        Path starter = part("starter", 0, 3);
        byte[] before = Files.readAllBytes(starter);
        byte[] other = Files.readAllBytes(part("nova", 3, 3));
        other[8] = 4;
        Path another = Files.write(dir.resolve("another"), other);
        assertThrows(IllegalArgumentException.class, () -> StarterListCommand.add(starter, Arrays.asList(part("thor", 3, 3), another)));
        assertArrayEquals(before, Files.readAllBytes(starter));
        Files.write(starter, other); // (nor is a starter list that can't be read begun again without a word)
        assertThrows(IllegalArgumentException.class, () -> StarterListCommand.add(starter, Arrays.asList(part("thor", 3, 3))));
        assertArrayEquals(other, Files.readAllBytes(starter));
    }
}
