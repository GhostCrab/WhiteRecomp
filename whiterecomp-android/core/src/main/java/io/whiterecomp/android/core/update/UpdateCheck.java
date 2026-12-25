// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.update;

import io.whiterecomp.android.core.fetch.FetchException;
import io.whiterecomp.android.core.fetch.GitHubRelease;
import io.whiterecomp.android.core.fetch.HttpPort;
import io.whiterecomp.android.core.fetch.ReleaseAsset;
import io.whiterecomp.android.core.fetch.ReleaseSource;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * The core's UpdateCheck module (spec, "Core modules"): whether the fork's releases have a newer App. It goes through the list of
 * releases and reads only the App's tags (AppVersion.java), never GitHub's "latest": the **Toolchain kit**'s releases are among
 * them. A release without its APK, or whose APK GitHub gives no size or SHA-256 for, is passed over: Download.java, which
 * fetches the APK, couldn't check it.
 */
public final class UpdateCheck {
    /**
     * A newer App.
     *
     * @param whatsNew what the release's notes say about it, less the facts for the record; may be empty
     */
    public record Update(AppVersion version, ReleaseAsset apk, String whatsNew) {}

    private final HttpPort http;
    private final String repo;

    public UpdateCheck(HttpPort http, String repo) {
        this.http = http;
        this.repo = repo;
    }

    /**
     * The newest App that is newer than {@code installed}.
     *
     * @param beta the Player wants beta versions too
     * @throws IOException for {@link #problem} to put into words
     */
    public Optional<Update> newest(AppVersion installed, boolean beta) throws IOException {
        List<GitHubRelease> releases;
        HttpPort.Response answer = http.get(ReleaseSource.listUrl(repo), 0);
        try {
            releases = GitHubRelease.list(answer);
        } catch (IOException e) {
            throw new UnreadableAnswer(e);
        }
        Update newest = null;
        for (GitHubRelease release : releases) {
            Optional<AppVersion> version = AppVersion.ofTag(release.tag());
            if (!version.isPresent() || release.draft()) continue;
            if (!beta && (version.get().isBeta() || release.prerelease())) continue;
            if (version.get().compareTo(newest == null ? installed : newest.version()) <= 0) continue;
            Optional<ReleaseAsset> apk = apk(release, version.get());
            if (apk.isPresent()) newest = new Update(version.get(), apk.get(), whatsNew(release.notes()));
        }
        return Optional.ofNullable(newest);
    }

    private Optional<ReleaseAsset> apk(GitHubRelease release, AppVersion version) {
        for (GitHubRelease.Asset asset : release.assets()) {
            if (!asset.name().equals(AppRelease.apkName(version))) continue;
            if (asset.size() <= 0 || asset.sha256().isEmpty()) return Optional.empty();
            try {
                return Optional.of(new ReleaseAsset(repo, version.tag(), asset.name(), asset.size(), asset.sha256()));
            } catch (IllegalArgumentException e) { // (what GitHub gives as its SHA-256 isn't one)
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private static String whatsNew(String notes) {
        int facts = notes.indexOf(AppRelease.FACTS);
        return (facts < 0 ? notes : notes.substring(0, facts)).replace("\r\n", "\n").trim();
    }

    /** GitHub, or whoever answered in its place, said something that isn't a list of releases. */
    private static final class UnreadableAnswer extends IOException {
        UnreadableAnswer(IOException cause) {
            super("the list of releases can't be read: " + cause.getMessage(), cause);
        }
    }

    // ---- for the Player

    /** Why there is no answer, or no update's file (Download.java), in a sentence or two. */
    public static String problem(IOException e) {
        if (e instanceof UnreadableAnswer) return "GitHub's answer can't be read. Try again later.";
        if (!(e instanceof FetchException)) return "WhiteRecomp can't reach GitHub now. Check the connection and try again.";
        FetchException refused = (FetchException) e;
        switch (refused.reason()) {
            case REFUSED:
                if (refused.status() == 401) return "GitHub doesn't take the token. It may have run out: enter a new one below.";
                if (refused.status() == 404) return "GitHub doesn't show WhiteRecomp's releases. If they are private, a token that may read them has to be entered below.";
                return "GitHub doesn't answer this now (HTTP " + refused.status() + "). Try again later.";
            case CUT_OFF: return "WhiteRecomp can't reach the download now. Check the connection and try again: what is here already is kept.";
            case CHECKSUM_MISMATCH: return "The download isn't the file that was released, so it was deleted. Try again.";
            default: return e.getMessage();
        }
    }

    /**
     * Why an update can't be installed now: Android ends the App for it, with all that runs in it. Empty when it can.
     *
     * @param preparingShaders the game's shaders are being compiled
     * @param working a Build, a download, a move of the game's files or a sync of the saves runs
     */
    public static String whyNotInstall(boolean gameRuns, boolean preparingShaders, boolean working) {
        if (gameRuns) return "The game is running. Quit it first, then install the update.";
        if (preparingShaders) return "Shaders are being prepared. Install the update when that is over, or stop it on the Shaders page.";
        if (working) return "WhiteRecomp is still at work: a Build, a download, a move of the game's files, a mod being added or a sync of your saves. Install the update when that is over.";
        return "";
    }
}
