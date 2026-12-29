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
import java.util.stream.Stream;

/**
 * What the Launcher says about the game's cutscenes and offers to do: Settings' Cutscenes page, setup's Download step, and the option for
 * the voices. Every row is a {@link Row}, and a press of one a {@link Change}, which the game's download carries out (GameDownload.change), but
 * for those that have cutscenes made smaller ({@link #makesSmaller}): that is CutsceneConversion's, with a download of the originals that aren't
 * there ({@link #toDownload}). Those that the Player sends from a PC are only waited for ({@link #awaits}); PcCutscenes takes them.
 *
 * @param there what is in the game's folder
 * @param chosen the languages that are wanted, or that are there whole all the same
 * @param spoken the language of the game's voices
 * @param offered the languages that this edition of the game has
 * @param setup for setup's Download step: nothing is begun yet, so every choice stands there whatever is picked
 */
public record CutscenesPage(Cutscenes there, CutsceneChoice chosen, Language spoken, Set<Language> offered, boolean setup) {
    /**
     * @param picked the choice there is now
     * @param change what a press asks for; null when it would change nothing
     */
    public record Row(String label, String note, boolean picked, Change change) {}

    /**
     * Another choice of cutscenes.
     *
     * @param delete the languages whose cutscenes go, originals and smaller ones
     * @param thenAsk the language that the Player is asked about once this is done; null for none
     */
    public record Change(CutsceneChoice choice, Set<Language> delete, Language thenAsk) {}

    /** Something for the Player to say yes to before anything is done. */
    public record Question(String title, String text, String yes) {}

    /** @param wanted what the download's record says ({@link #wantedBy}) */
    public static CutscenesPage of(Cutscenes there, CutsceneChoice wanted, Language spoken, Set<Language> offered) {
        Set<Language> chosen = EnumSet.noneOf(Language.class);
        SmallerLevel smaller = offered.contains(SmallerCutscenes.LANGUAGE) ? wanted.smaller() : null;
        for (Language language : offered) {
            if (wanted.originals().contains(language) || there.complete(language)) chosen.add(language);
        }
        return new CutscenesPage(there, new CutsceneChoice(chosen, smaller, offered.contains(SmallerCutscenes.LANGUAGE) && wanted.fromPc()), offered.contains(spoken) ? spoken : spoken.other(), offered, false);
    }

    /**
     * For setup's Download step, where the Player picks first and begins or goes on afterwards.
     *
     * @param picked what they have picked so far
     */
    public static CutscenesPage inSetup(Cutscenes there, CutsceneChoice picked, Language spoken) {
        return new CutscenesPage(there, picked, spoken, EnumSet.allOf(Language.class), true);
    }

    /**
     * What setup has picked before the Player does. Of a download that was begun once, its choice: only a new Player is given one. That is smaller
     * ones, in the first quality that fits, else none. With Japanese voices, for which there are no smaller ones, it is the originals where they
     * fit, else none (the owner, 2026-12-28).
     *
     * @param bytes how much of the game is in {@code folder} already, and {@code there} which cutscenes
     */
    public static CutsceneChoice pickedAtFirst(Optional<GameDownload> last, StorageChoice.Device device, String folder, long bytes, Cutscenes there, Language spoken) {
        if (last.isPresent()) return last.get().cutscenes();
        List<CutsceneChoice> best = new ArrayList<>();
        if (spoken != SmallerCutscenes.LANGUAGE) best.add(CutsceneChoice.original(spoken));
        else for (SmallerLevel level : SmallerLevel.values()) best.add(CutsceneChoice.NONE.made(level));
        return best.stream().filter(choice -> !StorageChoice.tooLittle(device, folder, choice, bytes, there).isPresent()).findFirst().orElse(CutsceneChoice.NONE);
    }

    /** The Player's own pick in setup, and the voices that there were then. */
    public record Pick(CutsceneChoice choice, Language spoken) {}

