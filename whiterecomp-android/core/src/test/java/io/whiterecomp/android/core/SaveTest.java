// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: which files of a folder are Saves, and what each is listed with. The folder is a real one.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SaveTest {
    private static final long NOON = 1_766_491_200_000L;

    @TempDir Path folder;

    private void write(String name, byte[] bytes, long at) throws IOException {
        Files.write(folder.resolve(name), bytes);
        Files.setLastModifiedTime(folder.resolve(name), FileTime.fromMillis(at));
    }

    @Test
    void eachSaveIsListedByItsNumberWithWhatItSaysAndWhenItWasWritten() throws IOException {
        write("ff13-10.dat", MadeUpSave.of("Chapter 2: B\n\nThere\nPlay Time: 002:00:00", 1), NOON);
        write("ff13-02.dat", MadeUpSave.of("Chapter 1: A\n\nHere\nPlay Time: 001:00:00", 1), NOON + 1000);

        List<Save> saves = Save.in(folder);

        assertEquals(List.of(new Save("ff13-02.dat", new SaveDescription("Chapter 1: A", "Here", "Play time 1:00:00"), NOON + 1000),
                new Save("ff13-10.dat", new SaveDescription("Chapter 2: B", "There", "Play time 2:00:00"), NOON)), saves);
        assertEquals("Save Data 03", saves.get(0).title());
        assertEquals("Save Data 11", saves.get(1).title());
    }

    @Test
    void aSaveThatSaysNothingIsListedAllTheSame() throws IOException {
        write("ff13-00.dat", new byte[MadeUpSave.BYTES], NOON);

        assertEquals(List.of(new Save("ff13-00.dat", SaveDescription.NONE, NOON)), Save.in(folder));
    }

    @Test
    void anotherFileIsNoSave() throws IOException {
        byte[] whole = MadeUpSave.of("Chapter 1: A\n\nHere\nPlay Time: 001:00:00", 1);
        write("ff13-00.dat", Arrays.copyOf(whole, whole.length - 1), NOON);
        write("ff13-01.dat.xrctmp", whole, NOON); // (the Runtime writes a Save under this name first)
        write("ff13-100.dat", whole, NOON);
        write("other.dat", whole, NOON);
        Files.createDirectory(folder.resolve("ff13-05.dat"));

        assertEquals(List.of(), Save.in(folder));
    }

    @Test
    void withoutTheFolderThereAreNone() throws IOException {
        assertEquals(List.of(), Save.in(folder.resolve("not-yet")));
    }
}
