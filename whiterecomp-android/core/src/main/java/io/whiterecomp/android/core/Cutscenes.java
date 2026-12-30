// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.steam.DepotFile;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * The game's cutscenes: which files they are in for each language, and what is there of each in the game's folder, looked up
 * afresh each time. What the Player wants of them is a CutsceneChoice, which the game's download keeps in its record (GameDownload);
 * what is said about both is CutscenesPage's.
 *
 * <p>A file holds one cutscene or several, one after the other. One that isn't there whole has a stand-in in its place, its first
 * 4 KB, which the Runtime passes over (docs/upstream-touchpoints.md, "Cutscene playback"), and beside it the file's index (CutsceneIndex), without
 * which it passes over the file's first cutscene alone. The smaller cutscenes lie beside them, one for each (SmallerCutscenes).
 *
 * @param there every file of {@link #ALL}, with what stands in its place
 * @param smaller those that are there, also of a file whose original still is
 */
public record Cutscenes(Map<Original, State> there, SmallerCutscenes smaller) {
    /** The languages that the game has cutscenes for: those of its voices. */
    public enum Language {
        ENGLISH("English", "_us"),
        JAPANESE("Japanese", "");

        /** Its name for the Player. */
        public final String label;
        private final String mark;

        Language(String label, String mark) {
            this.label = label;
            this.mark = mark;
        }

        public Language other() {
            return this == ENGLISH ? JAPANESE : ENGLISH;
        }

        /** The one of a cutscene's file, an original or a smaller one, by its name. */
        static Language ofFile(String fileName) {
            return fileName.toLowerCase(Locale.ROOT).contains(ENGLISH.mark + ".") ? ENGLISH : JAPANESE;
        }

        /**
         * The language that the game speaks.
         *
         * @param game the game's folder, whose own voices count; null while the game isn't there
         */
        public static Language spoken(OptionsTable.ConfigFile options, Path game) throws IOException {
            return HdTextures.gameVoice(options, game).equals("u") ? ENGLISH : JAPANESE;
        }

        /** Those that the game has voices for: both, in the edition that the App downloads. */
        public static Set<Language> of(Path game) {
            Set<Language> all = EnumSet.allOf(Language.class);
            if (game == null) return all;
            boolean english = Files.isRegularFile(game.resolve("white_data/sys/filelistu.win32.bin"));
            boolean japanese = Files.isRegularFile(game.resolve("white_data/sys/filelistc.win32.bin"));
            if (english != japanese) all.remove(english ? JAPANESE : ENGLISH);
            return all;
        }
    }

    /** One of the game's own files, whole: {@code bytes} is its size on Steam. */
    public record Original(Language language, String number, long bytes) {
        /** Its path in the game's folder. */
        public String name() {
            return FOLDER + "z" + number + language.mark + ENDING;
        }

        String fileName() {
            return name().substring(FOLDER.length());
        }

        /** For the Player, who may look for it, and for a log. */
        String label() {
            return fileName().substring(0, fileName().indexOf('.'));
        }

        public Path in(Path game) {
            return game.resolve(name());
        }
    }

    /** What stands in the place of an original. */
    public enum State {
        ORIGINAL,
        /** A stand-in, and each of its cutscenes smaller beside it. */
        SMALLER,
        STAND_IN,
        MISSING
    }

    static final String FOLDER = "white_data/movie/";
    private static final String ENDING = ".win32.wmp";
    static final int STAND_IN_BYTES = 4096;
    /** What the Runtime takes for cut down is no larger than this, and neither are the game's own placeholders. */
    private static final long CUT_DOWN_BYTES = 1 << 20;

    /** The game's files, by the numbers in their names, in the story's order. Those of the edition that the App downloads. */
    public static final List<Original> ALL = all(
            "000", 273_178_156L, 274_559_296L, "002", 1_131_042_704L, 1_130_614_344L, "003", 1_521_563_440L, 1_523_198_548L,
            "004", 1_835_149_684L, 1_834_537_004L, "006", 1_378_999_284L, 1_380_486_100L, "008", 2_908_082_948L, 2_908_678_868L,
            "010", 604_546_856L, 605_566_084L, "015", 578_675_356L, 579_112_592L, "016", 1_742_424_740L, 1_742_078_908L,
            "017", 1_551_130_516L, 1_553_810_204L, "018", 803_021_784L, 803_039_868L, "019", 2_954_278_920L, 2_958_717_288L,
            "020", 45_844_572L, 45_829_420L, "021", 753_480_660L, 753_514_864L, "022", 149_432_204L, 149_418_284L,
            "024", 554_335_780L, 554_422_532L, "027", 589_399_996L, 589_428_772L, "029", 1_978_385_980L, 1_979_987_936L);

    private static List<Original> all(Object... table) {
        List<Original> all = new ArrayList<>();
        for (int i = 0; i < table.length; i += 3) {
            all.add(new Original(Language.ENGLISH, (String) table[i], (Long) table[i + 1]));
            all.add(new Original(Language.JAPANESE, (String) table[i], (Long) table[i + 2]));
        }
        return Collections.unmodifiableList(all);
    }

    /** What is there in the game's folder; null while there is no such folder. */
    public static Cutscenes look(Path game) {
        Map<Original, State> there = new LinkedHashMap<>();
        SmallerCutscenes smaller = SmallerCutscenes.look(game);
        for (Original file : ALL) {
            State state = game == null ? State.MISSING : state(file.in(game));
            there.put(file, state == State.STAND_IN && smaller.hasAll(file) ? State.SMALLER : state);
        }
        return new Cutscenes(Collections.unmodifiableMap(there), smaller);
    }

    /** Whether that original is there, whole. */
    static boolean isThere(Path game, Original file) {
        return state(file.in(game)) == State.ORIGINAL;
    }

    /** By the file alone. */
    private static State state(Path file) {
        long size = file.toFile().length(); // (0 too when there is none)
        return size > CUT_DOWN_BYTES ? State.ORIGINAL : size == STAND_IN_BYTES ? State.STAND_IN : State.MISSING;
    }

    // ---- how much of a language is there

    private List<Original> of(Language language, boolean whole) {
        return there.entrySet().stream().filter(e -> e.getKey().language() == language && (e.getValue() == State.ORIGINAL) == whole)
                .map(Map.Entry::getKey).collect(Collectors.toList());
    }

    /** All of its originals. */
    public boolean complete(Language language) {
        return of(language, false).isEmpty();
    }

    /** Whether every cutscene of it plays, from its original or smaller. */
    public boolean plays(Language language) {
        return of(language, false).stream().allMatch(file -> there.get(file) == State.SMALLER);
    }

    /** Whether there is any smaller one. */
    public boolean anySmaller() {
        return Arrays.stream(Language.values()).anyMatch(this::anySmaller);
    }

    /** Whether there is any smaller one of that language. */
    public boolean anySmaller(Language language) {
        return bytesSmaller(language) > 0;
    }

    /** The languages of which there is anything that takes space: an original, or a smaller one. */
    Set<Language> languages() {
        Set<Language> all = present();
        for (Language language : Language.values()) if (anySmaller(language)) all.add(language);
        return all;
    }

    /**
     * The cutscenes of a language, of which a file has one or several.
     *
     * @param smaller there, also beside an original that is still there
     * @param original only in their original
     * @param missing neither: the game goes on without them
     */
    public record Count(int smaller, int original, int missing) {
        public int all() {
            return smaller + original + missing;
        }
    }

    public Count count(Language language) {
        return count(l -> l == language);
    }

    /** Of these languages together. */
    Count count(Predicate<Language> languages) {
        int made = 0;
        int original = 0;
        int missing = 0;
        for (Map.Entry<Original, State> file : there.entrySet()) {
            if (!languages.test(file.getKey().language())) continue;
            for (SmallerCutscenes.Cutscene cutscene : SmallerCutscenes.of(file.getKey())) {
                if (smaller.has(cutscene)) made++;
                else if (file.getValue() == State.ORIGINAL) original++;
                else missing++;
            }
        }
        return new Count(made, original, missing);
    }

    /** For the shared log: how many there are of each kind, and no more. */
    public String sentence() {
        return Arrays.stream(Language.values()).map(language -> {
            Count n = count(language);
            return language.label + ": " + n.smaller() + " smaller, " + n.original() + " original, " + n.missing() + " missing.";
        }).collect(Collectors.joining(" "));
    }

    /** How large its smaller ones are that are there. */
    public long bytesSmaller(Language language) {
        return there.keySet().stream().filter(file -> file.language() == language).mapToLong(smaller::bytes).sum();
    }

    /** The files to be made smaller of which there is neither the original nor every smaller one in the quality chosen: their originals have to come from Steam. */
    List<Original> toDownload(CutsceneChoice choice) {
        return there.entrySet().stream().filter(e -> choice.smaller(e.getKey().language()) != null && e.getValue() != State.ORIGINAL && !smaller.hasAll(e.getKey(), choice.smaller(e.getKey().language())))
                .map(Map.Entry::getKey).collect(Collectors.toList());
    }

    /** The languages of which there is at least one original. */
    public Set<Language> present() {
        Set<Language> present = EnumSet.allOf(Language.class);
        present.removeIf(language -> of(language, true).isEmpty());
        return present;
    }

    /** How large its originals are that are there: the space that they give back. */
    public long bytesThere(Language language) {
        return bytes(of(language, true));
    }

    /** How large its originals are that aren't. */
    public long bytesMissing(Language language) {
        return bytes(of(language, false));
    }

    /** All originals of a language together. */
    public static long bytes(Language language) {
        return bytes(ALL.stream().filter(file -> file.language() == language).collect(Collectors.toList()));
    }

    private static long bytes(List<Original> files) {
        return files.stream().mapToLong(Original::bytes).sum();
    }

    /**
     * What a folder with the game amounts to that the App has no record of: the languages with an original and no stand-in. One that was put
     * there by hand can lack files without a word, and a repair gets those.
     */
    CutsceneChoice asChoice() {
        Set<Language> whole = present();
        whole.removeIf(language -> there.entrySet().stream().anyMatch(e -> e.getKey().language() == language && e.getValue() == State.STAND_IN));
        CutsceneChoice choice = new CutsceneChoice(whole);
        for (Language language : Language.values()) if (anySmaller(language)) choice = choice.made(language, smaller.level(language));
        return choice;
    }

    // ---- Steam's files

    /** Whether that is an original of a cutscene. The game's own placeholders, 16 bytes each, aren't. */
    static boolean is(DepotFile file) {
        String name = file.name().toLowerCase(Locale.ROOT);
        return name.startsWith(FOLDER) && name.endsWith(".wmp") && file.size() > CUT_DOWN_BYTES;
    }

    /** The language of a file that {@link #is} one. */
    static Language language(DepotFile file) {
        return Language.ofFile(file.name());
    }

    /** The file of {@link #ALL} with that name; empty for one that the App doesn't know. */
    static Optional<Original> named(DepotFile file) {
        return ALL.stream().filter(original -> original.name().equalsIgnoreCase(file.name())).findFirst();
    }

    // ---- an original goes

    /**
     * Writes the file's index, and then puts its own first 4 KB in the original's place, in one step: whatever ends it, the one or the other is
     * there, and no stand-in without its index. A part of a download goes too. Not while a game runs, which may have the file open.
     *
     * @return whether the stand-in is there now. An original that doesn't begin as one does stays as it is: it, and one that is missing, need
     *     Steam for their stand-in
     */
    static boolean putStandIn(Path game, Original file) throws IOException {
        Path original = file.in(game);
        if (state(original) != State.MISSING) CutsceneIndex.put(game, file);
        Path part = DepotPlan.part(original);
        if (state(original) == State.ORIGINAL) {
            byte[] head = new byte[STAND_IN_BYTES]; // (the original is larger than that)
            try (DataInputStream in = new DataInputStream(Files.newInputStream(original))) {
                in.readFully(head);
            }
            if (!begins(head)) return false;
            Folders.before.run();
            try (FileChannel out = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                for (ByteBuffer bytes = ByteBuffer.wrap(head); bytes.hasRemaining(); ) out.write(bytes);
                out.force(true); // (on the storage itself, before the original is gone)
            }
            Folders.move(part, original);
        } else {
            Folders.deleteFile(part);
        }
        return state(original) == State.STAND_IN;
    }

    /** The container's mark, and that of the first cutscene in it (launcher_src/movies.odin, wmp_streams). */
    private static boolean begins(byte[] head) {
        return head[0] == 'W' && head[1] == 'M' && head[2] == 'P' && head[16] == 'K' && head[17] == 'B' && head[18] == '2';
    }
}
