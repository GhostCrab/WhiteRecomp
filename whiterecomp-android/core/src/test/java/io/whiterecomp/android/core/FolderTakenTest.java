// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: whether the game took HD Textures, HD Fonts and GUI and Better Button Icons, from its own log (the lines:
// docs/upstream-touchpoints.md). Tickets 59, 60 and 65.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FolderTakenTest {
    private static final String CONFIG = "A=1\nXRC_HD_DIR=/card/Mods/hd\nXRC_BUTTON_ICONS=/card/Mods/button_icons\n";
    private static final List<String> ALL = List.of("HD Textures", "HD Fonts and GUI", "Better Button Icons");
    private static final String GOING = "xrc: gamepads: SDL 2.0.0 (x): 1 joystick(s), 1 of them known controllers\n";
    /** A movie's sound: the game got as far as drawing. */
    private static final String FAR = GOING + "xrc: xaudio2: Bink2 made a source voice 0001: format 0001, 2 channels\n";

    @TempDir Path dir;

    private FolderTaken started(String config, List<String> on) throws IOException {
        FolderTaken taken = new FolderTaken(dir.resolve("note.txt"));
        taken.started(on, config);
        return taken;
    }

    private Set<String> missedAfter(String log) throws IOException {
        FolderTaken taken = started(CONFIG, ALL);
        Path file = Files.writeString(dir.resolve("ff13.log"), log);
        taken.look(file);
        return taken.missed();
    }

    @Test
    void whatTheLogShowsAsReadIsTaken() throws IOException {
        assertEquals(Set.of(), missedAfter(FAR + "xrc: hd: /card/Mods/hd/sys/filelistu.win32.bin\n"
                + "xrc: hd textures: 2 hashes (/card/Mods/hd/hd_textures/hash_database.txt)\n"
                + "xrc: button icons: on (/card/Mods/button_icons)\n"));
    }

    @Test
    void theIconsAreKnownByTheWordsOfEitherRelease() throws IOException { // (a Build from v0.0.43 plays on after the App's update)
        String hd = FAR + "xrc: hd: /card/Mods/hd/sys/filelistu.win32.bin\n" + "xrc: hd textures: 2 hashes (/card/Mods/hd/hd_textures/hash_database.txt)\n";
        assertEquals(Set.of(), missedAfter(hd + "xrc: button icons: on (/card/Mods/button_icons)\n"));
        assertEquals(Set.of(), missedAfter(hd + "xrc: button icons: imported ones found\n"));
        assertEquals(Set.of("Better Button Icons"), missedAfter(hd + "xrc: button icons: imported ones not found\n"));
        assertEquals(Set.of("Better Button Icons"), missedAfter(hd + "xrc: button icons: imported ones found\nxrc: button icons: button_xb not loaded\n"));
    }

    @Test
    void aGameThatDrewAndNamesNoneOfThemDidNotTakeThem() throws IOException {
        assertEquals(Set.copyOf(ALL), missedAfter(FAR));
    }

    @Test
    void aGameThatNeverCameThatFarSaysNothing() throws IOException {
        assertEquals(Set.of(), missedAfter(""));
        assertEquals(Set.of(), missedAfter(GOING));
    }

    @Test
    void iconsThatDidNotLoadAreNotTaken() throws IOException {
        assertEquals(Set.of("Better Button Icons"), missedAfter(GOING + "xrc: button icons: on (/card/Mods/button_icons)\n"
                + "xrc: button icons: /card/Mods/button_icons/button_xb.dds not loaded\n"));
    }

    @Test
    void onlyWhatIsOnAndWasNamedIsExpected() throws IOException {
        FolderTaken taken = started("XRC_BUTTON_ICONS=/card/Mods/button_icons\n", ALL);
        taken.look(Files.writeString(dir.resolve("ff13.log"), FAR));
        assertEquals(Set.of("Better Button Icons"), taken.missed());
        taken = started(CONFIG, List.of("HD Textures"));
        assertEquals(Set.of(), taken.missed()); // (a new start forgets the last)
        taken.look(dir.resolve("ff13.log"));
        Files.setLastModifiedTime(dir.resolve("ff13.log"), FileTime.fromMillis(1000));
        assertEquals(Set.of(), started(CONFIG, ALL).missed());
    }

    @Test
    void aModSwitchedOffOrRemovedSinceIsNoLongerComplainedOf() throws IOException {
        FolderTaken taken = started(CONFIG, ALL);
        taken.look(Files.writeString(dir.resolve("ff13.log"), FAR));
        assertEquals(Set.of("HD Textures"), taken.missed(List.of("HD Textures", "Hard Mode")));
        assertEquals(Set.of(), taken.missed(List.of()));
    }

    @Test
    void aLogOlderThanTheStartLeavesItToWait() throws IOException {
        Path file = Files.writeString(dir.resolve("ff13.log"), FAR);
        Files.setLastModifiedTime(file, FileTime.fromMillis(1000));
        FolderTaken taken = started(CONFIG, ALL);
        taken.look(file);
        assertEquals(Set.of(), taken.missed());
        Files.writeString(file, FAR);
        taken.look(file);
        assertEquals(Set.copyOf(ALL), taken.missed());
    }
}
