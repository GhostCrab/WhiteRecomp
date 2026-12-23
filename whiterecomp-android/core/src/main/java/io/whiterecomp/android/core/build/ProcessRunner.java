// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Starts the Toolchain kit's programs for a Build (BuildRunner.java). Called from several threads at once. */
public interface ProcessRunner {
    /**
     * Runs a program to its end, with all it says going into {@code output}.
     *
     * @return its exit status
     * @throws InterruptedException when the thread was interrupted: the program is gone by then
     */
    int run(List<String> command, Path output) throws IOException, InterruptedException;
}
