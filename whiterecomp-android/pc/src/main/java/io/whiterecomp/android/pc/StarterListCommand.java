// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.pc;

import io.whiterecomp.android.core.ShaderList;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Puts what handhelds have learned into the starter list that the App brings, so that each version of the App can bring more (README.md,
 * "Shaders"). Run from whiterecomp-android/ with {@code ./gradlew -q :pc:starterList --args="LIST..."}, where each LIST is a
 * {@code vk_pipelist.bin} from a device. What is new goes behind what is there. A list of another version of the Runtime's format is refused,
 * and then nothing is written.
 */
public final class StarterListCommand {
    private static final String BROUGHT = "app/src/main/assets/" + ShaderList.STARTER;

    private StarterListCommand() {}

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("usage (from whiterecomp-android/): ./gradlew -q :pc:starterList --args=\"LIST...\"");
            System.exit(2);
        }
        try {
            System.out.print(add(Paths.get(BROUGHT), Arrays.stream(args).map(a -> Paths.get(a)).collect(Collectors.toList())));
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        }
    }

    /** @return what each list brought, a line for each */
    static String add(Path starter, List<Path> lists) throws IOException {
        ShaderList all = Files.exists(starter) ? read(starter) : new ShaderList();
        int before = all.size();
        StringBuilder said = new StringBuilder();
        for (Path file : lists) {
            ShaderList list = read(file);
            said.append(file.getFileName()).append(": ").append(list.size()).append(" combinations, ").append(all.add(list)).append(" of them new");
            if (list.broken() > 0) said.append(", ").append(list.broken()).append(" broken one").append(list.broken() == 1 ? "" : "s").append(" left out");
            said.append('\n');
        }
        Files.write(starter, all.bytes());
        return said.append(starter.getFileName()).append(": ").append(all.size()).append(" combinations, ").append(before).append(" before\n").toString();
    }

    private static ShaderList read(Path file) throws IOException {
        return ShaderList.read(Files.readAllBytes(file))
                .orElseThrow(() -> new IllegalArgumentException(file + " is no shader list of this version of the Runtime, or has a second header inside, which the Runtime mends when it next starts with it"
                        + " (core's ShaderList). Nothing was written"));
    }
}
