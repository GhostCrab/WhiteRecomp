// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Conflict.Answer;
import io.whiterecomp.android.core.Conflict.Keep;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * The questions about a Sync's Conflicts, one after the other. The answers are collected, so that the Player waits for Steam once and
 * not after each: CloudSync.settle takes them together.
 */
public final class ConflictQuestions {
    private final Deque<Conflict> left;
    private final List<Answer> answers = new ArrayList<>();

    public ConflictQuestions(List<Conflict> conflicts) {
        left = new ArrayDeque<>(conflicts);
    }

    /** The one to ask about now; null when there is none left. */
    public Conflict next() {
        return left.peek();
    }

    /** How many more there are after {@link #next}. */
    public int more() {
        return Math.max(0, left.size() - 1);
    }

    /** About {@link #next}. The number that one moves to is no longer free for the others. */
    public void answer(Keep keep) {
        Conflict answered = left.remove();
        answers.add(new Answer(answered, keep));
        if (keep != Keep.BOTH) return;
        List<Conflict> others = new ArrayList<>(left);
        left.clear();
        for (Conflict c : others) left.add(c.without(answered.movesTo()));
    }

    /** That one and all that remain wait, on both sides as they are. The answers given so far hold. */
    public void later() {
        left.clear();
    }

    public List<Answer> answers() {
        return new ArrayList<>(answers);
    }
}