    /** What is picked in setup now: the Player's own pick, as long as the voices are those it was made for, else {@link #pickedAtFirst}. */
    public static CutsceneChoice pickedInSetup(Pick own, Optional<GameDownload> last, StorageChoice.Device device, String folder, long bytes, Cutscenes there, Language spoken) {
        return own != null && own.spoken() == spoken ? own.choice() : pickedAtFirst(last, device, folder, bytes, there, spoken);
    }

    /** What going on in setup with the choice asks for: a half of a download that isn't wanted any more goes. */
    public Change goingOn() {
        Set<Language> delete = there.languages();
        delete.removeAll(chosen.originals());
        if (chosen.wantsSmaller()) delete.remove(SmallerCutscenes.LANGUAGE); // (each goes once its smaller ones are there)
        return new Change(chosen, delete, null);
    }

    /** The whole download, for setup, and what comes after it. */
    public String withTheGame() {
        long download = StorageChoice.GAME_BYTES + missing(chosen), there = bytesThere(chosen.originals());
        String makes = "With the game's other files that makes ";
        if (chosen.smaller() != null) {
            return makes + StorageChoice.sizeRoundedUp(download + bytesToDownload(chosen.smaller())) + " to download, and about " + StorageChoice.sizeRoundedUp(download + there + result(chosen.smaller()))
                    + " of space in the end. The cutscenes come last, once the game is Built and its shaders are prepared: making them smaller takes about " + time(framesToMake(chosen.smaller()))
                    + " on top of their download. You can play by then: it waits meanwhile, and a cutscene that isn't there yet is skipped.";
        }
        return makes + StorageChoice.sizeRoundedUp(download) + " to download, and " + (there == 0 ? "as much" : StorageChoice.sizeRoundedUp(download + there) + " of") + " space."
                + (chosen.fromPc() ? " The cutscenes from your PC take about " + size(sentBytes()) + " more." : "");
    }

    /** What the game takes where it goes, before anything is chosen. */
    public static String spaceOfTheGame() {
        return "About " + StorageChoice.size(StorageChoice.GAME_BYTES) + " for the game. Its cutscenes take about " + size(SmallerLevel.GOOD.usualBytes(framesOfAll())) + " more made smaller, or "
                + StorageChoice.size(StorageChoice.CUTSCENE_BYTES) + " as they are, in one language.";
    }

    /** What setup says at its beginning of the space that is needed. */
    public static String spaceAtFirst() {
        return spaceOfTheGame() + " The Build needs " + StorageChoice.sizeRoundedUp(StorageChoice.BUILD_BYTES) + " of the device's own storage as well.";
    }

    /** The same of the time: the download at 100 Mbit/s, and the rest as it was on a Snapdragon 8 Gen 2. */
    public static String timeAtFirst() {
        return "About 25 minutes to download at 100 Mbit/s, or an hour with the original cutscenes. The Build takes about 6 minutes on a Snapdragon 8 Gen 2, and the shaders after it "
                + "about 10 minutes and 500 MB. Then you can play. Smaller cutscenes come after that: half an hour to download, and about " + time(framesOfAll()) + " to make.";
    }

    private static long framesOfAll() {
        return english().mapToLong(cutscene -> cutscene.scene().frames()).sum();
    }

    /** What is wanted of a game that the App has no record of: what is there. */
    public static CutsceneChoice wantedBy(Optional<GameDownload> last, Cutscenes there) {
        return last.map(GameDownload::cutscenes).orElseGet(there::asChoice);
    }

    // ---- the rows

