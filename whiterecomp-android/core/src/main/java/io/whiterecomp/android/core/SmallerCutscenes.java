// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.CutsceneIndex.Scene;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.files.Sha1;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The smaller cutscenes in the game's folder: an MP4 for each, beside the originals, under the name that the Runtime looks for
 * (docs/upstream-touchpoints.md, "Cutscenes from MP4s"), and one record of those that were checked, with their size and SHA-256. Only what the
 * record names, and is there with that size, counts. The record lies in the same folder, so that whatever takes the game along takes it too.
 *
 * <p>Whoever has one made or received uses the two halves: {@link #check} reads it, which takes a while, and {@link #put} gives it its name and
 * notes it, which is over in a moment. Until then it lies beside its place as {@link Cutscene#made}, which nothing takes for a cutscene.
 */
public final class SmallerCutscenes {
    /** The only language that they are there for. */
    static final Language LANGUAGE = Language.ENGLISH;
    static final String RECORD = Cutscenes.FOLDER + "smaller-cutscenes.txt";
    /** The converter's own ending for one that it writes (game-hooks/smaller.c). */
    private static final String MAKING = ".making";
    /** How far a length may be off: a piece of sound is 0.02 s, and some encoders begin or end with one more. */
    private static final double SECONDS_OFF = 0.1;

    /** @param number from 1, of the {@code of} in its file */
    public record Cutscene(Original file, Scene scene, int number, int of) {
        /** The MP4's name. */
        public String name() {
            String file = file().fileName();
            return file.substring(0, file.length() - ".wmp".length()) + (number == 1 ? "" : "_" + scene.place()) + ".mp4";
        }

        /** For the Player, who may look for it, and for a log. */
        public String label() {
            return file.label() + (of == 1 ? "" : ", cutscene " + number + " of " + of);
        }

        Path in(Path game) {
            return file.in(game).resolveSibling(name());
        }

        /** Where it lies once it is whole and isn't checked yet. Its quality is in the name: another one may be wanted by the time it is found. */
        Path made(Path game, SmallerLevel level) {
            return file.in(game).resolveSibling(name() + "." + level.word() + ".new");
        }

        /** Where the converter writes it before that. */
        private Path making(Path game, SmallerLevel level) {
            return file.in(game).resolveSibling(made(game, level).getFileName() + MAKING);
        }
    }

    /** One that was read and found whole, as the record has it. */
    record Checked(String name, long bytes, String sha256, String level) {
        private String line() {
            return name + " " + bytes + " " + sha256 + " " + level + "\n";
        }

        private boolean inAnother(SmallerLevel wanted) {
            return !level.equals(wanted.word()) && SmallerLevel.of(level).word().equals(level);
        }
    }

    private final Path game;
    private final Map<String, Checked> noted;
    /** Those of them that lay in their place, in the size that was noted, when it was looked. */
    private final Map<String, Checked> there = new HashMap<>();

    private SmallerCutscenes(Path game, Map<String, Checked> noted) {
        this.game = game;
        this.noted = noted;
        for (Original file : noted.isEmpty() ? Collections.<Original>emptyList() : Cutscenes.ALL) {
            for (Cutscene cutscene : file.language() == LANGUAGE ? of(file) : Collections.<Cutscene>emptyList()) {
                Checked found = noted.get(cutscene.name());
                if (found != null && cutscene.in(game).toFile().length() == found.bytes()) there.put(cutscene.name(), found);
            }
        }
    }

    /** What is there now, which this then stands for: no file is looked at again. Null for no game. A record that can't be read says nothing. */
    static SmallerCutscenes look(Path game) {
        try {
            return new SmallerCutscenes(game, game == null ? Collections.emptyMap() : read(game));
        } catch (IOException e) {
            return new SmallerCutscenes(game, Collections.emptyMap());
        }
    }

    /** The cutscenes of a file, in its order. */
    public static List<Cutscene> of(Original file) {
        List<Scene> scenes = CutsceneIndex.scenes(file);
        List<Cutscene> all = new ArrayList<>();
        for (int i = 0; i < scenes.size(); i++) all.add(new Cutscene(file, scenes.get(i), i + 1, scenes.size()));
        return all;
    }

    /** Whether it is there, checked and noted. */
    boolean has(Cutscene cutscene) {
        return there.containsKey(cutscene.name());
    }

    /** The same cutscenes, each as large and in the same quality. */
    @Override
    public boolean equals(Object other) {
        return other instanceof SmallerCutscenes && there.equals(((SmallerCutscenes) other).there);
    }

    @Override
    public int hashCode() {
        return there.hashCode();
    }

    /** The same in the quality that is wanted. One that the App didn't make has none that it knows, and is as good as any. */
    boolean has(Cutscene cutscene, SmallerLevel level) {
        return has(cutscene) && !noted.get(cutscene.name()).inAnother(level);
    }

    /** Whether all of the file's are. */
    boolean hasAll(Original file) {
        return file.language() == LANGUAGE && of(file).stream().allMatch(this::has);
    }

    boolean hasAll(Original file, SmallerLevel level) {
        return file.language() == LANGUAGE && of(file).stream().allMatch(cutscene -> has(cutscene, level));
    }

    /** How large those of the file are together. */
    long bytes(Original file) {
        return of(file).stream().mapToLong(this::bytes).sum();
    }

    /** How large it is; 0 when it isn't there. */
    long bytes(Cutscene cutscene) {
        return has(cutscene) ? noted.get(cutscene.name()).bytes() : 0;
    }

    /** The quality of any of them, by the record. */
    SmallerLevel level() {
        return SmallerLevel.of(noted.values().stream().map(Checked::level).filter(word -> !word.equals(FOUND)).findFirst().orElse(""));
    }

    // ---- one more

    /** In place of a quality, for one that the App didn't make. */
    static final String FOUND = "found";

    /**
     * Reads an MP4 whole and compares it with the original it stands for: as many pictures of the size that the Runtime plays, as long, and with
     * sound of the same length.
     *
     * @param level its quality's word, or {@link #FOUND}
     * @param read told of the bytes read; may throw to end it
     * @throws Mp4.Bad when it isn't what it should be
     */
    static Checked check(Cutscene cutscene, Path mp4, String level, Sha1.Read read) throws IOException {
        compare(cutscene, mp4); // (first: that is over in a moment)
        return new Checked(cutscene.name(), Files.size(mp4), sha256(mp4, read), level);
    }

    /** The same for one whose SHA-256 was taken as it was written. */
    static Checked check(Cutscene cutscene, Path mp4, String level, String sha256) throws IOException {
        compare(cutscene, mp4);
        return new Checked(cutscene.name(), Files.size(mp4), sha256, level);
    }

    private static void compare(Cutscene cutscene, Path mp4) throws IOException {
        Mp4 is = Mp4.read(mp4);
        double seconds = SmallerLevel.seconds(cutscene.scene().frames());
        if (is.frames() != cutscene.scene().frames()) throw new Mp4.Bad("it has " + is.frames() + " pictures of " + cutscene.scene().frames());
        if (is.width() != 1280 || is.height() != 720) throw new Mp4.Bad("its pictures are " + is.width() + "x" + is.height());
        if (Math.abs(is.seconds() - seconds) > SECONDS_OFF) throw new Mp4.Bad("it plays at another speed");
        if (Math.abs(is.soundSeconds() - seconds) > SECONDS_OFF) throw new Mp4.Bad("its sound has another length");
    }

    private static String sha256(Path file, Sha1.Read read) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java and Android runtime has SHA-256", e);
        }
        byte[] buffer = new byte[1 << 20];
        try (java.io.InputStream in = Files.newInputStream(file)) {
            for (int n; (n = in.read(buffer)) > 0; ) {
                digest.update(buffer, 0, n);
                read.bytes(n);
            }
        }
        return Sha1.hex(digest.digest());
    }

    /**
     * Notes one that was checked, and then gives it its name, each in one step: cut off between the two, it still lies where it was made and is
     * checked once more. So one with a name and no note was put there by somebody else. Its original stays: that goes with
     * {@link Cutscenes#putStandIn} once all of its file are there. Not while a game runs.
     *
     * @param mp4 where it lies now
     */
    static void put(Path game, Cutscene cutscene, Path mp4, Checked checked) throws IOException {
        synchronized (SmallerCutscenes.class) {
            Map<String, Checked> all = read(game);
            all.put(checked.name(), checked);
            write(game, all);
        }
        if (!mp4.equals(cutscene.in(game))) Folders.move(mp4, cutscene.in(game));
    }

    /** What a converter that was ended may have left of it. */
    static void deleteHalfMade(Path game, Cutscene cutscene) throws IOException {
        for (SmallerLevel level : SmallerLevel.values()) {
            deleteIfThere(cutscene.making(game, level)); // (first: one that is renamed meanwhile has the other name)
            deleteIfThere(cutscene.made(game, level));
        }
    }

    // ---- and taken away

    /**
     * All smaller ones of a file go, and what is known of them: they aren't wanted any more, or its original is there again. The note goes last,
     * so that whatever ends it the rest is found again. The file's index stays, for its stand-in (CutsceneIndex), and so does an MP4 that the
     * record doesn't have: that is somebody else's. Not while a game runs.
     */
    static void delete(Path game, Original file) throws IOException {
        List<Cutscene> all = of(file);
        for (Cutscene cutscene : all) deleteHalfMade(game, cutscene);
        forget(game, all);
    }

    /** One that is damaged or gone, by {@link #damaged}: it isn't there any more, and can be made again. */
    static void forget(Path game, Cutscene cutscene) throws IOException {
        forget(game, Collections.singletonList(cutscene));
    }

    private static void forget(Path game, List<Cutscene> cutscenes) throws IOException {
        synchronized (SmallerCutscenes.class) {
            Map<String, Checked> all = read(game);
            boolean any = false;
            for (Cutscene cutscene : cutscenes) {
                if (!all.containsKey(cutscene.name())) continue;
                deleteIfThere(cutscene.in(game));
                all.remove(cutscene.name());
                any = true;
            }
            if (!any) return;
            if (all.isEmpty()) Folders.deleteFile(game.resolve(RECORD));
            else write(game, all);
        }
    }

    private static void deleteIfThere(Path file) throws IOException {
        if (Files.exists(file)) Folders.deleteFile(file);
    }

    // ---- looked at again, by a repair

    /** Those that the record has, or that lie in their place without a note. */
    List<Cutscene> toCheck() {
        List<Cutscene> all = new ArrayList<>();
        for (Original file : Cutscenes.ALL) {
            for (Cutscene cutscene : of(file)) if (noted.containsKey(cutscene.name()) || Files.isRegularFile(cutscene.in(game))) all.add(cutscene);
        }
        return all;
    }

    boolean isNoted(Cutscene cutscene) {
        return noted.containsKey(cutscene.name());
    }

    /** Whether one that is noted isn't there any more as it was when it was checked: gone, of another size, or with another content. */
    boolean damaged(Cutscene cutscene, Sha1.Read read) throws IOException {
        return cutscene.in(game).toFile().length() != noted.get(cutscene.name()).bytes() || !sha256(cutscene.in(game), read).equals(noted.get(cutscene.name()).sha256());
    }

    // ---- the record: a line for each, "name bytes sha256 quality"

    private static Map<String, Checked> read(Path game) throws IOException {
        Map<String, Checked> all = new LinkedHashMap<>();
        String text;
        try {
            text = new String(Files.readAllBytes(game.resolve(RECORD)), StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return all;
        }
        for (String line : text.split("\n")) {
            String[] words = line.trim().split(" ");
            if (words.length != 4 || !words[1].matches("[1-9][0-9]{0,17}") || !words[2].matches("[0-9a-f]{64}")) continue;
            all.put(words[0], new Checked(words[0], Long.parseLong(words[1]), words[2], words[3]));
        }
        return all;
    }

    private static void write(Path game, Map<String, Checked> all) throws IOException {
        StringBuilder text = new StringBuilder();
        for (Checked one : all.values()) text.append(one.line());
        Path record = game.resolve(RECORD);
        Path part = DepotPlan.part(record);
        Folders.before.run();
        try (FileChannel out = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            for (ByteBuffer bytes = ByteBuffer.wrap(text.toString().getBytes(StandardCharsets.UTF_8)); bytes.hasRemaining(); ) out.write(bytes);
            out.force(true);
        }
        Folders.move(part, record);
    }
}
