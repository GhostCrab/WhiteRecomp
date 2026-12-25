// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.pc;

import io.whiterecomp.android.core.ModFolders;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.ModSource;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.Translations;
import io.whiterecomp.android.core.mods.ModFiles;
import io.whiterecomp.android.core.mods.SetComparison;
import io.whiterecomp.android.core.mods.rando.RandoChoices;
import io.whiterecomp.android.core.mods.rando.RandoPresets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;

/**
 * The App's changed set of the game's data, made on the PC and held against Upstream's launcher's for the same game and
 * choices. The game's files are only read, and both sets stay on the PC. {@code ./gradlew :pc:modFiles --args="..."}:
 *
 * <pre>
 *   make OUT --game "DIR/FINAL FANTASY XIII" --airship     the set for those choices, in OUT/changed-data
 *   make OUT --game DIR --randomizer 0000ABCD stats=1,cp=2  with the Randomizer's seed and parts, or light, standard, chaos
 *   make OUT --game DIR --translation PACK                  with a translation pack, a ZIP or a folder, added into OUT/Mods
 *   compare OURS THEIRS --game "DIR/FINAL FANTASY XIII"    both sets' folders; fails when anything differs
 * </pre>
 */
public final class ModFilesCommand {
    private ModFilesCommand() {}

    public static void main(String[] args) throws IOException {
        System.exit(run(args));
    }

    static int run(String[] args) throws IOException {
        Path game = null;
        boolean airship = false;
        String randomizer = null;
        Path pack = null;
        int paths = 0;
        Path[] given = new Path[2];
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("--game") && i + 1 < args.length) game = Paths.get(args[++i]);
            else if (args[i].equals("--airship")) airship = true;
            else if (args[i].equals("--randomizer") && i + 2 < args.length) randomizer = "1 " + args[++i] + " " + args[++i];
            else if (args[i].equals("--translation") && i + 1 < args.length) pack = Paths.get(args[++i]);
            else if (paths < 2) given[paths++] = Paths.get(args[i]);
            else return usage();
        }
        if (game == null || args.length == 0) return usage();
        if (args[0].equals("make") && paths == 1) return make(given[0], game, airship, randomizer, pack);
        if (args[0].equals("compare") && paths == 2) return compare(given[0], given[1], game);
        return usage();
    }

    private static int usage() {
        System.err.println("make OUT --game DIR [--airship] [--randomizer SEED key=mode,...] [--translation PACK]  |  compare OURS THEIRS --game DIR");
        return 2;
    }

    private static int make(Path out, Path game, boolean airship, String randomizer, Path pack) throws IOException {
        Choices choices = new Choices((airship ? "XRC_AIRSHIP=1\n" : ""));
        ModFolders folders = new ModFolders(Collections.singletonList(out.resolve("Mods")));
        Record record = new Record();
        if (randomizer != null) record.write("randomizer=" + expanded(randomizer) + "\n");
        if (pack != null) add(pack, folders, record, choices);
        ModFiles files = new ModFiles(out, ModFiles.in(game), ModFiles.sources(choices, record, new Translations(folders, record)), folder -> folder.toFile().getUsableSpace());
        long began = System.nanoTime();
        files.make(Collections.emptySet(), (done, total) -> {});
        System.out.println((Files.exists(files.set().resolve(ModFiles.MANIFEST)) ? "made " : "nothing to change: ") + files.set()
                + " in " + (System.nanoTime() - began) / 1_000_000 + " ms");
        return 0;
    }

    /** "1 SEED standard" as that ready-made choice's parts; another line as it is. */
    private static String expanded(String line) {
        String[] words = line.split(" ");
        for (String preset : RandoPresets.NAMES) {
            if (words.length == 3 && words[2].equalsIgnoreCase(preset)) {
                return RandoPresets.apply(RandoChoices.parse(words[0] + " " + words[1]), preset).text();
            }
        }
        return line;
    }

    private static int compare(Path ours, Path theirs, Path game) throws IOException {
        SetComparison.Report report = SetComparison.of(ours, theirs, game);
        report.lines().forEach(System.out::println);
        report.differences().forEach(d -> System.out.println("DIFFERS: " + d));
        System.out.println(report.differences().isEmpty() ? "the same" : report.differences().size() + " differences");
        return report.differences().isEmpty() ? 0 : 1;
    }

    /** The pack as the App adds one, and chosen. */
    private static void add(Path pack, ModFolders folders, Mods.Store record, Choices choices) throws IOException {
        ModImport imports = new ModImport(folders, new ModImport.Device() {
            @Override
            public String busy() {
                return null;
            }

            @Override
            public long freeBytes(Path folder) {
                return -1;
            }

            @Override
            public boolean stopped() {
                return false;
            }

            @Override
            public boolean batteryLow() {
                return false;
            }

            @Override
            public void pause() {}
        });
        try (ModSource source = Files.isDirectory(pack) ? ModSource.folder(pack) : ModSource.file(Files.newByteChannel(pack))) {
            ModImport.Found found = imports.look(source);
            imports.add(source, found, (done, of) -> {});
            String more = Mods.of(choices, folders, record, change -> "").added(found);
            if (!more.isEmpty()) System.out.println(more);
        }
    }

    /** The Mods' record, kept for this run. */
    private static final class Record implements Mods.Store {
        private String text = "";

        @Override
        public String read() {
            return text;
        }

        @Override
        public void write(String now) {
            text = now;
        }
    }

    /** ff13.cfg as the choices given on the command line. */
    private static final class Choices implements OptionsTable.ConfigFile {
        private final String text;

        Choices(String text) {
            this.text = text;
        }

        @Override
        public String read() {
            return text;
        }

        @Override
        public void write(String now) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean gameRuns() {
            return false;
        }
    }
}
