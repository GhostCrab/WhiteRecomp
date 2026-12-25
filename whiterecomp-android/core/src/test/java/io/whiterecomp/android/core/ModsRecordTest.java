// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the Mods' own record, mods.txt: changes from several threads all stay, and one that is there and can't be read is not
// "nothing on" (tickets 58 and 63: "while the Randomizer is on, no path syncs by itself").
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModsRecordTest {
    @TempDir Path dir;

    /** A record that takes its time to be read, as a slow storage does. */
    private static final class Slow implements Mods.Store {
        volatile String text = "";

        @Override
        public String read() {
            String now = text;
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            return now;
        }

        @Override
        public void write(String changed) {
            text = changed;
        }
    }

    private interface Change {
        void make() throws IOException;
    }

    @Test
    void changesFromSeveralThreadsAllStay() throws Exception {
        Slow store = new Slow();
        ModFolders folders = new ModFolders(List.of(dir));
        RandomizerMod randomizer = new RandomizerMod(store, change -> {
            change.make();
            return "";
        });
        List<Thread> threads = List.of(
                new Thread(run(() -> randomizer.setOn(true))),
                new Thread(run(() -> new ButtonIcons(folders, store).setOn(false))),
                new Thread(run(() -> new Translations(folders, store).choose("translations/x"))),
                new Thread(run(() -> new HdFonts(folders, store).setOn(false))),
                new Thread(run(() -> new ModelsMod(CharacterModels.Kind.SCULPT, folders, store).setOn(false))),
                new Thread(run(() -> Mods.of(new OptionsTableTest.FakeConfig(""), folders, store, change -> "")
                        .added(new ModImport.Found("x", "button_icons", 0, null, null, 0, "", false, dir.resolve("button_icons"), null)))));
        threads.forEach(Thread::start);
        for (Thread thread : threads) thread.join();
        assertTrue(randomizer.on(), store.text);
        for (String key : new String[] {"translation=translations/x", "hd_fonts.off=1", "sculpt.off=1", "at.button_icons="}) {
            assertTrue(store.text.contains(key), key + " in " + store.text);
        }
    }

    private static Runnable run(Change change) {
        return () -> {
            try {
                change.make();
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        };
    }

    @Test
    void aRecordThatIsThereAndCantBeReadIsNotEmpty() throws IOException {
        Path record = dir.resolve("mods.txt");
        Mods.Store store = Mods.fileStore(record);
        assertEquals("", store.read());
        store.write("randomizer=on\n");
        assertEquals("randomizer=on\n", Mods.fileStore(record).read());
        store.write("");
        assertEquals("", store.read());

        Files.createDirectory(record); // (there, and not to be read)
        assertThrows(IOException.class, store::read);
        assertTrue(RandomizerMod.isOn(store));
    }
}
