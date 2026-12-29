// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What the Launcher says about the game's cutscenes and offers to do: Settings' Cutscenes page, setup's Download step, and the option for
 * the voices. Every row is a {@link Row}, and a press of one a {@link Change}, which the game's download carries out (GameDownload.change).
 *
 * @param there what is in the game's folder
 * @param chosen the languages that are wanted, or that are there whole all the same
 * @param spoken the language of the game's voices
 * @param offered the languages that this edition of the game has
 */
public record CutscenesPage(Cutscenes there, CutsceneChoice chosen, Language spoken, Set<Language> offered) {
    /**
     * @param picked the choice there is now
     * @param change what a press asks for; null when it would change nothing
     */
    public record Row(String label, String note, boolean picked, Change change) {}

    /**
     * Another choice of cutscenes.
     *
     * @param delete the languages whose originals go
     * @param thenAsk the language that the Player is asked about once this is done; null for none
     */
    public record Change(CutsceneChoice choice, Set<Language> delete, Language thenAsk) {}

    /** Something for the Player to say yes to before anything is done. */
    public record Question(String title, String text, String yes) {}

    /** @param wanted what the download's record says ({@link #wantedBy}) */
    public static CutscenesPage of(Cutscenes there, CutsceneChoice wanted, Language spoken, Set<Language> offered) {
        Set<Language> chosen = EnumSet.noneOf(Language.class);
        for (Language language : offered) {
            if (wanted.originals().contains(language) || there.complete(language)) chosen.add(language);
        }
        return new CutscenesPage(there, new CutsceneChoice(chosen), offered.contains(spoken) ? spoken : spoken.other(), offered);
    }

    /**
     * For setup's Download step, where the Player picks first and begins or goes on afterwards.
     *
     * @param picked what they have picked so far
     */
    public static CutscenesPage inSetup(Cutscenes there, CutsceneChoice picked, Language spoken) {
        return new CutscenesPage(there, picked, spoken, EnumSet.allOf(Language.class));
    }

    /** What setup has picked before the Player does: the originals where they fit. */
    public static CutsceneChoice pickedAtFirst(StorageChoice.Room room, Language spoken) {
        return room == StorageChoice.Room.WITH_CUTSCENES || room == StorageChoice.Room.UNKNOWN ? CutsceneChoice.original(spoken) : CutsceneChoice.NONE;
    }

    /** What going on in setup with the choice asks for: a half of a download that isn't wanted any more goes. */
    public Change goingOn() {
        Set<Language> delete = there.present();
        delete.removeAll(chosen.originals());
        return new Change(chosen, delete, null);
    }

    /** The whole download, for setup. */
    public String withTheGame() {
        long download = StorageChoice.GAME_BYTES + missing(chosen), there = bytesThere(chosen.originals());
        return "With the game's other files that makes " + StorageChoice.sizeRoundedUp(download) + " to download, and "
                + (there == 0 ? "as much" : StorageChoice.sizeRoundedUp(download + there) + " of") + " space.";
    }

    /** What is wanted of a game that the App has no record of: what is there. */
    public static CutsceneChoice wantedBy(Optional<GameDownload> last, Cutscenes there) {
        return last.map(GameDownload::cutscenes).orElseGet(there::asChoice);
    }

    // ---- the rows

    /** Original and None. */
    public List<Row> choices() {
        List<Row> rows = new ArrayList<>();
        CutsceneChoice originals = chosen.with(spoken);
        boolean asIs = originals.equals(chosen) && missing(originals) == 0;
        rows.add(new Row("Original", "The game's own, in " + names(originals.originals()) + ". " + amounts(originals), !chosen.none(), asIs ? null : getting(originals)));
        long gone = bytesThere(offered);
        rows.add(new Row("None", "The game goes on where a cutscene would be. " + (gone > 0 ? "Gives " + freed(gone) + " back." : "Nothing to download, and no space taken."),
                chosen.none(), chosen.none() && gone == 0 ? null : new Change(CutsceneChoice.NONE, offered, null)));
        return Collections.unmodifiableList(rows);
    }

    /** The language that isn't spoken, on or off; empty where there are no originals, or no second language. */
    public Optional<Row> second() {
        Language other = spoken.other();
        if (chosen.none() || !offered.contains(other)) return Optional.empty();
        boolean on = chosen.originals().contains(other);
        CutsceneChoice without = chosen.without(other), with = chosen.with(other);
        return Optional.of(new Row(other.label + " cutscenes too", "For when you switch the voices. " + amounts(CutsceneChoice.original(other)), on,
                on ? new Change(without, EnumSet.of(other), null) : new Change(with, EnumSet.noneOf(Language.class), null)));
    }

