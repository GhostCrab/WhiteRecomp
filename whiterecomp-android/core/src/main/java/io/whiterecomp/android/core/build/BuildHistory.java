// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import io.whiterecomp.android.core.BuildRecord;
import io.whiterecomp.android.core.build.BuildProgress.Step;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The last {@link #KEPT} Builds in a folder of the App's: for each a record, {@code KEY=value} lines in {@code <when it began>.txt},
 * and its log beside it, {@code .log}. A record is there from the Build's beginning and gets its result at the end, so one without a result
 * belongs to the Build that runs now, or to one that was cut short.
 */
public final class BuildHistory {
    static final int KEPT = 20;

    public enum Result {
        DONE("Done"),
        FAILED("Failed"),
        CANCELLED("Cancelled"),
        /** The App or the device ended under it, or it still runs. */
        CUT_SHORT("Cut short");

        /** For the Player. */
        public final String label;

        Result(String label) {
            this.label = label;
        }
    }

    /**
     * One Build.
     *
     * @param began in milliseconds since 1970
     * @param madeFrom null when the record can't be read
     * @param compiled how many of the {@code units} it compiled itself
     * @param millis what each step took, pauses left out
     * @param problem what went wrong; empty when nothing did
     */
    public record Entry(long began, BuildRecord madeFrom, int compiled, int units, int jobs, Map<Step, Long> millis, Result result, String problem) {
        static Entry begun(long now, BuildRecord make) {
            return new Entry(now, make, 0, 0, 0, Collections.emptyMap(), Result.CUT_SHORT, "");
        }

        private String text() {
            StringBuilder text = new StringBuilder(madeFrom.text());
            text.append("compiled=").append(compiled).append("\nunits=").append(units).append("\njobs=").append(jobs).append('\n');
            millis.forEach((step, time) -> text.append(step.name()).append('=').append(time).append('\n'));
            if (result != Result.CUT_SHORT) text.append("result=").append(result.name()).append('\n');
            if (!problem.isEmpty()) text.append("problem=").append(problem.replaceAll("\\s+", " ")).append('\n');
            return text.toString();
        }

        private static Entry parse(long began, String text) {
            int compiled = 0;
            int units = 0;
            int jobs = 0;
            Map<Step, Long> millis = new EnumMap<>(Step.class);
            Result result = Result.CUT_SHORT;
            String problem = "";
            for (String line : text.split("\n")) {
                int equals = line.indexOf('=');
                if (equals < 0) continue;
                String value = line.substring(equals + 1);
                try {
                    switch (line.substring(0, equals)) {
                        case "compiled": compiled = Integer.parseInt(value); break;
                        case "units": units = Integer.parseInt(value); break;
                        case "jobs": jobs = Integer.parseInt(value); break;
                        case "PREPARE":
                        case "COMPILE":
                        case "LINK": millis.put(Step.valueOf(line.substring(0, equals)), Long.parseLong(value)); break;
                        case "result": result = Result.valueOf(value); break;
                        case "problem": problem = value; break;
                        default: break;
                    }
                } catch (IllegalArgumentException e) {
                    // (a line cut short says nothing)
                }
            }
            return new Entry(began, BuildRecord.parse(text).orElse(null), compiled, units, jobs, millis, result, problem);
        }

        public long allMillis() {
            return millis.values().stream().mapToLong(Long::longValue).sum();
        }

        /** How long it took and its steps, for the Player: {@code 5 min 24 s: compile 5 min 22 s, link 1 s}. */
        public String times() {
            StringBuilder steps = new StringBuilder();
            millis.forEach((step, time) -> {
                if (time >= 500) steps.append(steps.length() == 0 ? "" : ", ").append(step.label.toLowerCase(Locale.ROOT)).append(' ').append(time(time));
            });
            return steps.length() == 0 ? "" : time(allMillis()) + ": " + steps;
        }

        private static String time(long millis) {
            long seconds = (millis + 500) / 1000;
            return seconds < 60 ? seconds + " s" : seconds / 60 + " min " + seconds % 60 + " s";
        }
    }

    private final Path folder;

    public BuildHistory(Path folder) {
        this.folder = folder;
    }

    /** The newest first. */
    public List<Entry> entries() throws IOException {
        List<Entry> entries = new ArrayList<>();
        for (Path p : Folders.list(folder, ".txt")) {
            String name = p.getFileName().toString().replace(".txt", "");
            if (name.matches("\\d+")) entries.add(Entry.parse(Long.parseLong(name), new String(Files.readAllBytes(p), StandardCharsets.UTF_8)));
        }
        entries.sort((a, b) -> Long.compare(b.began(), a.began()));
        return entries;
    }

    public Optional<Entry> last() throws IOException {
        return entries().stream().findFirst();
    }

    /** The newest Build's log, found by the names alone: a page that follows it asks twice a second. */
    public Optional<Path> newestLog() throws IOException {
        return Folders.list(folder, ".log").stream().max(Comparator.comparing(p -> p.getFileName().toString())); // (13 digits, until the year 2286)
    }

    /** The log of the Build that began then; it may not be there. */
    public Path log(long began) {
        return folder.resolve(began + ".log");
    }

    void keep(Entry entry) throws IOException {
        Files.createDirectories(folder);
        write(folder.resolve(entry.began() + ".txt"), entry.text());
        List<Entry> all = entries();
        for (Entry old : all.subList(Math.min(KEPT, all.size()), all.size())) {
            Files.deleteIfExists(folder.resolve(old.began() + ".txt"));
            Files.deleteIfExists(log(old.began()));
        }
    }

    /** Whole or not at all. */
    static void write(Path file, String text) throws IOException {
        Path whole = file.resolveSibling(file.getFileName() + ".new");
        Files.write(whole, text.getBytes(StandardCharsets.UTF_8));
        Files.move(whole, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
