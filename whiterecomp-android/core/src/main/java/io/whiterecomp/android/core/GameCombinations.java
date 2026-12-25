// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The complete list of combinations from the Player's own game files (ModelCombinations: the models', then the effects'), made once on the device
 * and kept in {@code list/} beside the Shader packs: without any option's variants, which follow from a record alone, so that another choice
 * of the options needs no new reading. It is made again when the game's files have changed, when a Mod brings models that it wasn't made
 * with, or the App brings a newer rule. A list made with more Mods than are on now serves as it is: it covers what they cover.
 *
 * <p>{@code list.txt} says what it was made from and is written last: a making that is cut off leaves a list that doesn't count. Whether it
 * counts is told from the files' lists and sizes alone, without reading the archives, so that Play can ask. The sum of those is kept in
 * {@code seen.txt} with each file's size and time, and no file is read again while they are as they were.
 */
public final class GameCombinations {
    /** Its place in ShaderPack's folder. */
    public static final String FOLDER = "list";
    private static final String SEEN = "seen.txt";
    private static final String NOTE = "list.txt", MODELS = "models.bin", EFFECTS = "effects.bin";

    private final Path folder;
    private final Path game;
    private final Models mods;

    /** A model file of a Mod's, with what tells its content apart. */
    public record Model(String id, Path file) {}

    /** @param on of the Mods that are on; {@code installed} of all that are there, on or off */
    public record Models(List<Model> on, List<Model> installed) {
        public static final Models NONE = new Models(Collections.emptyList(), Collections.emptyList());

        private static String ids(List<Model> models) {
            return models.stream().map(Model::id).distinct().sorted().collect(Collectors.joining(","));
        }

        /** The files of the installed ones, for the reading of a shader's code. */
        public List<Path> files() {
            return installed.stream().map(Model::file).collect(Collectors.toList());
        }
    }

    /**
     * @param shaders ShaderPack's folder
     * @param game the folder "FINAL FANTASY XIII"
     * @param mods the models that Mods bring
     */
    public GameCombinations(Path shaders, Path game, Models mods) {
        this.folder = shaders.resolve(FOLDER);
        this.game = game;
        this.mods = mods;
    }

    /** Whether the kept list is that of these files and this rule, with the models of every Mod that is on. */
    public boolean current() throws IOException {
        return Files.exists(folder.resolve(NOTE)) && kept(source()) != null;
    }

