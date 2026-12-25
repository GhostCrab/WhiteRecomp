// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.pc;

import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.mods.ModFiles;
import io.whiterecomp.android.core.mods.SetComparison;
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
        int paths = 0;
        Path[] given = new Path[2];
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("--game") && i + 1 < args.length) game = Paths.get(args[++i]);
            else if (args[i].equals("--airship")) airship = true;
            else if (paths < 2) given[paths++] = Paths.get(args[i]);
            else return usage();
        }
        if (game == null || args.length == 0) return usage();
        if (args[0].equals("make") && paths == 1) return make(given[0], game, airship);
        if (args[0].equals("compare") && paths == 2) return compare(given[0], given[1], game);
        return usage();
    }

    private static int usage() {
        System.err.println("make OUT --game DIR [--airship]  |  compare OURS THEIRS --game DIR");
        return 2;
    }

    private static int make(Path out, Path game, boolean airship) throws IOException {
        Choices choices = new Choices((airship ? "XRC_AIRSHIP=1\n" : ""));
        ModFiles files = new ModFiles(out, ModFiles.in(game), ModFiles.sources(choices), folder -> folder.toFile().getUsableSpace());
        long began = System.nanoTime();
        files.make(Collections.emptySet(), (done, total) -> {});
        System.out.println((Files.exists(files.set().resolve(ModFiles.MANIFEST)) ? "made " : "nothing to change: ") + files.set()
                + " in " + (System.nanoTime() - began) / 1_000_000 + " ms");
        return 0;
    }

    private static int compare(Path ours, Path theirs, Path game) throws IOException {
        SetComparison.Report report = SetComparison.of(ours, theirs, game);
        report.lines().forEach(System.out::println);
        report.differences().forEach(d -> System.out.println("DIFFERS: " + d));
        System.out.println(report.differences().isEmpty() ? "the same" : report.differences().size() + " differences");
        return report.differences().isEmpty() ? 0 : 1;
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