    /**
     * Original, Smaller in each quality, and None: whatever is chosen, each of the others can be had from there. Where all English originals are
     * there and none are to be smaller, {@link #makeSmaller} is the way to Smaller, but in setup.
     */
    public List<Row> choices() {
        List<Row> rows = new ArrayList<>();
        CutsceneChoice originals = chosen.with(spoken);
        boolean asIs = originals.equals(chosen) && missing(originals) == 0;
        rows.add(new Row("Original", "The game's own, in " + names(originals.originals()) + ". " + amounts(originals), !chosen.none() && !chosen.wantsSmaller() || chosen.originals().contains(spoken), asIs ? null : getting(originals)));
        // (with other voices they stand there only where a download was begun with them: what is picked is always seen)
        if (setup && chosen.smaller() != null || spoken == SmallerCutscenes.LANGUAGE && (setup || chosen.smaller() != null || !there.complete(SmallerCutscenes.LANGUAGE))) {
            for (SmallerLevel level : SmallerLevel.values()) {
                if (chosen.smaller() == level && !setup) rows.add(new Row(named("Smaller", level), smallerNow(), true, null));
                else rows.add(new Row(named("Smaller", level), "Made anew on this device, one file after the other. To download: " + orNothing(bytesToDownload(level))
                        + ". Space: about " + size(result(level)) + ".", chosen.smaller() == level, new Change(chosen.made(level), EnumSet.noneOf(Language.class), null)));
            }
        }
        fromPc().ifPresent(rows::add);
        long gone = bytesGone(offered);
        rows.add(new Row("None", "The game goes on where a cutscene would be. " + (gone > 0 ? "Gives " + freed(gone) + " back." : "Nothing to download, and no space taken."),
                chosen.none(), chosen.none() && gone == 0 ? null : new Change(CutsceneChoice.NONE, offered, null)));
        return Collections.unmodifiableList(rows);
    }

    /** The language that isn't spoken, on or off; empty where none are wanted, where those have rows of their own (in setup, or from a PC), or without a second language. */
    public Optional<Row> second() {
        Language other = spoken.other();
        boolean smaller = other == SmallerCutscenes.LANGUAGE && chosen.wantsSmaller();
        if (chosen.none() || !offered.contains(other) || smaller && (setup || chosen.fromPc())) return Optional.empty();
        boolean on = chosen.originals().contains(other);
        CutsceneChoice without = chosen.without(other), with = chosen.with(other);
        if (smaller) return Optional.of(new Row(other.label + " cutscenes too", "For when you switch the voices. " + smallerNow(), true, new Change(without, EnumSet.of(other), null)));
        return Optional.of(new Row(other.label + " cutscenes too", "For when you switch the voices. " + amounts(CutsceneChoice.original(other)), on,
                on ? new Change(without, EnumSet.of(other), null) : new Change(with, EnumSet.noneOf(Language.class), null)));
    }

    private Change getting(CutsceneChoice originals) {
        // (the voices were switched: the cutscenes of the ones before may have had their time)
        boolean smaller = spoken == SmallerCutscenes.LANGUAGE && chosen.wantsSmaller(); // (these voices have theirs)
        boolean switched = !smaller && !chosen.originals().contains(spoken) && there.languages().contains(spoken.other());
        return new Change(originals, EnumSet.noneOf(Language.class), switched ? spoken.other() : null);
    }

    private String amounts(CutsceneChoice originals) {
        long missing = missing(originals);
        long there = bytesThere(originals.originals());
        return "To download: " + orNothing(missing) + ". Space: " + size(missing + there) + ".";
    }

    private static String orNothing(long bytes) {
        return bytes == 0 ? "nothing" : size(bytes);
    }

    // ---- smaller ones from the Player's PC

    public static final String FROM_PC = "I\u2019ll send them from my PC";
    /** Of the originals' size, in the quality of Upstream's converter: 438 MB of 910 for the three that were made of the owner's (ticket 80). */
    private static final double SENT = 0.48;

    private static long sentBytes() {
        return (long) (SENT * Cutscenes.bytes(SmallerCutscenes.LANGUAGE));
    }

