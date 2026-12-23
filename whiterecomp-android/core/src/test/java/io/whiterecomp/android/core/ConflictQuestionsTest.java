// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.whiterecomp.android.core.Conflict.Answer;
import io.whiterecomp.android.core.Conflict.Keep;
import io.whiterecomp.android.core.Conflict.Side;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** What the Player is asked before Play, and what is done of it. */
class ConflictQuestionsTest {
    private static final Conflict FIRST = conflict("ff13-00.dat");
    private static final Conflict SECOND = conflict("ff13-01.dat");
    private static final Conflict THIRD = conflict("ff13-02.dat");

    private static Conflict conflict(String save) {
        return new Conflict(save, new Side("a", SaveDescription.NONE, 1), new Side("b", SaveDescription.NONE, 2), List.of("ff13-03.dat", "ff13-05.dat"));
    }

    @Test
    void theyAreAskedOneAfterTheOther() {
        ConflictQuestions questions = new ConflictQuestions(List.of(FIRST, SECOND));
        assertEquals(FIRST, questions.next());
        assertEquals(1, questions.more());
        questions.answer(Keep.STEAMS);
        assertEquals(SECOND, questions.next());
        assertEquals(0, questions.more());
        questions.answer(Keep.HERE);

        assertNull(questions.next());
        assertEquals(List.of(new Answer(FIRST, Keep.STEAMS), new Answer(SECOND, Keep.HERE)), questions.answers());
    }

    @Test
    void decidingLaterLeavesAllThatRemainAndKeepsWhatWasAnswered() {
        ConflictQuestions questions = new ConflictQuestions(List.of(FIRST, SECOND, THIRD));
        questions.answer(Keep.HERE);
        questions.later();

        assertNull(questions.next());
        assertEquals(List.of(new Answer(FIRST, Keep.HERE)), questions.answers());
    }

    /** Each question says which number this device's would get, so two can't be promised the same. */
    @Test
    void ofSeveralWhereBothAreKeptEachGetsTheLowestNumberThatIsLeft() {
        ConflictQuestions questions = new ConflictQuestions(List.of(FIRST, SECOND, THIRD, FIRST));
        questions.answer(Keep.HERE);
        assertEquals("ff13-03.dat", questions.next().movesTo());
        questions.answer(Keep.BOTH);
        assertEquals("ff13-05.dat", questions.next().movesTo());
        questions.answer(Keep.BOTH);
        assertEquals("", questions.next().movesTo());

        assertEquals(List.of("ff13-03.dat", "ff13-03.dat", "ff13-05.dat"), questions.answers().stream().map(a -> a.shown().movesTo()).collect(Collectors.toList()));
    }

    @Test
    void withNoConflictNothingIsAsked() {
        ConflictQuestions questions = new ConflictQuestions(List.of());
        assertNull(questions.next());
        assertEquals(0, questions.more());
        assertEquals(List.of(), questions.answers());
    }
}
