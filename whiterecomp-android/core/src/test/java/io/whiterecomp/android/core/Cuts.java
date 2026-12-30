// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Ends the process, in a test, before one operation on a file, a record or a piece from Steam: nothing after it is done either, on any thread.
 * A moment is named as {@code "2 Folders.move < SmallerCutscenes.put"}, the second operation whose methods match that, each called by the next.
 * One that never comes fails the test and says which did.
 */
final class Cuts implements Runnable {
    interface Act {
        void run() throws Exception;
    }

    private static final class Killed extends Error {
        private static final long serialVersionUID = 1L;
    }

    private static final Runnable NOTHING = () -> {};

    private final Pattern operation;
    private int left;
    private final Set<String> came = new LinkedHashSet<>();

    private Cuts(String moment) {
        int space = moment.indexOf(' ');
        left = Integer.parseInt(moment.substring(0, space));
        operation = Pattern.compile(moment.substring(space + 1));
    }

    @Override
    public synchronized void run() {
        if (left > 0) {
            String now = StackWalker.getInstance().walk(frames -> frames.filter(f -> f.getClassName().startsWith("io.whiterecomp") && !f.getMethodName().startsWith("lambda$")
                    && !f.getClassName().equals(Cuts.class.getName())).limit(8).map(f -> f.getClassName().replaceAll(".*\\.", "").replace('$', '.') + "." + f.getMethodName())
                    .collect(Collectors.joining(" < ")));
            came.add(now);
            if (!operation.matcher(now).find() || --left > 0) return;
        }
        throw new Killed();
    }

    /**
     * @param depot the Steam whose pieces count; null for none
     * @param records given what is to run before each change of a record
     */
    static void before(String moment, FakeDepot depot, Consumer<Runnable> records, Act act) throws Exception {
        Cuts cut = new Cuts(moment);
        Folders.before = cut;
        records.accept(cut);
        if (depot != null) {
            depot.fault = (chunk, whole) -> {
                cut.run();
                return whole;
            };
        }
        try {
            act.run();
        } catch (Killed e) {
            // (as it should be)
        } catch (IOException e) { // (the end of one of the threads that get the pieces)
            if (cut.left > 0) throw e;
        } finally {
            Folders.before = NOTHING;
            records.accept(NOTHING);
            if (depot != null) depot.fault = (chunk, whole) -> whole;
        }
        assertTrue(cut.left == 0, moment + " never came. These did:\n" + String.join("\n", cut.came));
    }
}
