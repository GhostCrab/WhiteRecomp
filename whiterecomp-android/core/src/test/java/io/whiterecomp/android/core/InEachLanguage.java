// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A test of the cutscenes that is run once for each language of the voices ({@code @ParameterizedClass}, {@code @EnumSource(Language.class)}). Both
 * have the same files with as many cutscenes, under names and at places of their own: what a test expects is written with the English ones, and
 * {@link #in} says it of the language.
 */
abstract class InEachLanguage {
    final Language language;

    InEachLanguage(Language language) {
        this.language = language;
    }

    static Original file(Language language, String number) {
        return Cutscenes.ALL.stream().filter(f -> f.language() == language && f.number().equals(number)).findFirst().orElseThrow();
    }

    final Original file(String number) {
        return file(language, number);
    }

    /** All files of the language. */
    final Original[] originals() {
        return Cutscenes.ALL.stream().filter(f -> f.language() == language).toArray(Original[]::new);
    }

    /**
     * The text with the names and words of the language: files, places in them, what a record has, and "English" and "Japanese" the other way round.
     */
    final String in(String english) {
        if (language == Language.ENGLISH) return english;
        String text = english;
        for (Original file : Cutscenes.ALL) {
            if (file.language() != Language.ENGLISH || !text.contains(file.label())) continue;
            List<SmallerCutscenes.Cutscene> cutscenes = SmallerCutscenes.of(file), others = SmallerCutscenes.of(file(file.number()));
            for (int i = 1; i < cutscenes.size(); i++) text = text.replace("" + cutscenes.get(i).scene().place(), "" + others.get(i).scene().place());
        }
        for (String[] both : new String[][] {{"English", "Japanese"}, {"english", "japanese"}}) {
            text = text.replace(both[0], "\0").replace(both[1], both[0]).replace("\0", both[1]).replace(both[1] + " and " + both[0], both[0] + " and " + both[1]);
        }
        return text.replaceAll("(z\\d{3})_us", "$1").replaceAll("smaller:(good|smallest)", "smaller-japanese:$1").replace("from-pc", "from-pc-japanese").replace("from steam\n", "from steam-japanese\n");
    }

    final List<String> in(List<String> english) {
        return english.stream().map(this::in).collect(Collectors.toList());
    }
}