    /** The note of the kept list, when that list serves for {@code source}; null when it doesn't. */
    private String kept(String source) throws IOException {
        String note;
        try {
            note = new String(Files.readAllBytes(folder.resolve(NOTE)), StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return null;
        }
        if (!Files.isRegularFile(folder.resolve(MODELS)) || !Files.isRegularFile(folder.resolve(EFFECTS))) return null;
        String[] made = note.split("\n"), wanted = source.split("\n");
        if (made.length != 3 || !made[0].equals(wanted[0]) || !made[2].equals(wanted[2])) return null;
        return Arrays.asList(made[1].substring("mods=".length()).split(",")).containsAll(mods.on.isEmpty() ? Collections.emptyList()
                : Arrays.asList(wanted[1].substring("mods=".length()).split(","))) ? note : null;
    }

    /** What changes whenever the game's files do, a Mod's models are added or taken away, or the rule that makes their list. */
    public String files() throws IOException {
        String source = source(), note = kept(source);
        String has = mods.installed.isEmpty() ? "" : " has=" + Models.ids(mods.installed);
        return (note == null ? source : note).replace('\n', ' ').trim() + has;
    }

    /**
     * What changes whenever the list that a preparing goes by does: with the game's files, a Mod's models and the rule, and when the list is
     * first made of them. As cheap as {@link #current}.
     */
    public String stamp() throws IOException {
        String source = source(), note = kept(source);
        return (note == null ? "unread " + source : "made " + note).replace('\n', ' ').trim();
    }

    /**
     * Reads the game's files and keeps their list. What the sink or the progress throws ends it, with nothing kept.
     *
     * @param sink gets every shader of the game once, as it is read, so that its code needn't be read a second time
     * @return false when a file of the game's couldn't be read: the list is kept, and isn't {@link #current}
     */
    public boolean make(Consumer<GameShaders.Shader> sink, GameShaders.Progress progress) throws IOException {
        String source = source(); // (of the files as they are when the reading begins)
        Files.createDirectories(folder);
        Files.deleteIfExists(folder.resolve(NOTE));
        GameShaders.Found found = GameShaders.read(game, sink::accept, progress,
                mods.on.stream().map(Model::file).collect(Collectors.toList()));
        // (putting the list together takes a while too: the progress is asked in between, which can end it)
        Runnable goingOn = () -> progress.entries(1, 1);
        goingOn.run();
        ModelCombinations rule = new ModelCombinations(found);
        ModelCombinations.Options none = new ModelCombinations.Options(false, false, false);
        keep(MODELS, rule.list(none));
        goingOn.run();
        keep(EFFECTS, rule.effects(none));
        goingOn.run();
        if (found.unreadable() > 0) return false;
        try (FileOutputStream out = new FileOutputStream(folder.resolve(NOTE + ".new").toFile())) {
            out.write(source.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        Files.move(folder.resolve(NOTE + ".new"), folder.resolve(NOTE), StandardCopyOption.ATOMIC_MOVE);
        return true;
    }

    /**
     * The kept list with the variants that the options need, the models' before the effects'; empty when there is none. A list of files that
     * have changed since serves until the next making.
     *
     * @param samples of MSAA; 1 for none
     */
    public ShaderList list(int samples, boolean interlaced) throws IOException {
        ShaderList all = new ShaderList();
        read(MODELS, record -> ModelCombinations.variants(record, samples, interlaced, true, all::add));
        read(EFFECTS, record -> ModelCombinations.variants(record, samples, interlaced, false, all::add));
        return all;
    }

    private void read(String name, Consumer<ByteBuffer> each) throws IOException {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(folder.resolve(name)), 1 << 16)) {
            ShaderList.each(in, each);
        } catch (NoSuchFileException e) {
            // (not made yet)
        }
    }

    private void keep(String name, ShaderList list) throws IOException {
        Path whole = folder.resolve(name + ".new");
        try (FileOutputStream file = new FileOutputStream(whole.toFile()); OutputStream out = new BufferedOutputStream(file, 1 << 16)) {
            list.write(out);
            out.flush();
            file.getFD().sync();
        }
        Files.move(whole, folder.resolve(name), StandardCopyOption.ATOMIC_MOVE);
    }

    /**
     * What a list is made from. The archives' own lists name every entry with its place and sizes, so their sum tells a changed file apart;
     * the archives themselves and the program go by their sizes. Times don't count: a move of the game's files gives new ones, and only has the
     * sum made again, which comes out the same.
     */
    private String source() throws IOException {
        Path sys = game.resolve("white_data/sys");
        String voice = GameShaders.voice(sys);
        Path program = game.resolve(GameShaders.PROGRAM);
        List<Path> lists = new ArrayList<>(), data = new ArrayList<>();
        for (String name : new String[] {"", "_scr"}) {
            lists.add(sys.resolve("filelist" + name + voice + ".win32.bin"));
            data.add(sys.resolve("white_" + (name.isEmpty() ? "img" : "scr") + voice + ".win32.bin"));
        }
        List<String> zones = new ArrayList<>();
        Path zone = game.resolve("white_data/zone");
        if (Files.isDirectory(zone)) {
            try (Stream<Path> files = Files.list(zone)) {
                for (Path file : (Iterable<Path>) files::iterator) zones.add(file.getFileName() + " " + Files.size(file));
            }
        }
        Collections.sort(zones);

        StringBuilder looks = new StringBuilder("program " + Files.size(program));
        for (Path list : lists) looks.append(' ').append(Files.size(list)).append('@').append(Files.getLastModifiedTime(list).toMillis());
        for (Path file : data) looks.append(' ').append(Files.size(file));
        looks.append(' ').append(sum(String.join("\n", zones).getBytes(StandardCharsets.UTF_8)));
        String files = seen(looks.toString());
        if (files == null) {
            MessageDigest sum = digest();
            sum.update(("program " + Files.size(program)).getBytes(StandardCharsets.UTF_8));
            for (int i = 0; i < lists.size(); i++) {
                sum.update(Files.readAllBytes(lists.get(i)));
                sum.update((data.get(i).getFileName() + " " + Files.size(data.get(i))).getBytes(StandardCharsets.UTF_8));
            }
            sum.update(String.join("\n", zones).getBytes(StandardCharsets.UTF_8));
            files = hex(sum.digest());
            see(looks.toString(), files);
        }
        return "rule=" + ModelCombinations.RULE + "\nmods=" + Models.ids(mods.on) + "\nfiles=" + files + "\n";
    }

    /** The sum that went with those sizes and times; null when they are others. */
    private String seen(String looks) throws IOException {
        try {
            List<String> lines = Files.readAllLines(folder.resolve(SEEN), StandardCharsets.UTF_8);
            return lines.size() == 2 && lines.get(0).equals(looks) ? lines.get(1) : null;
        } catch (NoSuchFileException e) {
            return null;
        }
    }

    private void see(String looks, String files) throws IOException {
        synchronized (GameCombinations.class) {
            Files.createDirectories(folder);
            Path whole = folder.resolve(SEEN + ".new");
            Files.write(whole, (looks + "\n" + files + "\n").getBytes(StandardCharsets.UTF_8));
            Files.move(whole, folder.resolve(SEEN), StandardCopyOption.ATOMIC_MOVE);
        }
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e); // (every Java has it)
        }
    }

    private static String sum(byte[] bytes) {
        return hex(digest().digest(bytes));
    }

    private static String hex(byte[] bytes) {
        StringBuilder hex = new StringBuilder();
        for (byte b : bytes) hex.append(String.format("%02x", b & 0xff));
        return hex.toString();
    }
}
