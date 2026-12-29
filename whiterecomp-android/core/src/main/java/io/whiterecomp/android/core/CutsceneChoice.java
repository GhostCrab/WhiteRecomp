// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What the Player wants of the game's cutscenes: the originals of one language or of both, the English ones smaller (made here, or sent from
 * their PC), or none. The download's record
 * keeps it in a line of its own (GameDownload). Before the languages were told apart that line said yes, for all of them, or no: both still
 * mean that.
 *
 * @param originals the languages whose originals are wanted; never the English ones beside {@code smaller}
 * @param smaller the quality of the smaller English ones that are made here; null where they aren't wanted
 * @param fromPc a PC sends the smaller English ones (PcCutscenes): nothing is downloaded or made for them; never beside {@code smaller}
 */
public record CutsceneChoice(Set<Language> originals, SmallerLevel smaller, boolean fromPc) {
    public static final CutsceneChoice NONE = new CutsceneChoice(Collections.emptySet());
    private static final String SMALLER = "smaller:", FROM_PC = "from-pc";
    static final CutsceneChoice BOTH = new CutsceneChoice(EnumSet.allOf(Language.class));

    public CutsceneChoice {
        Set<Language> copy = EnumSet.noneOf(Language.class); // (in one order, and nobody else's to change)
        copy.addAll(originals);
        if (smaller != null) fromPc = false;
        if (smaller != null || fromPc) copy.remove(SmallerCutscenes.LANGUAGE);
        originals = Collections.unmodifiableSet(copy);
    }

    public CutsceneChoice(Set<Language> originals, SmallerLevel smaller) {
        this(originals, smaller, false);
    }

    public CutsceneChoice(Set<Language> originals) {
        this(originals, null);
    }

    public static CutsceneChoice original(Language language) {
        return new CutsceneChoice(EnumSet.of(language));
    }

    /** The originals of that language too, in place of its smaller ones. */
    public CutsceneChoice with(Language language) {
        Set<Language> more = EnumSet.of(language);
        more.addAll(originals);
        return language == SmallerCutscenes.LANGUAGE ? new CutsceneChoice(more) : new CutsceneChoice(more, smaller, fromPc);
    }

    /** None of that language any more, smaller ones neither. */
    public CutsceneChoice without(Language language) {
        Set<Language> others = originals.stream().filter(l -> l != language).collect(Collectors.toSet());
        return language == SmallerCutscenes.LANGUAGE ? new CutsceneChoice(others) : new CutsceneChoice(others, smaller, fromPc);
    }

    /** The English ones smaller, in that quality. */
    public CutsceneChoice made(SmallerLevel level) {
        return new CutsceneChoice(originals, level);
    }

    /** The English ones smaller, from the Player's PC. */
    public CutsceneChoice sent() {
        return new CutsceneChoice(originals, null, true);
    }

    /** Whether the English ones are to be smaller, wherever they come from: then their originals go, one by one. */
    public boolean wantsSmaller() {
        return smaller != null || fromPc;
    }

    public boolean none() {
        return originals.isEmpty() && !wantsSmaller();
    }

    /** As the record has it. */
    String text() {
        return none() ? "no" : equals(BOTH) ? "yes" : (names(originals) + (smaller == null ? "" : " " + SMALLER + smaller.word()) + (fromPc ? " " + FROM_PC : "")).trim();
    }

    /** What the record says; a word of a later App's counts as nothing, which fetches nothing and deletes nothing. */
    static CutsceneChoice parse(String text) {
        if (text.equals("yes")) return BOTH;
        SmallerLevel level = null;
        for (String word : text.split(" ")) {
            if (word.startsWith(SMALLER)) level = SmallerLevel.of(word.substring(SMALLER.length()));
        }
        return new CutsceneChoice(languages(text), level, Arrays.asList(text.split(" ")).contains(FROM_PC));
    }

    static String names(Set<Language> languages) {
        return languages.stream().map(language -> language.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(" "));
    }

    static Set<Language> languages(String names) {
        Set<Language> found = EnumSet.noneOf(Language.class);
        for (Language language : Language.values()) {
            if (Arrays.asList(names.split(" ")).contains(language.name().toLowerCase(Locale.ROOT))) found.add(language);
        }
        return found;
    }
}