    /** Beside the other choices; empty where there is no use for English ones, which are the only smaller ones. */
    private Optional<Row> fromPc() {
        if (spoken != SmallerCutscenes.LANGUAGE && !chosen.fromPc()) return Optional.empty();
        if (chosen.smaller() != null && !setup && !leftToMake()) return Optional.empty(); // (all are there)
        CutsceneChoice sent = chosen.sent();
        String note = chosen.fromPc() ? smallerNow() : "Made smaller by WhiteRecomp for Windows. Nothing to download. Space: about " + size(sentBytes()) + ".";
        return Optional.of(new Row(FROM_PC, note, chosen.fromPc(), chosen.fromPc() ? null : new Change(sent, EnumSet.noneOf(Language.class), null)));
    }

    /** Whether the change is that one: nothing is downloaded or deleted for it, until a PC sends them. */
    public boolean awaits(Change change) {
        return !chosen.fromPc() && change.choice().fromPc();
    }

    /** For Home, while a PC is to send them and some haven't come; empty otherwise. */
    public static Optional<String> awaited(Cutscenes there, CutsceneChoice wanted) {
        Cutscenes.Count n = there.count(SmallerCutscenes.LANGUAGE);
        return !wanted.fromPc() || n.smaller() == n.all() ? Optional.empty()
                : Optional.of(n.smaller() + " of " + n.all() + " have come from your PC.");
    }

    // ---- smaller ones

    /** About how many seconds of a cutscene are made in one: 28.3 s took 11.8 on the Nova (ticket 81). */
    private static final double SPEED = 2.4;

    /** How large the originals are that have to be downloaded to have all smaller. A part of one that is there already isn't counted off. */
    private long bytesToDownload(SmallerLevel level) {
        return there.toDownload(level).stream().mapToLong(Cutscenes.Original::bytes).sum();
    }

    /** About how large the English ones are once all are made. */
    private long result(SmallerLevel level) {
        return bytesInAnother(null) - bytesInAnother(level) + level.usualBytes(framesToMake(level));
    }

    /** How large those smaller ones are that aren't in the quality; of all with null. */
    private long bytesInAnother(SmallerLevel level) {
        return english().filter(cutscene -> level == null || !there.smaller().has(cutscene, level)).mapToLong(there.smaller()::bytes).sum();
    }

    private static Stream<SmallerCutscenes.Cutscene> english() {
        return Cutscenes.ALL.stream().filter(file -> file.language() == SmallerCutscenes.LANGUAGE).flatMap(file -> SmallerCutscenes.of(file).stream());
    }

    /** To have the originals made smaller where all of them are there, a row for each quality; none once it was asked for. */
    public List<Row> makeSmaller() {
        List<Row> rows = new ArrayList<>();
        if (chosen.smaller() != null || !there.complete(SmallerCutscenes.LANGUAGE) || !offered.contains(SmallerCutscenes.LANGUAGE)) return rows;
        for (SmallerLevel level : SmallerLevel.values()) {
            rows.add(new Row(named("Make smaller", level), "Made anew on this device: about " + size(result(level)) + " in place of "
                    + size(there.bytesThere(SmallerCutscenes.LANGUAGE)) + ".", false, new Change(chosen.made(level), EnumSet.noneOf(Language.class), null)));
        }
        return rows;
    }

    /** The rest of what was chosen, for a game with smaller ones of which this App has no record. */
    public Change theRest() {
        return new Change(chosen, EnumSet.noneOf(Language.class), null);
    }

    /** Whether the change is one of those: the originals go one by one, once each is made. */
    public boolean makesSmaller(Change change) {
        return change.choice().smaller() != null && (chosen.smaller() != change.choice().smaller() || leftToMake() && change.equals(theRest()));
    }

    /** How much a change that is said yes to downloads. */
    public long toDownload(Change change) {
        return missing(change.choice()) + (makesSmaller(change) ? bytesToDownload(change.choice().smaller()) : 0);
    }

