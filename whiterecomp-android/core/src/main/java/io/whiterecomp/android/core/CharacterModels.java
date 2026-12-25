// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * What belongs to HD Models+ and to Body Sculpting in the folders that Upstream's launcher finishes them into ({@code hdmodels/out} and
 * {@code sculpt/out}; its hdmodels.odin and sculpt.odin): told by the names and sizes of files and by the small marker that each character
 * has beside {@code chr/}.
 *
 * <p>The launcher also holds a marker against its own settings, which the App doesn't see. What a marker names is what was applied last.
 * Which model files that is follows from it: an earlier choice may have left a second model ({@code c001} to {@code c006}) behind, and one
 * that the marker's choice doesn't make isn't taken.
 */
public final class CharacterModels {
    private CharacterModels() {}

    public enum Kind {
        /** Nexus, mod 11: the marker names the choice, such as "Ultimate". */
        HD_MODELS("HD Models+", "hd_models"),
        /** Nexus, mod 19: the marker has a digit for each part of the body. */
        SCULPT("Body Sculpting", "sculpt");

        /** The Mod's name, and its folder's among the Mods'. */
        public final String label, folder;

        Kind(String label, String folder) {
            this.label = label;
            this.folder = folder;
        }
    }

    /** A character with what its marker is called and says. */
    private record Person(String name, String marker, String first, String second) {}

    private static final List<Person> HD = Arrays.asList(new Person("Lightning", "lightning.txt", "c201", "c001"),
            new Person("Snow", "snow.txt", "c202", null), new Person("Sazh", "sazh.txt", "c203", "c003"), new Person("Hope", "hope.txt", "c204", "c004"),
            new Person("Vanille", "vanille.txt", "c205", "c005"), new Person("Fang", "fang.txt", "c206", "c006"));
    private static final List<Person> SCULPT = Arrays.asList(new Person("Lightning", "c201.txt", "c201", "c001"),
            new Person("Vanille", "c205.txt", "c205", "c005"), new Person("Fang", "c206.txt", "c206", "c006"));
    /** The choices of HD Models+ by character (Upstream's HDM_CHARS), each with whether it makes the second model too. */
    private static final Map<String, Map<String, Boolean>> CHOICES = new LinkedHashMap<>();

    static {
        choices("Lightning", new String[] {"High Quality", "High Quality, Normal Hair"}, new String[] {"Ultimate", "Ultimate, Normal Hair",
                "Serah Farron", "Lebreau", "Rygdea", "Jihl Nabaat"});
        choices("Snow", new String[] {"High Quality", "Bandaged (Estheim Residence)", "Bare Chest", "Fang's Ragnarok", "Cid Raines", "Yaag Rosch"},
                new String[0]);
        choices("Sazh", new String[] {"High Quality", "Gadot"}, new String[] {"Ultimate"});
        choices("Hope", new String[] {"High Quality", "Deportee Robe", "Maqui"}, new String[] {"Ultimate"});
        choices("Vanille", new String[] {"High Quality", "Deportee Robe", "Nora Estheim"}, new String[] {"Ultimate"});
        choices("Fang", new String[] {"High Quality", "Amodar", "Bartholomew Estheim", "Jihl Nabaat", "Yuj"}, new String[] {"Ultimate"});
    }

    private static void choices(String name, String[] one, String[] both) {
        Map<String, Boolean> map = new LinkedHashMap<>();
        for (String choice : one) map.put(choice, false);
        for (String choice : both) map.put(choice, true);
        CHOICES.put(name, map);
    }

    private static final Pattern DIGITS_AND_HAIR = Pattern.compile("[1-9]{8}[HN]"), SEVEN = Pattern.compile("[1-9]{7}"),
            EIGHT = Pattern.compile("[1-9]{8}");

    /** The markers that a folder of this kind may hold, by their names in lower case. */
    static List<String> markers(Kind kind) {
        List<String> names = new ArrayList<>();
        for (Person person : people(kind)) names.add(person.marker);
        return names;
    }

    private static List<Person> people(Kind kind) {
        return kind == Kind.HD_MODELS ? HD : SCULPT;
    }

    /** The character of a marker's name, such as "Hope". */
    static String name(Kind kind, String marker) {
        for (Person person : people(kind)) if (person.marker.equals(marker)) return person.name;
        throw new IllegalArgumentException(marker);
    }

    /**
     * The files, by their paths below the folder that holds the marker, that the marker says were made; empty when what it says isn't one
     * of the launcher's words.
     */
    static List<String> files(Kind kind, String marker, String says) {
        Person person = people(kind).stream().filter(p -> p.marker.equals(marker)).findFirst().orElseThrow(IllegalArgumentException::new);
        String text = says.trim();
        boolean both;
        if (kind == Kind.SCULPT) {
            Pattern form = person.first.equals("c201") ? DIGITS_AND_HAIR : person.first.equals("c205") ? SEVEN : EIGHT;
            if (!form.matcher(text).matches()) return Collections.emptyList();
            both = true;
        } else {
            String choice = text.replaceAll(", weapon (hidden|shown)$", "");
            Boolean second = CHOICES.get(person.name).get(choice);
            if (second == null) return Collections.emptyList();
            both = second;
        }
        List<String> files = new ArrayList<>();
        for (String model : both ? new String[] {person.first, person.second} : new String[] {person.first}) {
            files.add(path(model, "trb"));
            files.add(path(model, "imgb"));
        }
        return files;
    }

    /** A model's file, by its path in the game's archive of the models and below the launcher's folder alike. */
    public static String path(String model, String extension) {
        return "chr/pc/" + model + "/bin/" + model + ".win32." + extension;
    }

    /** Whether a path is that of a playable character's model, whichever. */
    static boolean isModel(String path) {
        return path.matches("chr/pc/c[02]0[1-6]/bin/c[02]0[1-6]\\.win32\\.(trb|imgb)");
    }

    /**
     * Whether a .trb is as long as it says: it begins "SEDBRES " and names its own size at its 17th byte. One that was cut off on the way
     * is found out this way.
     *
     * @param head its first 20 bytes
     */
    static boolean whole(byte[] head, long size) {
        if (head.length < 20 || !new String(head, 0, 8, java.nio.charset.StandardCharsets.US_ASCII).equals("SEDBRES ")) return false;
        long says = (head[16] & 0xffL) | (head[17] & 0xffL) << 8 | (head[18] & 0xffL) << 16 | (head[19] & 0xffL) << 24;
        return says == size;
    }
}
