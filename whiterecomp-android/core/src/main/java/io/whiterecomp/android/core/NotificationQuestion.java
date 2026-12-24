// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/**
 * Whether the Player is asked to allow notifications, which Android shows a dialog for (the app's Notifications.java). Once for all the
 * places that ask: the first step of setup, and, on a device that was set up without having been asked, a press that starts a Build or a
 * preparing of shaders. Never at Play, where nobody expects it (the owner's decision, 2026-12-24).
 */
public final class NotificationQuestion {
    private NotificationQuestion() {}

    /**
     * @param androidVersion the device's API level; before Android 13 (33) there is no such question
     * @param askedBefore the mark that it was asked once
     * @param allowed notifications are allowed already
     */
    public static boolean asks(int androidVersion, boolean askedBefore, boolean allowed) {
        return androidVersion >= 33 && !askedBefore && !allowed;
    }
}
