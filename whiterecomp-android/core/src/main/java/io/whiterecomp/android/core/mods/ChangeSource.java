// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import io.whiterecomp.android.core.archive.GameArchive;
import java.io.IOException;
import java.util.Collections;
import java.util.Map;

/**
 * One Mod that changes the game's data: what it wants done to the entries of the archives. {@link ModFiles} asks each in turn
 * and makes one set out of all their changes. Each has a class of its own (SeventhArk.java) and a line in {@link ModFiles#sources}.
 */
public interface ChangeSource {
    /** An archive of the game's that is asked about: the region's main one, its models', or a zone's. */
    record Archive(Kind kind, String region, String zone) {
        public enum Kind { MAIN, MODELS, ZONE }
    }

    /** An entry's new content, made when its turn comes, so that one entry is in memory at a time. */
    interface Change {
        /** @return the new content, or null to leave the entry as it is */
        byte[] make(Original original) throws IOException;
    }

    interface Original {
        /** The entry as the game has it, unpacked. */
        byte[] read() throws IOException;
    }

    /** What a source says about one archive. The first source to change an entry has it, in the order of the list; one that then leaves it (null) gives way to the next. */
    interface Changes {
        void change(String path, Change change);

        /** The entry is read from where {@code at}'s bytes lie, as the game has them. It gives way to any {@link #change}. */
        void point(String path, String at);
    }

    /** The name the Player knows it by. */
    String name();

    /** Whether it is on, so that its changes belong in the set. */
    boolean wanted() throws IOException;

    /**
     * What tells apart what it would make now: its choices, the version of its rules, the sizes and dates of its own files. The
     * game's archives are not its business: ModFiles records them.
     */
    String madeFrom() throws IOException;

    /** How much room its changes may take, at most about. */
    long bytes() throws IOException;

    /** Whether it changes this zone's archive, such as "z105u". */
    default boolean changesZone(String zone) {
        return false;
    }

    /** Says what it changes in {@code archive}, whose entries {@code read} has. */
    void changes(Archive archive, GameArchive read, Changes changes) throws IOException;

    /**
     * Files of its own for the set, by plain names ending in ".txt", asked for once its entries are made. They are part of the
     * set: made with it, gone with it.
     */
    default Map<String, byte[]> files() throws IOException {
        return Collections.emptyMap();
    }

    /** What the question "play without it?" has to say beyond the usual; empty for nothing. */
    default String withoutIt() {
        return "";
    }
}
