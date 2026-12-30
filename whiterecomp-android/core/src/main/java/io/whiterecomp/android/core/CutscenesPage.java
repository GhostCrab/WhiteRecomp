// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the Launcher says about the game's cutscenes and offers to do: Settings' Cutscenes page, setup's Download step, and the option for
 * the voices. Every row is a {@link Row}, and a press of one a {@link Change}, which the game's download carries out (GameDownload.change), but
 * for those that have cutscenes made smaller ({@link #makesSmaller}): that is CutsceneConversion's, with a download of the originals that aren't
 * there ({@link #toDownload}). Those that the Player sends from a PC are only waited for ({@link #awaits}); PcCutscenes takes them.
 *
 * <p>The choices are those of the language that is spoken. What was chosen for the other one stays, and has a row of its own ({@link #second}).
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
        for (Language language : offered) {
            if (wanted.originals().contains(language) || there.complete(language)) chosen.add(language);
        }
        CutsceneChoice choice = new CutsceneChoice(chosen, wanted.made(), wanted.sent());
        for (Language language : Language.values()) if (!offered.contains(language)) choice = choice.without(language);
        return new CutscenesPage(there, choice, offered.contains(spoken) ? spoken : spoken.other(), offered, false);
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
     * ones in the language of the voices, in the first quality that fits, else none.
     *
     * @param bytes how much of the game is in {@code folder} already, and {@code there} which cutscenes
     */
    public static CutsceneChoice pickedAtFirst(Optional<GameDownload> last, StorageChoice.Device device, String folder, long bytes, Cutscenes there, Language spoken) {
        if (last.isPresent()) return last.get().cutscenes();
        return Arrays.stream(SmallerLevel.values()).map(level -> CutsceneChoice.NONE.made(spoken, level)).filter(choice -> !StorageChoice.tooLittle(device, folder, choice, bytes, there).isPresent()).findFirst().orElse(CutsceneChoice.NONE);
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
        delete.removeIf(chosen::wantsSmaller); // (each goes once its smaller ones are there)
        return new Change(chosen, delete, null);
    }

    /** The whole download, for setup, and what comes after it. */
    public String withTheGame() {
        long download = StorageChoice.GAME_BYTES + missing(chosen), there = bytesThere(chosen.originals());
        String makes = "With the game's other files that makes ";
        if (chosen.makesSmaller()) {
            return makes + StorageChoice.sizeRoundedUp(download + bytesToDownload(chosen)) + " to download, and about "
                    + StorageChoice.sizeRoundedUp(download + there + result(chosen) + chosen.sent().stream().mapToLong(CutscenesPage::sentBytes).sum())
                    + " of space in the end. The cutscenes come last, once the game is Built and its shaders are prepared: making them smaller takes about " + time(framesToMake(chosen))
                    + " on top of their download. You can play by then: it waits meanwhile, and a cutscene that isn't there yet is skipped.";
        }
        return makes + StorageChoice.sizeRoundedUp(download) + " to download, and " + (there == 0 ? "as much" : StorageChoice.sizeRoundedUp(download + there) + " of") + " space."
                + (missing(chosen) > 0 ? " The cutscenes come last: the Build runs while the rest arrives, the shaders follow, and then you can play. The download waits while you play, and a cutscene that isn't there yet is skipped." : "")
                + (chosen.none() ? " You can still have the cutscenes later, on the Cutscenes page: from Steam, or from a PC that has the game, where WhiteRecomp Mod Sender makes them smaller and sends them here." : "")
                + (chosen.fromPc() ? " The cutscenes from your PC take about " + size(chosen.sent().stream().mapToLong(CutscenesPage::sentBytes).sum()) + " more." : "");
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
        return "About 25 minutes to download at 100 Mbit/s. The Build runs meanwhile, about 6 minutes on a Snapdragon 8 Gen 2, and the shaders after both take "
                + "about 10 minutes and 500 MB. Then you can play. The cutscenes don't hold that up: they take another half hour to download, after the rest of the game, and smaller ones about "
                + time(framesOfAll()) + " more to make.";
    }

    /** Of one language: they differ by a few. */
    private static long framesOfAll() {
        return Arrays.stream(Language.values()).mapToLong(language -> of(language).mapToLong(cutscene -> cutscene.scene().frames()).sum()).max().getAsLong();
    }

    /** What is wanted of a game that the App has no record of: what is there. */
    public static CutsceneChoice wantedBy(Optional<GameDownload> last, Cutscenes there) {
        return last.map(GameDownload::cutscenes).orElseGet(there::asChoice);
    }

    // ---- the rows

    /**
     * Original, Smaller in each quality, and None: whatever is chosen, each of the others can be had from there. Where all originals of the voices
     * are there and none are to be smaller, {@link #makeSmaller} is the way to Smaller, but in setup.
     */
    public List<Row> choices() {
        List<Row> rows = new ArrayList<>();
        CutsceneChoice originals = choosing(choice -> choice.with(spoken));
        boolean asIs = originals.equals(chosen) && missing(originals) == 0;
        rows.add(new Row("Original", "The game's own, in " + names(originals.originals()) + ". " + amounts(originals), !chosen.none() && !chosen.wantsSmaller() || chosen.originals().contains(spoken), asIs ? null : changing(originals)));
        if (setup || chosen.smaller(spoken) != null || !there.complete(spoken)) {
            for (SmallerLevel level : SmallerLevel.values()) {
                boolean picked = chosen.smaller(spoken) == level;
                rows.add(picked && !setup ? new Row(named("Smaller", level), smallerNow(spoken), true, null)
                        : new Row(named("Smaller", level), "Made anew on this device, one file after the other. " + amountsMade(spoken, level), picked, changing(choosing(choice -> choice.made(spoken, level)))));
            }
        }
        fromPc().ifPresent(rows::add);
        long gone = bytesGone(offered);
        rows.add(new Row("None", "The game goes on where a cutscene would be. " + (gone > 0 ? "Gives " + freed(gone) + " back." : "Nothing to download, and no space taken."),
                chosen.none(), chosen.none() && gone == 0 ? null : new Change(CutsceneChoice.NONE, offered, null)));
        return Collections.unmodifiableList(rows);
    }

    /**
     * The language that isn't spoken, on or off; empty where none are wanted, or without a second language. A press gets them as those of the
     * voices are: originals, or smaller ones in the same way.
     */
    public Optional<Row> second() {
        Language other = spoken.other();
        if (chosen.none() || !offered.contains(other)) return Optional.empty();
        boolean on = chosen.wants(other);
        CutsceneChoice with = on ? chosen : chosen.alike(other);
        String note = on && !setup && chosen.wantsSmaller(other) ? smallerNow(other) : with.smaller(other) != null ? amountsMade(other, with.smaller(other))
                : with.fromPc(other) ? amountsSent(other) : amounts(CutsceneChoice.original(other));
        return Optional.of(new Row(other.label + " cutscenes too", "For when you switch the voices. " + note, on,
                on ? new Change(chosen.without(other), EnumSet.of(other), null) : new Change(with, EnumSet.noneOf(Language.class), null)));
    }

    /** The choice with that for the voices. In setup, where nothing is begun, a second language that is picked too follows it. */
    private CutsceneChoice choosing(UnaryOperator<CutsceneChoice> forTheVoices) {
        CutsceneChoice choice = forTheVoices.apply(chosen);
        Language other = spoken.other();
        return setup && chosen.wants(spoken) && chosen.wants(other) ? choice.without(other).alike(other) : choice;
    }

    /** Nothing goes by it at once. */
    private Change changing(CutsceneChoice choice) {
        // (the voices were switched: the cutscenes of the ones before may have had their time)
        boolean switched = !chosen.wants(spoken) && there.languages().contains(spoken.other());
        return new Change(choice, EnumSet.noneOf(Language.class), switched ? spoken.other() : null);
    }

    private String amountsMade(Language language, SmallerLevel level) {
        CutsceneChoice made = CutsceneChoice.NONE.made(language, level);
        return "To download: " + orNothing(bytesToDownload(made)) + ". Space: about " + size(result(made)) + ".";
    }

    private static String amountsSent(Language language) {
        return "Nothing to download. Space: about " + size(sentBytes(language)) + ".";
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

    private static long sentBytes(Language language) {
        return (long) (SENT * Cutscenes.bytes(language));
    }

    /** Beside the other choices; empty where all are made here already. */
    private Optional<Row> fromPc() {
        if (chosen.smaller(spoken) != null && !setup && !leftToMake(spoken)) return Optional.empty();
        boolean picked = chosen.fromPc(spoken);
        String note = picked ? smallerNow(spoken) : "Made smaller by WhiteRecomp for Windows. " + amountsSent(spoken);
        return Optional.of(new Row(FROM_PC, note, picked, picked ? null : changing(choosing(choice -> choice.sent(spoken)))));
    }

    /** Whether the change is that one: nothing is downloaded or deleted for it, until a PC sends them. */
    public boolean awaits(Change change) {
        return !awaiting(change).isEmpty();
    }

    private Set<Language> awaiting(Change change) {
        return those(language -> !chosen.fromPc(language) && change.choice().fromPc(language));
    }

    private static Set<Language> those(Predicate<Language> which) {
        Set<Language> all = EnumSet.allOf(Language.class);
        all.removeIf(which.negate());
        return all;
    }

    /** What the page that waits for a PC says that it is for. */
    public static String receives(CutsceneChoice wanted) {
        Set<Language> languages = those(wanted::wantsSmaller);
        return "For the " + (languages.isEmpty() ? "" : names(languages) + " ") + "cutscenes that your PC makes smaller.";
    }

    /** For Home, while a PC is to send that language's and some haven't come; empty otherwise. */
    static Optional<String> awaited(Cutscenes there, Language language) {
        Cutscenes.Count n = there.count(language);
        return n.smaller() == n.all() ? Optional.empty()
                : Optional.of(n.smaller() + " of " + n.all() + " have come from your PC.");
    }

    // ---- smaller ones

    /** About how many seconds of a cutscene are made in one: 28.3 s took 11.8 on the Nova (ticket 81). */
    private static final double SPEED = 2.4;

    /** How large the originals are that have to be downloaded to have all smaller. A part of one that is there already isn't counted off. */
    private long bytesToDownload(CutsceneChoice choice) {
        return there.toDownload(choice).stream().mapToLong(Cutscenes.Original::bytes).sum();
    }

    /** About how large those of the choice are that are made here, once all are. */
    private long result(CutsceneChoice choice) {
        return choice.made().entrySet().stream().mapToLong(e -> of(e.getKey()).filter(cutscene -> there.smaller().has(cutscene, e.getValue())).mapToLong(there.smaller()::bytes).sum()
                + e.getValue().usualBytes(framesToMake(e.getKey(), e.getValue()))).sum();
    }

    private static Stream<SmallerCutscenes.Cutscene> of(Language language) {
        return Cutscenes.ALL.stream().filter(file -> file.language() == language).flatMap(file -> SmallerCutscenes.of(file).stream());
    }

    /** To have the originals of the voices made smaller where all of them are there, a row for each quality; none once it was asked for. */
    public List<Row> makeSmaller() {
        List<Row> rows = new ArrayList<>();
        if (chosen.smaller(spoken) != null || !there.complete(spoken)) return rows;
        for (SmallerLevel level : SmallerLevel.values()) {
            rows.add(new Row(named("Make smaller", level), "Made anew on this device: about " + size(result(CutsceneChoice.NONE.made(spoken, level))) + " in place of "
                    + size(there.bytesThere(spoken)) + ".", false, changing(chosen.made(spoken, level))));
        }
        return rows;
    }

    /** The rest of what was chosen, for a game with smaller ones of which this App has no record. */
    public Change theRest() {
        return new Change(chosen, EnumSet.noneOf(Language.class), null);
    }

    /** Whether the change is one of those: the originals go one by one, once each is made. */
    public boolean makesSmaller(Change change) {
        return beginning(change).makesSmaller();
    }

    /** What the change has made smaller that wasn't asked for before, or that is gone on with: a choice of those languages alone. */
    private CutsceneChoice beginning(Change change) {
        boolean rest = change.equals(theRest());
        CutsceneChoice begins = CutsceneChoice.NONE;
        for (Language language : change.choice().made().keySet()) {
            SmallerLevel level = change.choice().smaller(language);
            if (chosen.smaller(language) != level || rest && leftToMake(language)) begins = begins.made(language, level);
        }
        return begins;
    }

    /** The languages of which originals are downloaded for that. */
    public Set<Language> fromSteam(Change change) {
        Set<Language> languages = EnumSet.noneOf(Language.class);
        there.toDownload(beginning(change)).forEach(file -> languages.add(file.language()));
        return languages;
    }

    /** How much a change that is said yes to downloads. */
    public long toDownload(Change change) {
        return missing(change.choice()) + bytesToDownload(beginning(change));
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

    /** Before they can be made with a game library that can't; empty where nothing is to be made. */
    public Optional<String> needsBuild() {
        return makeSmaller().isEmpty() && !leftToMake() ? Optional.empty() : Optional.of(NEEDS_BUILD);
    }

    /** Whether smaller ones are wanted that aren't there yet: made from originals that are, or that have to be downloaded. */
    public boolean leftToMake() {
        return Arrays.stream(Language.values()).anyMatch(this::leftToMake);
    }

    private boolean leftToMake(Language language) {
        SmallerLevel level = chosen.smaller(language);
        return level != null && (there.present().contains(language) || !there.toDownload(CutsceneChoice.NONE.made(language, level)).isEmpty());
    }

    public static final String NEEDS_BUILD = "The game has to be Built again before its cutscenes can be made smaller. The Builds page does that.";

    /**
     * Those that couldn't be made, by name; empty when there are none.
     *
     * @param names of their MP4s (CutsceneConversion.givenUp)
     */
    public static Optional<String> givenUp(List<String> names) {
        List<String> labels = Cutscenes.ALL.stream().flatMap(file -> SmallerCutscenes.of(file).stream())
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

    private String smallerNow(Language language) {
        Cutscenes.Count n = there.count(language);
        return n.smaller() + " of " + n.all() + " are smaller." + (n.original() == 0 ? "" : " " + n.original() + (n.original() == 1 ? " plays from its original." : " play from their originals."))
                + (n.missing() == 0 ? "" : " " + n.missing() + (n.missing() == 1 ? " isn't there and is skipped." : " aren't there and are skipped."))
                + inTheOtherQuality(language)
                + " Space: " + size(there.bytesSmaller(language) + there.bytesThere(language)) + ".";
    }

    private String inTheOtherQuality(Language language) {
        long n = chosen.smaller(language) == null ? 0 : inAnother(language, chosen.smaller(language));
        return n == 0 ? "" : " " + n + (n == 1 ? " is in the other quality until it is made anew." : " are in the other quality until they are made anew.");
    }

    /** How many smaller ones are there in another quality. */
    private long inAnother(Language language, SmallerLevel level) {
        return of(language).filter(cutscene -> there.smaller().has(cutscene) && !there.smaller().has(cutscene, level)).count();
    }

    /** Of the cutscenes that aren't smaller yet, in that quality. */
    private long framesToMake(Language language, SmallerLevel level) {
        return of(language).filter(cutscene -> !there.smaller().has(cutscene, level)).mapToLong(cutscene -> cutscene.scene().frames()).sum();
    }

    /** Of all that the choice has made here. */
    private long framesToMake(CutsceneChoice choice) {
        return choice.made().entrySet().stream().mapToLong(e -> framesToMake(e.getKey(), e.getValue())).sum();
    }

    /** About how long it takes to make so many. */
    private static String time(long frames) {
        long minutes = (long) (SmallerLevel.seconds(frames) / SPEED / 60) + 1;
        return minutes < 60 ? minutes + " min" : (minutes + 59) / 60 + " hours";
    }

    /** @param begins what is made of it now ({@link #beginning}) */
    private Question smallerQuestion(CutsceneChoice begins) {
        long gone = begins.made().entrySet().stream().mapToLong(e -> there.bytesThere(e.getKey()) - e.getValue().usualBytes(framesToMake(e.getKey(), e.getValue()))).sum();
        String time = time(framesToMake(begins));
        String language = names(begins.made().keySet());
        long download = bytesToDownload(begins);
        if (begins.made().entrySet().stream().anyMatch(e -> inAnother(e.getKey(), e.getValue()) > 0)) {
            return new Question("Make them anew in the other quality?", (download == 0 ? "The originals for that are still here. "
                    : "They are made from the originals again: " + size(download) + " to download, one file after the other. ")
                    + "About " + size(result(begins)) + " are taken in the game's place in the end. Making them takes about " + time + (download == 0 ? "" : " on top of the download")
                    + ". The ones that are here play until each is replaced. You can play at any time: it waits then.", download == 0 ? "Make them" : "Download");
        }
        if (download > 0) {
            return new Question("Get the " + language + " cutscenes smaller?", size(download) + " to download, one file after the other, and about " + size(result(begins))
                    + " in the game's place in the end. Making them smaller takes about " + time + " on top of the download. Each original is deleted once its smaller one is made and "
                    + "checked. You can play at any time: it waits then, and a cutscene that isn't there yet is skipped.", "Download");
        }
        return new Question("Make the " + language + " cutscenes smaller?", "This gives about " + freed(gone) + " back and takes about " + time + ". Each original is deleted once its smaller one is made and checked. "
                + "To have the originals again, they are downloaded again. You can play at any time: it waits then.", "Make smaller");
    }

    // ---- the voices

    /** That the game skips its cutscenes, since only those of other voices are there; empty when it doesn't, or when none are wanted. */
    public Optional<String> notInTheVoices() {
        if (chosen.none() || there.plays(spoken) || chosen.wantsSmaller(spoken)) return Optional.empty();
        return Optional.of((there.present().contains(spoken) ? "Some of the " : "The ") + spoken.label + " cutscenes aren't on this device. The game goes on where one of them would be.");
    }

    /** What the press that gets them says. */
    public String getThem() {
        return "Get the " + spoken.label + " cutscenes";
    }

    /** What that press asks for: they come as those of the other voices did. */
    public Change gettingThem() {
        return changing(chosen.alike(spoken));
    }

    /** The question after that: whether those of the voices before can go. Empty when they are gone, or spoken again. */
    public Optional<Change> afterwards(Optional<Language> asked) {
        return asked.filter(language -> language != spoken && there.plays(spoken) && there.languages().contains(language))
                .map(language -> new Change(chosen.without(language), EnumSet.of(language), null));
    }

    // ---- before anything is done

    /** What the Player says yes to first; empty for a change that neither downloads nor deletes anything. */
    public Optional<Question> question(Change change) {
        if (makesSmaller(change)) return Optional.of(smallerQuestion(beginning(change)));
        long originals = bytesThere(awaiting(change));
        if (originals > 0) {
            return Optional.of(new Question("Send them in place of the originals?", "Each " + names(awaiting(change)) + " original on this device, " + size(originals) + " together, is deleted once all of its smaller "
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
        Language other = spoken.other();
        boolean otherCouldGo = !change.delete().contains(other) && there.languages().contains(other);
        if (makesSmaller(change)) {
            CutsceneChoice begins = beginning(change);
            if (bytesToDownload(begins) > 0) {
                long most = CutsceneConversion.neededWithDownload(there, change.choice());
                return free < 0 || free >= most ? Optional.empty() : Optional.of("They need up to " + StorageChoice.needed(most)
                        + " free in the game's place while they are made, and there are " + StorageChoice.size(free) + ". About " + size(result(begins))
                        + " stay taken in the end." + (begins.smaller(other) == null && otherCouldGo ? deletingTheOther() : ""));
            }
            long least = CutsceneConversion.needed(there, change.choice());
            return free < 0 || free >= least ? Optional.empty() : Optional.of(CutsceneConversion.noSpace(least, free));
        }
        long missing = missing(change.choice());
        long needed = missing + StorageChoice.MARGIN_BYTES - bytesGone(change.delete());
        if (missing == 0 || free < 0 || free >= needed) return Optional.empty();
        return Optional.of("They need " + StorageChoice.needed(needed) + " free in the game's place, and there are " + StorageChoice.size(free) + "."
                + (otherCouldGo ? deletingTheOther() : ""));
    }

    private String deletingTheOther() {
        return " Deleting the " + spoken.other().label + " ones first would give " + freed(bytesGone(EnumSet.of(spoken.other()))) + " back.";
    }

    /** How large the originals of a choice are that aren't there. */
    public long missing(CutsceneChoice choice) {
        return choice.originals().stream().mapToLong(there::bytesMissing).sum();
    }

    /** The choice in a line, for a page that only names it. */
    public static String line(CutsceneChoice choice) {
        List<String> kinds = new ArrayList<>();
        if (choice.makesSmaller()) kinds.add("smaller, in " + names(choice.made().keySet()));
        if (choice.fromPc()) kinds.add("from your PC, in " + names(choice.sent()));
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