    private Change getting(CutsceneChoice originals) {
        // (the voices were switched: the cutscenes of the ones before may have had their time)
        boolean switched = !chosen.originals().contains(spoken) && there.present().contains(spoken.other());
        return new Change(originals, EnumSet.noneOf(Language.class), switched ? spoken.other() : null);
    }

    private String amounts(CutsceneChoice originals) {
        long missing = missing(originals);
        long there = bytesThere(originals.originals());
        return "To download: " + (missing == 0 ? "nothing" : size(missing)) + ". Space: " + size(missing + there) + ".";
    }

    // ---- the voices

    /** That the game skips its cutscenes, since only those of other voices are there; empty when it doesn't, or when none are wanted. */
    public Optional<String> notInTheVoices() {
        if (chosen.none() || there.complete(spoken)) return Optional.empty();
        return Optional.of((there.present().contains(spoken) ? "Some of the " : "The ") + spoken.label + " cutscenes aren't on this device. The game goes on where one of them would be.");
    }

    /** What the press that gets them says. */
    public String getThem() {
        return "Get the " + spoken.label + " cutscenes";
    }

    /** The question after that: whether those of the voices before can go. Empty when they are gone, or spoken again. */
    public Optional<Change> afterwards(Optional<Language> asked) {
        return asked.filter(language -> language != spoken && there.complete(spoken) && there.present().contains(language))
                .map(language -> new Change(chosen.without(language), EnumSet.of(language), null));
    }

    // ---- before anything is done

    /** What the Player says yes to first; empty for a change that neither downloads nor deletes anything. */
    public Optional<Question> question(Change change) {
        long gone = bytesThere(change.delete());
        long missing = missing(change.choice());
        if (gone > 0) {
            boolean all = change.choice().none(); // (else those of the other voices go on playing)
            String language = change.delete().iterator().next().label;
            return Optional.of(new Question("Delete the " + (all ? "" : language + " ") + "cutscenes?", "This gives " + freed(gone) + " back. "
                    + (all ? "The game goes on where one of them would be. " : "They play with " + language + " voices alone. ") + "To have them again, they are downloaded again.", "Delete"));
        }
        if (missing == 0) return Optional.empty();
        Set<Language> incomplete = change.choice().originals().stream().filter(language -> !there.complete(language)).collect(Collectors.toSet());
        return Optional.of(new Question("Download the " + (incomplete.size() == 1 ? incomplete.iterator().next().label + " " : "") + "cutscenes?",
                size(missing) + " to download, into the game's folder. You can play meanwhile: the download waits then, and a cutscene that isn't there yet is skipped.", "Download"));
    }

    /**
     * Why there is no room for that change; empty when there is, or when Android doesn't say what is free.
     *
     * @param free in the game's place; -1 when it isn't known
     */
    public Optional<String> tooLittle(Change change, long free) {
        long missing = missing(change.choice());
        long needed = missing + StorageChoice.MARGIN_BYTES - bytesThere(change.delete());
        if (missing == 0 || free < 0 || free >= needed) return Optional.empty();
        Language other = spoken.other();
        boolean otherCouldGo = change.choice().originals().contains(other) && there.present().contains(other);
        return Optional.of("They need " + StorageChoice.sizeRoundedUp(needed) + " free in the game's place, and there are " + StorageChoice.size(free) + "."
                + (otherCouldGo ? " Deleting the " + other.label + " ones first would give " + freed(there.bytesThere(other)) + " back." : ""));
    }

    /** How large the originals of a choice are that aren't there. */
    public long missing(CutsceneChoice choice) {
        return choice.originals().stream().mapToLong(there::bytesMissing).sum();
    }

    /** The choice in a line, for a page that only names it. */
    public static String line(CutsceneChoice choice) {
        return "Cutscenes: " + (choice.none() ? "none" : "original, in " + names(choice.originals())) + ".";
    }

    private long bytesThere(Set<Language> languages) {
        return languages.stream().mapToLong(there::bytesThere).sum();
    }

    private static String names(Set<Language> languages) {
        return languages.stream().map(language -> language.label).collect(Collectors.joining(" and "));
    }

    private static String size(long bytes) {
        return bytes < 100_000_000L ? (bytes + 999_999) / 1_000_000 + " MB" : StorageChoice.sizeRoundedUp(bytes);
    }

    private static String freed(long bytes) {
        return bytes < 100_000_000L ? bytes / 1_000_000 + " MB" : StorageChoice.size(bytes);
    }
}
