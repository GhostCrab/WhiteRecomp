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
 * What the Player wants of the game's cutscenes: the originals of one language or of both, the English ones smaller, or none. The download's record
 * keeps it in a line of its own (GameDownload). Before the languages were told apart that line said yes, for all of them, or no: both still
 * mean that.
 *
 * @param originals the languages whose originals are wanted; never the English ones beside {@code smaller}
 * @param smaller the quality of the smaller English ones; null where they aren't wanted
 */
public record CutsceneChoice(Set<Language> originals, SmallerLevel smaller) {
    public static final CutsceneChoice NONE = new CutsceneChoice(Collections.emptySet());
    private static final String SMALLER = "smaller:";
    static final CutsceneChoice BOTH = new CutsceneChoice(EnumSet.allOf(Language.class));

    public CutsceneChoice {
        Set<Language> copy = EnumSet.noneOf(Language.class); // (in one order, and nobody else's to change)
        copy.addAll(originals);
        if (smaller != null) copy.remove(SmallerCutscenes.LANGUAGE);
        originals = Collections.unmodifiableSet(copy);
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
        return new CutsceneChoice(more, language == SmallerCutscenes.LANGUAGE ? null : smaller);
    }

    public CutsceneChoice without(Language language) {
        return new CutsceneChoice(originals.stream().filter(l -> l != language).collect(Collectors.toSet()), smaller);
    }

    /** The English ones smaller, in that quality. */
    public CutsceneChoice made(SmallerLevel level) {
        return new CutsceneChoice(originals, level);
    }

    public boolean none() {
        return originals.isEmpty() && smaller == null;
    }

    /** As the record has it. */
    String text() {
        return none() ? "no" : equals(BOTH) ? "yes" : (names(originals) + (smaller == null ? "" : " " + SMALLER + smaller.word())).trim();
    }

    /** What the record says; a word of a later App's counts as nothing, which fetches nothing and deletes nothing. */
    static CutsceneChoice parse(String text) {
        if (text.equals("yes")) return BOTH;
        SmallerLevel level = null;
        for (String word : text.split(" ")) {
            if (word.startsWith(SMALLER)) level = SmallerLevel.of(word.substring(SMALLER.length()));
        }
        return new CutsceneChoice(languages(text), level);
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
