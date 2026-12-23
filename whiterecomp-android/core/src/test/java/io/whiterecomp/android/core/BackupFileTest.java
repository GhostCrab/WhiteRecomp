// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: a Backup's file alone, since it has to say everything after an uninstall and on another device.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.SaveBackups.Why;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupFileTest {
    private static final byte[] SAVE = MadeUpSave.of("Chapter 1: A\n\nHere\nPlay Time: 001:00:00", 1);

    @TempDir Path folder;

    private static byte[] file(String name) {
        return BackupFile.of("ff13-02.dat", Why.CONFLICT, 1_766_491_200_123L, 1_766_400_000_000L, name, SAVE).with(SAVE);
    }

    /** Another App version, and ticket 30's import, have to read what this one wrote: so the text itself is held here. */
    @Test
    void itIsTheSaveAsItWasFollowedByALabel() {
        byte[] all = file("before the boss");

        assertArrayEquals(SAVE, Arrays.copyOf(all, 300_600));
        String label = new String(all, 300_600, all.length - 300_600, StandardCharsets.UTF_8);
        assertTrue(label.matches("\nWhiteRecomp backup 1\nsave=ff13-02.dat\nwhy=conflict\nmade=1766491200123\nwritten=1766400000000\n"
                + "sha1=[0-9a-f]{40}\nname=before the boss\nend\n"), label);
    }

    @Test
    void readFromTheStorageOrFromBytesItSaysTheSame() throws IOException {
        Path file = Files.write(folder.resolve("whatever it is called"), file("vor dem K\u00e4fig \ud83d\udc09"));

        BackupFile read = BackupFile.read(file);

        assertEquals("ff13-02.dat", read.save());
        assertEquals(Why.CONFLICT, read.why());
        assertEquals(1_766_491_200_123L, read.madeAt());
        assertEquals(1_766_400_000_000L, read.writtenAt());
        assertEquals("vor dem K\u00e4fig \ud83d\udc09", read.name());
        assertEquals(read, BackupFile.read(Files.readAllBytes(file)));
    }

    @Test
    void cutShortAnywhereItIsNone() throws IOException {
        byte[] all = file("before the boss");
        for (int length : new int[] {0, 12, 300_599, 300_600, 300_601, 300_700, all.length - 5, all.length - 1}) {
            byte[] cut = Arrays.copyOf(all, length);
            assertNull(BackupFile.read(cut), "" + length);
            assertNull(BackupFile.read(Files.write(folder.resolve("cut"), cut)), "" + length);
        }
    }

    @Test
    void anotherFileOfAnySizeIsNone() {
        assertNull(BackupFile.read(new byte[300_700]));
        assertNull(BackupFile.read(new byte[400_000]));
        assertNull(BackupFile.read(new String(file("x"), StandardCharsets.ISO_8859_1).replace("save=ff13-02.dat", "save=../../02.dat").getBytes(StandardCharsets.ISO_8859_1)));
        assertNull(BackupFile.read(new String(file("x"), StandardCharsets.ISO_8859_1).replace("made=17", "made=x7").getBytes(StandardCharsets.ISO_8859_1)));
    }

    @Test
    void oneThatWasImportedSaysWhen() {
        assertEquals(0, BackupFile.read(file("x")).importedAt());
        byte[] all = BackupFile.read(file("x")).importedAt(1_766_500_000_000L).with(SAVE);
        assertTrue(new String(all, StandardCharsets.ISO_8859_1).contains("\nimported=1766500000000\n"));
        assertEquals(1_766_500_000_000L, BackupFile.read(all).importedAt());
    }

    /** What the App may throw away by itself, it has to know as its own. */
    @Test
    void aReasonThatThisAppDoesNotKnowCountsAsThePlayers() {
        byte[] newer = new String(file("x"), StandardCharsets.ISO_8859_1).replace("why=conflict", "why=whatever").getBytes(StandardCharsets.ISO_8859_1);
        assertEquals(Why.PLAYER, BackupFile.read(newer).why());
    }

    @Test
    void aNameStaysOnOneLineAndShort() {
        assertEquals("a b end", BackupFile.read(file("  a\nb\r\nend\u0000 ")).name());
        assertEquals("", BackupFile.read(file(" \n ")).name());
        String dragons = "\ud83d\udc09".repeat(100);
        assertEquals("\ud83d\udc09".repeat(60), BackupFile.read(file(dragons)).name());
    }

    @Test
    void aSaveThatWasDamagedIsNoticed() {
        byte[] all = file("");
        assertArrayEquals(SAVE, BackupFile.read(all).saveIn(all));
        all[1000]++;
        assertNull(BackupFile.read(all).saveIn(all));
    }
}
