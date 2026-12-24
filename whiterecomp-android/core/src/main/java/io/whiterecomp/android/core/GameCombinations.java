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
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The complete list of combinations from the Player's own game files (ModelCombinations: the models', then the effects'), made once on the device
 * and kept in {@code list/} beside the Shader packs: without any option's variants, which follow from a record alone, so that another choice
 * of the options needs no new reading. It is made again when the game's files or a Mod's models have changed, or the App brings a newer rule.
 *
 * <p>{@code list.txt} says what it was made from and is written last: a making that is cut off leaves a list that doesn't count. Whether it
 * counts is told from the files' lists and sizes alone, without reading the archives, so that Play can ask.
 */
public final class GameCombinations {
    /** Its place in ShaderPack's folder. */
    public static final String FOLDER = "list";
    private static final String NOTE = "list.txt", MODELS = "models.bin", EFFECTS = "effects.bin";

    private final Path folder;
    private final Path game;
    private final String mods;

    /**
     * @param shaders ShaderPack's folder
     * @param game the folder "FINAL FANTASY XIII"
     * @param mods what tells apart the models that Mods bring; empty without any (none exist yet: a Mod's models aren't read over the game's)
     */
    public GameCombinations(Path shaders, Path game, String mods) {
        this.folder = shaders.resolve(FOLDER);
        this.game = game;
        this.mods = mods;
    }

    /** Whether the kept list is that of these files, these Mods and this rule. */
    public boolean current() throws IOException {
        return Files.exists(folder.resolve(NOTE)) && madeFrom(source());
    }

    private boolean madeFrom(String source) throws IOException {
        String note;
        try {
            note = new String(Files.readAllBytes(folder.resolve(NOTE)), StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return false;
        }
        return note.equals(source) && Files.isRegularFile(folder.resolve(MODELS)) && Files.isRegularFile(folder.resolve(EFFECTS));
    }

    /**
     * What changes whenever the list that a preparing goes by does: with the game's files, a Mod's models and the rule, and when the list is
     * first made of them. As cheap as {@link #current}.
     */
    public String stamp() throws IOException {
        String source = source();
        return (madeFrom(source) ? "made " : "unread ") + source.replace('\n', ' ').trim();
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
        GameShaders.Found found = GameShaders.read(game, sink::accept, progress);
        ModelCombinations rule = new ModelCombinations(found);
        ModelCombinations.Options none = new ModelCombinations.Options(false, false, false);
        keep(MODELS, rule.list(none));
        keep(EFFECTS, rule.effects(none));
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
     * the archives themselves and the program go by their sizes. Times don't count: a move of the game's files gives new ones.
     */
    private String source() throws IOException {
        Path sys = game.resolve("white_data/sys");
        String voice = Files.isRegularFile(sys.resolve("filelistu.win32.bin")) ? "u" : "c"; // (as GameShaders picks them)
        MessageDigest sum;
        try {
            sum = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e); // (every Java has it)
        }
        sum.update(("program " + Files.size(game.resolve("white_data/prog/win/bin/ffxiiiimg.exe"))).getBytes(StandardCharsets.UTF_8));
        for (String name : new String[] {"", "_scr"}) {
            sum.update(Files.readAllBytes(sys.resolve("filelist" + name + voice + ".win32.bin")));
            String data = "white_" + (name.isEmpty() ? "img" : "scr") + voice + ".win32.bin";
            sum.update((data + " " + Files.size(sys.resolve(data))).getBytes(StandardCharsets.UTF_8));
        }
        List<String> zones = new ArrayList<>();
        Path zone = game.resolve("white_data/zone");
        if (Files.isDirectory(zone)) {
            try (Stream<Path> files = Files.list(zone)) {
                for (Path file : (Iterable<Path>) files::iterator) zones.add(file.getFileName() + " " + Files.size(file));
            }
        }
        Collections.sort(zones);
        sum.update(String.join("\n", zones).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : sum.digest()) hex.append(String.format("%02x", b & 0xff));
        return "rule=" + ModelCombinations.RULE + "\nmods=" + mods + "\nfiles=" + hex + "\n";
    }
}
