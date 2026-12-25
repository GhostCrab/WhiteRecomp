// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** The music tracks traded among the scenes, by entries that point at each other's data; the fanfare and jingles stay. */
final class Music implements RandoRemap {
    static final RandoPart PART = new RandoPart(RandoPart.MUSIC, "music", "Music",
            "The game's music tracks traded among the scenes (the fanfare and jingles stay).");

    private static final List<String> KEPT = Arrays.asList("music_fanfare", "music_result", "music_6gameover");

    @Override
    public boolean wanted(RandoChoices choices) {
        return choices.does(PART);
    }

    @Override
    public void remap(Entries entries, RandoChoices choices, Map<String, String> points, StringBuilder moved) {
        List<String> tracks = new ArrayList<>();
        for (String path : entries.paths()) {
            String name = base(path);
            while (name.lastIndexOf('.') > 0) name = name.substring(0, name.lastIndexOf('.')); // (music_x.win32.scd)
            if (path.startsWith("sound/pack/8000/") && name.startsWith("music_") && path.endsWith(".scd") && !KEPT.contains(name)) tracks.add(path);
        }
        // (by name, not by folder: both regions get the same order)
        tracks.sort(Comparator.comparing(Music::base).thenComparing(Comparator.naturalOrder()));
        String[] to = tracks.toArray(new String[0]);
        Rng.of(choices.seed(), "music").shuffle(to);
        moved.append("\n== Music (track: plays instead)\n");
        for (int i = 0; i < to.length; i++) {
            if (!to[i].equals(tracks.get(i))) points.put(tracks.get(i), to[i]);
            moved.append(base(tracks.get(i))).append(": ").append(base(to[i])).append('\n');
        }
    }

    private static String base(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
