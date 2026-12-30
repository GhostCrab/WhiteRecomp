// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.update.UpdateSettings;
import io.whiterecomp.android.core.upstream.UpstreamRelease;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The one text file the Player shares about a problem: the App's version, what the device can do (Readiness.java), the last
 * Build's log, the log of the last game that ended badly (BadGame.java), how many shader combinations the last game knew (ShaderCount.java), how many
 * cutscenes there are of each kind, and its own log, {@code ff13.log}.
 *
 * <p>Only these are ever read for it: no save, none of the records and copies that the saves' sync keeps, and neither the
 * Steam account's file nor the Updates tab's. The account's name and token and the GitHub token are asked for to take them out of the
 * finished text, should a log ever hold them (LogText.java). A Build's log that is shared by itself goes the same way
 * ({@link #ofBuild}).
 *
 * @param app the App's version
 * @param device the device's maker's name for it, and its Android
 * @param shaders what ShaderCount says of the last game
 * @param cutscenes how many there are of each kind (Cutscenes.sentence)
 */
public record LogReport(String app, String device, Readiness readiness, LogText.File buildLog, Optional<BadGame> badGame, String shaders, String cutscenes, LogText.File gameLog) {
    /** What the Runtime writes in the App's folder on shared storage, over again with each game. */
    public static final String GAME_LOG = "ff13.log";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** One Build's log as it may leave the device. */
    public static String ofBuild(LogText.File log, SteamAccount account, UpdateSettings updates) throws IOException {
        return LogText.withoutPrivate(LogText.of(log), secrets(account, updates));
    }

    private static List<String> secrets(SteamAccount account, UpdateSettings updates) {
        return Arrays.asList(account.token(), account.name(), updates.token());
    }

    public String text(SteamAccount account, UpdateSettings updates, Instant now, ZoneId zone) {
        StringBuilder s = new StringBuilder("WhiteRecomp ").append(app).append(", for Upstream's ").append(UpstreamRelease.PINNED.tag()).append('\n');
        s.append(device).append('\n').append("Shared on ").append(time(now.toEpochMilli(), zone)).append('\n');
        heading(s, "This device").append('\n').append(readiness.level().sentence).append('\n');
        for (Readiness.Check c : readiness.checks()) {
            s.append(c.name()).append(": ").append(c.value()).append(c.problem().isEmpty() ? "" : ". " + c.problem()).append('\n');
        }
        log(s, "The last Build's log", buildLog, zone, false);
        badGame.ifPresent(bad -> {
            heading(s, "The last game that ended badly: ").append(bad.sentence()).append(" (started ").append(time(bad.startedAt(), zone)).append(")\n");
            lines(s, bad.log());
        });
        heading(s, "Shaders").append('\n').append(shaders).append('\n');
        heading(s, "Cutscenes").append('\n').append(cutscenes).append('\n');
        log(s, "The last game's log, " + GAME_LOG, gameLog, zone, badGame.filter(bad -> bad.isStill(gameLog)).isPresent());
        return LogText.withoutPrivate(s.toString(), secrets(account, updates));
    }

    private static StringBuilder heading(StringBuilder s, String heading) {
        return s.append("\n==== ").append(heading);
    }

    private static void log(StringBuilder s, String heading, LogText.File log, ZoneId zone, boolean above) {
        heading(s, heading);
        if (log.writtenAt() >= 0) s.append(" (").append(time(log.writtenAt(), zone)).append(')');
        s.append('\n');
        if (above) {
            s.append("(the same, above)\n");
            return;
        }
        try {
            lines(s, LogText.of(log));
        } catch (IOException e) {
            s.append("(can't be read: ").append(e.getMessage()).append(")\n");
        }
    }

    private static void lines(StringBuilder s, String text) {
        s.append(text.isEmpty() ? "(none)" : text);
        if (s.charAt(s.length() - 1) != '\n') s.append('\n');
    }

    private static String time(long millis, ZoneId zone) {
        return TIME.format(Instant.ofEpochMilli(millis).atZone(zone));
    }
}
