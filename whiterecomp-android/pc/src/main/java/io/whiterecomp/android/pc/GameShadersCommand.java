// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.pc;

import io.whiterecomp.android.core.GameShaders;
import io.whiterecomp.android.core.ModelCombinations;
import io.whiterecomp.android.core.ShaderList;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Reads every shader out of the owner's game files (core's GameShaders), which are only read, and says how many there are and how long it
 * took. Given lists that handhelds have recorded, it lists the combinations of the game's models (core's ModelCombinations) and checks them
 * against what was recorded. Run from whiterecomp-android/:
 *
 * <pre>./gradlew -q :pc:gameShaders --args="'GAME FOLDER' [--learn LIST...] [--check LIST...] [--out FILE]"</pre>
 *
 * The {@code --learn} lists say which of the program's shaders draw the depth passes, and the check is against the {@code --check} lists, so that
 * one handheld's can be held back; without {@code --check} it is against the learned ones. The lists are only read; {@code --out} writes the
 * combinations, which hold no code.
 */
public final class GameShadersCommand {
    private GameShadersCommand() {}

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("usage (from whiterecomp-android/): ./gradlew -q :pc:gameShaders --args=\"'GAME FOLDER' [--learn LIST...] [--check LIST...]"
                    + " [--out FILE]\"");
            System.exit(2);
        }
        ShaderList learn = new ShaderList();
        ShaderList check = new ShaderList();
        boolean checkGiven = false;
        Path out = null;
        String into = "";
        for (int i = 1; i < args.length; i++) {
            if (args[i].startsWith("--")) {
                into = args[i];
                checkGiven |= into.equals("--check");
            } else if (into.equals("--learn")) {
                learn.add(read(Paths.get(args[i])));
            } else if (into.equals("--check")) {
                check.add(read(Paths.get(args[i])));
            } else if (into.equals("--out")) {
                out = Paths.get(args[i]);
            } else {
                System.err.println("what is " + args[i] + "?");
                System.exit(2);
            }
        }
        if (!checkGiven) check = learn;

        long[] bytes = new long[1];
        long start = System.nanoTime();
        GameShaders.Found found = GameShaders.read(Paths.get(args[0]), shader -> bytes[0] += shader.code().length);
        System.out.printf("%d vertex and %d pixel shaders (%d of them in the program), %d MB of code, %d pairs from materials and %d from effects, "
                        + "%d pair and vertex shape from the models, %d unreadable, %.1f s%n",
                found.vertex().size(), found.pixel().size(), found.program().size(), bytes[0] >> 20, found.materials().size(), found.effects().size(),
                found.draws().size(), found.unreadable(), (System.nanoTime() - start) / 1e9);
        if (learn.size() == 0) return;

        start = System.nanoTime();
        ModelCombinations rule = new ModelCombinations(found, learn);
        ShaderList listed = rule.list(new ModelCombinations.Options(false, false, false));
        System.out.println("models' combinations: " + listed.size());
        System.out.println("with anti-aliasing: " + rule.list(new ModelCombinations.Options(true, false, false)).size());
        System.out.println("with interlaced 3D: " + rule.list(new ModelCombinations.Options(false, true, false)).size());
        System.out.println("with every fade the code allows: " + rule.list(new ModelCombinations.Options(false, false, true)).size());
        // (a recorded one of either option counts as found when that option's list has it)
        report(rule, check, rule.list(new ModelCombinations.Options(true, true, false)));
        System.out.printf("%.1f s%n", (System.nanoTime() - start) / 1e9);
        if (out != null) Files.write(out, listed.bytes());
    }

    private static void report(ModelCombinations rule, ShaderList check, ShaderList likely) {
        Map<ModelCombinations.Gap, Integer> gaps = new EnumMap<>(ModelCombinations.Gap.class);
        List<byte[]> records = records(check);
        int foreseen = 0;
        for (byte[] record : records) {
            ModelCombinations.Gap gap = rule.gap(ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN), likely);
            if (gap == null) foreseen++;
            else gaps.merge(gap, 1, Integer::sum);
        }
        System.out.printf("of %d recorded combinations (all options), %d are among them (%.1f %%); not among them, by why: %s%n",
                records.size(), foreseen, 100.0 * foreseen / Math.max(1, records.size()), gaps);
    }

    private static List<byte[]> records(ShaderList list) {
        byte[] file = list.bytes();
        List<byte[]> records = new ArrayList<>();
        for (int at = 12; at + 272 <= file.length; at += 272) records.add(Arrays.copyOfRange(file, at, at + 272));
        return records;
    }

    private static ShaderList read(Path file) throws IOException {
        return ShaderList.read(Files.readAllBytes(file))
                .orElseThrow(() -> new IllegalArgumentException(file + " is no shader list of this version of the Runtime"));
    }
}
