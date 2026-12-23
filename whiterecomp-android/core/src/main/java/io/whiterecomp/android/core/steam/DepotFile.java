// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.steam;

import java.util.List;

/**
 * A file of the game as Steam's list (the depot's manifest) has it.
 *
 * @param name its path in the game's folder, with {@code /} between folders
 * @param sha1 of the whole file, in lower-case hex; it means nothing for an empty file
 * @param chunks the parts it is downloaded in, by their place in the file
 */
public record DepotFile(String name, long size, String sha1, List<Chunk> chunks) {
    /** @param sha1 of its bytes in the file, which is also its name at Steam */
    public record Chunk(String sha1, long offset, int size) {}
}