    /** Whether something that is there goes with it, now or once what takes its place is there: then the question's answer isn't the one to press by accident. */
    public boolean takesAway(Change change) {
        return !change.delete().isEmpty() || makesSmaller(change) || awaits(change) || !backToOriginals(change).isEmpty();
    }

    /** The languages whose smaller ones go for their originals. */
    private Set<Language> backToOriginals(Change change) {
        Set<Language> back = EnumSet.noneOf(Language.class);
        for (Language language : change.choice().originals()) if (there.anySmaller(language)) back.add(language);
        return back;
    }

    /** That there are none for the Japanese voices; empty for whom that is nothing new. */
    public Optional<String> englishOnly() {
        boolean japanese = spoken != SmallerCutscenes.LANGUAGE || there.present().contains(Language.JAPANESE);
        boolean asks = chosen.wantsSmaller() || there.present().contains(SmallerCutscenes.LANGUAGE) || spoken != SmallerCutscenes.LANGUAGE;
        return japanese && asks ? Optional.of("Smaller cutscenes are there for the English voices only.") : Optional.empty();
    }

    /** Before they can be made with a game library that can't; empty where nothing is to be made. */
    public Optional<String> needsBuild() {
        return makeSmaller().isEmpty() && !leftToMake() ? Optional.empty() : Optional.of(NEEDS_BUILD);
    }

    /** Whether smaller ones are wanted that aren't there yet: made from originals that are, or that have to be downloaded. */
    public boolean leftToMake() {
        return chosen.smaller() != null && (there.present().contains(SmallerCutscenes.LANGUAGE) || !there.toDownload(chosen.smaller()).isEmpty());
    }

    public static final String NEEDS_BUILD = "The game has to be Built again before its cutscenes can be made smaller. The Builds page does that.";

    /**
     * Those that couldn't be made, by name; empty when there are none.
     *
     * @param names of their MP4s (CutsceneConversion.givenUp)
     */
    public static Optional<String> givenUp(List<String> names) {
        List<String> labels = Cutscenes.ALL.stream().filter(file -> file.language() == SmallerCutscenes.LANGUAGE).flatMap(file -> SmallerCutscenes.of(file).stream())
                .filter(cutscene -> names.contains(cutscene.name())).map(SmallerCutscenes.Cutscene::label).collect(Collectors.toList());
        if (labels.isEmpty()) return Optional.empty();
        String more = labels.size() > MOST_NAMED ? ", and " + (labels.size() - MOST_NAMED) + " more" : "";
        return Optional.of("Couldn't be made smaller: " + labels.stream().limit(MOST_NAMED).collect(Collectors.joining("; ")) + more
                + ". " + (labels.size() == 1 ? "Its original file stays and plays." : "Their original files stay and play."));
    }

    private static final int MOST_NAMED = 5;

    private static String named(String what, SmallerLevel level) {
        return SmallerLevel.values().length == 1 ? what : what + ": " + level.label;
    }

    private String smallerNow() {
        Cutscenes.Count n = there.count(SmallerCutscenes.LANGUAGE);
        return n.smaller() + " of " + n.all() + " are smaller." + (n.original() == 0 ? "" : " " + n.original() + (n.original() == 1 ? " plays from its original." : " play from their originals."))
                + (n.missing() == 0 ? "" : " " + n.missing() + (n.missing() == 1 ? " isn't there and is skipped." : " aren't there and are skipped."))
                + inTheOtherQuality()
                + " Space: " + size(there.bytesSmaller(SmallerCutscenes.LANGUAGE) + there.bytesThere(SmallerCutscenes.LANGUAGE)) + ".";
    }

    private String inTheOtherQuality() {
        long n = chosen.smaller() == null ? 0 : inAnother(chosen.smaller());
        return n == 0 ? "" : " " + n + (n == 1 ? " is in the other quality until it is made anew." : " are in the other quality until they are made anew.");
    }

