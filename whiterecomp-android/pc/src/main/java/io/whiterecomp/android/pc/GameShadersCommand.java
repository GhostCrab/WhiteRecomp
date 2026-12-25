// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.pc;

import io.whiterecomp.android.core.GameCombinations;
import io.whiterecomp.android.core.GameShaders;
import io.whiterecomp.android.core.ModelCombinations;
import io.whiterecomp.android.core.ShaderList;
import io.whiterecomp.android.core.ShaderNeeds;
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
 * took. It lists the combinations of the game's models and effects (core's ModelCombinations) and checks them against the lists that handhelds
 * have recorded, when it is given any. Run from whiterecomp-android/:
 *
 * <pre>./gradlew -q :pc:gameShaders --args="'GAME FOLDER' [--learn LIST...] [--check LIST...] [--out FILE]"
 * ./gradlew -q :pc:gameShaders --args="'GAME FOLDER' --keep FOLDER"</pre>
 *
 * {@code --keep} does what a device does before its first preparing (GameCombinations): makes the list there, and says what each choice of the
 * options takes of it.
 *
 * No list is needed to make the combinations. The check is against the {@code --check} lists; {@code --learn} lists can name more of the program's
 * depth-pass shaders (ModelCombinations' constructor), and without {@code --check} they are checked against. The lists are only read; {@code --out} writes the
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
        if (args.length >= 3 && args[1].equals("--keep")) {
            // (--model FILE: a Mod's model file, read with the game's)
            List<GameCombinations.Model> models = new ArrayList<>();
            for (int i = 3; i + 1 < args.length && args[i].equals("--model"); i += 2) models.add(new GameCombinations.Model(args[i + 1], Paths.get(args[i + 1])));
            keep(Paths.get(args[0]), Paths.get(args[2]), new GameCombinations.Models(models, models));
            return;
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
        start = System.nanoTime();
        ModelCombinations rule = new ModelCombinations(found, learn);
        ShaderList models = rule.list(new ModelCombinations.Options(false, false, false));
        System.out.println("models' combinations: " + models.size());
        System.out.println("with anti-aliasing: " + rule.list(new ModelCombinations.Options(true, false, false)).size());
        System.out.println("with interlaced 3D: " + rule.list(new ModelCombinations.Options(false, true, false)).size());
        System.out.println("with every fade the code allows: " + rule.list(new ModelCombinations.Options(false, false, true)).size());
        ShaderList effects = rule.effects(new ModelCombinations.Options(false, false, false));
        System.out.println("effects' likely combinations: " + effects.size() + " (" + found.effectDraws().size() + " pairs and vertex shapes); with "
                + "anti-aliasing " + rule.effects(new ModelCombinations.Options(true, false, false)).size());
        if (check.size() > 0) {
            // (a recorded one of either option counts as found when that option's list has it)
            ModelCombinations.Options either = new ModelCombinations.Options(true, true, false);
            ShaderList all = rule.list(either);
            System.out.print("models: ");
            report(rule, check, all);
            all.add(rule.effects(either));
            System.out.print("models and effects: ");
            report(rule, check, all);
        }
        System.out.printf("%.1f s%n", (System.nanoTime() - start) / 1e9);
        if (out != null) {
            models.add(effects);
            Files.write(out, models.bytes());
        }
    }

    private static void keep(Path game, Path folder, GameCombinations.Models models) throws IOException {
        GameCombinations kept = new GameCombinations(folder, game, models);
        long start = System.nanoTime();
        boolean current = kept.current();
        System.out.printf("asked whether it is current: %b, %.3f s%n", current, (System.nanoTime() - start) / 1e9);
        if (!current) {
            long[] code = new long[1];
            start = System.nanoTime();
            boolean whole = kept.make(shader -> code[0] += shader.code().length, (done, of) -> {});
            System.out.printf("made in %.1f s, with %d MB of shader code to keep%s%n", (System.nanoTime() - start) / 1e9, code[0] >> 20,
                    whole ? "" : "; a file couldn't be read");
        }
        for (String antiAliasing : new String[] {"off", "fxaa4", "msaa2", "msaa4", "msaa8"}) {
            for (boolean interlaced : new boolean[] {false, true}) {
                if (interlaced && antiAliasing.startsWith("msaa")) continue; // (not with MSAA, the option says)
                start = System.nanoTime();
                int size = ShaderNeeds.of(antiAliasing, interlaced, kept.list(ShaderNeeds.samples(antiAliasing), interlaced)).size();
                System.out.printf("anti-aliasing %s%s: %d combinations, loaded in %.2f s%n", antiAliasing, interlaced ? ", interlaced 3D" : "", size,
                        (System.nanoTime() - start) / 1e9);
            }
        }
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
