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
 * What the Player wants of the game's cutscenes: the originals of one language or of both, or none. The download's record keeps it
 * in a line of its own (GameDownload). Before the languages were told apart that line said yes, for all of them, or no: both still mean that.
 *
 * @param originals the languages whose originals are wanted
 */
public record CutsceneChoice(Set<Language> originals) {
    public static final CutsceneChoice NONE = new CutsceneChoice(Collections.emptySet());
    static final CutsceneChoice BOTH = new CutsceneChoice(EnumSet.allOf(Language.class));

    public CutsceneChoice {
        Set<Language> copy = EnumSet.noneOf(Language.class); // (in one order, and nobody else's to change)
        copy.addAll(originals);
        originals = Collections.unmodifiableSet(copy);
    }

    public static CutsceneChoice original(Language language) {
        return new CutsceneChoice(EnumSet.of(language));
    }

    public CutsceneChoice with(Language language) {
        Set<Language> more = EnumSet.of(language);
        more.addAll(originals);
        return new CutsceneChoice(more);
    }

    public CutsceneChoice without(Language language) {
        return new CutsceneChoice(originals.stream().filter(l -> l != language).collect(Collectors.toSet()));
    }

    public boolean none() {
        return originals.isEmpty();
    }

    /** As the record has it. */
    String text() {
        return none() ? "no" : equals(BOTH) ? "yes" : names(originals);
    }

    /** What the record says; a word of a later App's counts as nothing, which fetches nothing and deletes nothing. */
    static CutsceneChoice parse(String text) {
        return text.equals("yes") ? BOTH : new CutsceneChoice(languages(text));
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