    /** How many smaller ones are there in another quality. */
    private long inAnother(SmallerLevel level) {
        return english().filter(cutscene -> there.smaller().has(cutscene) && !there.smaller().has(cutscene, level)).count();
    }

    /** Of the cutscenes that aren't smaller yet, in that quality. */
    private long framesToMake(SmallerLevel level) {
        return english().filter(cutscene -> !there.smaller().has(cutscene, level)).mapToLong(cutscene -> cutscene.scene().frames()).sum();
    }

    /** About how long it takes to make so many. */
    private static String time(long frames) {
        long minutes = (long) (SmallerLevel.seconds(frames) / SPEED / 60) + 1;
        return minutes < 60 ? minutes + " min" : (minutes + 59) / 60 + " hours";
    }

    private Question smallerQuestion(SmallerLevel level) {
        long frames = framesToMake(level);
        long gone = there.bytesThere(SmallerCutscenes.LANGUAGE) - level.usualBytes(frames);
        String time = time(frames);
        long download = bytesToDownload(level);
        if (inAnother(level) > 0) {
            return new Question("Make them anew in the other quality?", (download == 0 ? "The originals for that are still here. "
                    : "They are made from the originals again: " + size(download) + " to download, one file after the other. ")
                    + "About " + size(result(level)) + " are taken in the game's place in the end. Making them takes about " + time + (download == 0 ? "" : " on top of the download")
                    + ". The ones that are here play until each is replaced. You can play at any time: it waits then.", download == 0 ? "Make them" : "Download");
        }
        if (download > 0) {
            return new Question("Get the English cutscenes smaller?", size(download) + " to download, one file after the other, and about " + size(result(level))
                    + " in the game's place in the end. Making them smaller takes about " + time + " on top of the download. Each original is deleted once its smaller one is made and "
                    + "checked. You can play at any time: it waits then, and a cutscene that isn't there yet is skipped.", "Download");
        }
        return new Question("Make the English cutscenes smaller?", "This gives about " + freed(gone) + " back and takes about " + time + ". Each original is deleted once its smaller one is made and checked. "
                + "To have the originals again, they are downloaded again. You can play at any time: it waits then.", "Make smaller");
    }

    // ---- the voices

    /** That the game skips its cutscenes, since only those of other voices are there; empty when it doesn't, or when none are wanted. */
    public Optional<String> notInTheVoices() {
        if (chosen.none() || there.plays(spoken) || chosen.wantsSmaller() && spoken == SmallerCutscenes.LANGUAGE) return Optional.empty();
        return Optional.of((there.present().contains(spoken) ? "Some of the " : "The ") + spoken.label + " cutscenes aren't on this device. The game goes on where one of them would be.");
    }

    /** What the press that gets them says. */
    public String getThem() {
        return "Get the " + spoken.label + " cutscenes";
    }

    /** What that press asks for. */
    public Change gettingThem() {
        return getting(chosen.with(spoken));
    }

    /** The question after that: whether those of the voices before can go. Empty when they are gone, or spoken again. */
    public Optional<Change> afterwards(Optional<Language> asked) {
        return asked.filter(language -> language != spoken && there.plays(spoken) && there.languages().contains(language))
                .map(language -> new Change(chosen.without(language), EnumSet.of(language), null));
    }

    // ---- before anything is done

