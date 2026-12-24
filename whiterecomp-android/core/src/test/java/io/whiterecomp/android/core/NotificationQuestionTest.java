// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: when Android's question about notifications is put.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NotificationQuestionTest {
    @Test
    void onceFromAndroid13OnAndOnlyWhileTheyAreNotAllowed() {
        assertTrue(NotificationQuestion.asks(33, false, false));
        assertTrue(NotificationQuestion.asks(36, false, false));
        assertFalse(NotificationQuestion.asks(32, false, false));
        assertFalse(NotificationQuestion.asks(33, true, false)); // (refused or put away: not again)
        assertFalse(NotificationQuestion.asks(33, false, true));
    }
}
