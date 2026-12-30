// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What the Player wants of the game's cutscenes, for each language by itself: its originals, smaller ones that are made here, smaller ones that
 * their PC sends, or none. The download's record keeps it in a line of its own (GameDownload). Before the languages were told apart that line
 * said yes, for all originals, or no: both still mean that.
 *
 * @param originals the languages whose originals are wanted; none that is in one of the others
 * @param made the languages whose smaller ones are made here, each with its quality
 * @param sent the languages whose smaller ones a PC sends (PcCutscenes): nothing is downloaded or made for them; none that is in {@code made}
 */
public record CutsceneChoice(Set<Language> originals, Map<Language, SmallerLevel> made, Set<Language> sent) {
    public static final CutsceneChoice NONE = new CutsceneChoice(Collections.emptySet());
    static final CutsceneChoice BOTH = new CutsceneChoice(EnumSet.allOf(Language.class));
    private static final String SMALLER = "smaller", FROM_PC = "from-pc";

    public CutsceneChoice {
        Map<Language, SmallerLevel> levels = new EnumMap<>(Language.class); // (each in one order, and nobody else's to change)
        levels.putAll(made);
        Set<Language> pcs = EnumSet.noneOf(Language.class);
        pcs.addAll(sent);
        pcs.removeAll(levels.keySet());
        Set<Language> whole = EnumSet.noneOf(Language.class);
        whole.addAll(originals);
        whole.removeAll(levels.keySet());
        whole.removeAll(pcs);
        originals = Collections.unmodifiableSet(whole);
        made = Collections.unmodifiableMap(levels);
        sent = Collections.unmodifiableSet(pcs);
    }

    public CutsceneChoice(Set<Language> originals) {
        this(originals, Collections.emptyMap(), Collections.emptySet());
    }

    public static CutsceneChoice original(Language language) {
        return NONE.with(language);
    }

    /** The originals of that language too, in place of its smaller ones. */
    public CutsceneChoice with(Language language) {
        CutsceneChoice others = without(language);
        Set<Language> more = EnumSet.of(language);
        more.addAll(others.originals);
        return new CutsceneChoice(more, others.made, others.sent);
    }

    /** None of that language any more, smaller ones neither. */
    public CutsceneChoice without(Language language) {
        Map<Language, SmallerLevel> levels = new EnumMap<>(Language.class);
        levels.putAll(made);
        levels.remove(language);
        return new CutsceneChoice(others(originals, language), levels, others(sent, language));
    }

    private static Set<Language> others(Set<Language> languages, Language language) {
        return languages.stream().filter(l -> l != language).collect(Collectors.toSet());
    }

    /** Those of that language smaller, in that quality. */
    public CutsceneChoice made(Language language, SmallerLevel level) {
        CutsceneChoice others = without(language);
        Map<Language, SmallerLevel> levels = new EnumMap<>(Language.class);
        levels.putAll(others.made);
        levels.put(language, level);
        return new CutsceneChoice(others.originals, levels, others.sent);
    }

    /** Those of that language smaller, from the Player's PC. */
    public CutsceneChoice sent(Language language) {
        CutsceneChoice others = without(language);
        Set<Language> pcs = EnumSet.of(language);
        pcs.addAll(others.sent);
        return new CutsceneChoice(others.originals, others.made, pcs);
    }

    /** That language's the way the other's are chosen: its originals, smaller in the same quality, or from the PC. Originals where the other has none. */
    CutsceneChoice alike(Language language) {
        Language other = language.other();
        return made.containsKey(other) ? made(language, made.get(other)) : sent.contains(other) ? sent(language) : with(language);
    }

    /** The quality of that language's smaller ones that are made here; null where they aren't wanted. */
    public SmallerLevel smaller(Language language) {
        return made.get(language);
    }

    /** Whether any are to be made smaller here. */
    public boolean makesSmaller() {
        return !made.isEmpty();
    }

    /** Whether a PC is to send any. */
    public boolean fromPc() {
        return !sent.isEmpty();
    }

    public boolean fromPc(Language language) {
        return sent.contains(language);
    }

    /** Whether that language's are to be smaller, wherever they come from: then their originals go, one by one. */
    public boolean wantsSmaller(Language language) {
        return made.containsKey(language) || sent.contains(language);
    }

    public boolean wantsSmaller() {
        return makesSmaller() || fromPc();
    }

    /** Whether anything of that language is wanted. */
    public boolean wants(Language language) {
        return originals.contains(language) || wantsSmaller(language);
    }

    public boolean none() {
        return originals.isEmpty() && !wantsSmaller();
    }

    /** As the record has it: a word for each language that is wanted. That of the smaller English ones is from before there were Japanese ones. */
    String text() {
        if (none()) return "no";
        if (equals(BOTH)) return "yes";
        StringBuilder text = new StringBuilder(names(originals));
        made.forEach((language, level) -> text.append(' ').append(word(SMALLER, language)).append(':').append(level.word()));
        sent.forEach(language -> text.append(' ').append(word(FROM_PC, language)));
        return text.toString().trim();
    }

    /** What the record says; a word of a later App's counts as nothing, which fetches nothing and deletes nothing. */
    static CutsceneChoice parse(String text) {
        if (text.equals("yes")) return BOTH;
        Map<Language, SmallerLevel> levels = new EnumMap<>(Language.class);
        Set<Language> pcs = EnumSet.noneOf(Language.class);
        for (String word : text.split(" ")) {
            for (Language language : Language.values()) {
                String smaller = word(SMALLER, language) + ":";
                if (word.startsWith(smaller)) levels.put(language, SmallerLevel.of(word.substring(smaller.length())));
                if (word.equals(word(FROM_PC, language))) pcs.add(language);
            }
        }
        return new CutsceneChoice(languages(text), levels, pcs);
    }

    /** That word for a language, in a record. */
    static String word(String word, Language language) {
        return language == Language.ENGLISH ? word : word + "-" + names(EnumSet.of(language));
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