    /** What the Player says yes to first; empty for a change that neither downloads nor deletes anything. */
    public Optional<Question> question(Change change) {
        if (makesSmaller(change)) return Optional.of(smallerQuestion(change.choice().smaller()));
        long english = there.bytesThere(SmallerCutscenes.LANGUAGE);
        if (awaits(change) && english > 0) {
            return Optional.of(new Question("Send them in place of the originals?", "Each English original on this device, " + size(english) + " together, is deleted once all of its smaller "
                    + "ones have come from your PC and are checked. Until then it plays. To have the originals again, they are downloaded again.", "Wait for my PC"));
        }
        long gone = bytesGone(change.delete());
        long missing = missing(change.choice());
        if (gone > 0) {
            boolean anew = change.delete().stream().anyMatch(there::anySmaller);
            boolean all = change.choice().none(); // (else those of the other voices go on playing)
            String language = change.delete().iterator().next().label;
            return Optional.of(new Question("Delete the " + (all ? "" : language + " ") + "cutscenes?", "This gives " + freed(gone) + " back. "
                    + (all ? "The game goes on where one of them would be. " : "They play with " + language + " voices alone. ") + (anew ? "To have them again, they are downloaded and made smaller again." : "To have them again, they are downloaded again."), "Delete"));
        }
        Set<Language> back = backToOriginals(change);
        if (!back.isEmpty()) {
            long smaller = back.stream().mapToLong(there::bytesSmaller).sum();
            if (missing == 0) {
                return Optional.of(new Question("Keep the original " + names(back) + " cutscenes?", "They are all still here. What was made smaller of them already is deleted, which gives "
                        + freed(smaller) + " back.", "Keep the originals"));
            }
            return Optional.of(new Question("Get the original " + names(back) + " cutscenes?", size(missing) + " to download, into the game's folder, and " + size(missing + bytesThere(back))
                    + " taken there in the end. The smaller ones of a file play until its original is here, and are deleted then: that gives " + freed(smaller)
                    + " back in all. You can play at any time: the download waits then.", "Download"));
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
        if (makesSmaller(change)) {
            if (bytesToDownload(change.choice().smaller()) > 0) {
                long most = CutsceneConversion.neededWithDownload(there, change.choice().smaller());
                return free < 0 || free >= most ? Optional.empty() : Optional.of("They need up to " + StorageChoice.sizeRoundedUp(most)
                        + " free in the game's place while they are made, and there are " + StorageChoice.size(free) + ". About " + size(result(change.choice().smaller()))
                        + " stay taken in the end.");
            }
            long least = CutsceneConversion.needed(there, change.choice().smaller());
            return free < 0 || free >= least ? Optional.empty() : Optional.of(CutsceneConversion.noSpace(least, free));
        }
        long missing = missing(change.choice());
        long needed = missing + StorageChoice.MARGIN_BYTES - bytesGone(change.delete());
        if (missing == 0 || free < 0 || free >= needed) return Optional.empty();
        Language other = spoken.other();
        boolean otherCouldGo = !change.delete().contains(other) && there.languages().contains(other);
        return Optional.of("They need " + StorageChoice.sizeRoundedUp(needed) + " free in the game's place, and there are " + StorageChoice.size(free) + "."
                + (otherCouldGo ? " Deleting the " + other.label + " ones first would give " + freed(bytesGone(EnumSet.of(other))) + " back." : ""));
    }

    /** How large the originals of a choice are that aren't there. */
    public long missing(CutsceneChoice choice) {
        return choice.originals().stream().mapToLong(there::bytesMissing).sum();
    }

    /** The choice in a line, for a page that only names it. */
    public static String line(CutsceneChoice choice) {
        List<String> kinds = new ArrayList<>();
        if (choice.smaller() != null) kinds.add("smaller, in " + SmallerCutscenes.LANGUAGE.label);
        if (choice.fromPc()) kinds.add("from your PC, in " + SmallerCutscenes.LANGUAGE.label);
        if (!choice.originals().isEmpty()) kinds.add("original, in " + names(choice.originals()));
        return "Cutscenes: " + (kinds.isEmpty() ? "none" : String.join("; ", kinds)) + ".";
    }

    private long bytesThere(Set<Language> languages) {
        return languages.stream().mapToLong(there::bytesThere).sum();
    }

    /** The same with the smaller ones: what deleting all of these languages gives back. */
    private long bytesGone(Set<Language> languages) {
        return bytesThere(languages) + languages.stream().mapToLong(there::bytesSmaller).sum();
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
