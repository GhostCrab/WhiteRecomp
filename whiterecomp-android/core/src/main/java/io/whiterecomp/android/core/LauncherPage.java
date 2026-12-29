// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/**
 * Which page the Launcher shows, and the picked tab on one that has tabs. Every page can be drawn whatever is on the device,
 * so none has to be left because its reason has gone while the App was away: setup then shows the step that is due now,
 * or that it is done.
 */
public record LauncherPage(Kind kind, int tab) {
    public enum Kind { HOME, SETUP, SETTINGS, BUILDS, SHADERS_AT_PLAY }

    /** The page of a Launcher that was just opened. */
    public static final LauncherPage OPENED = new LauncherPage(Kind.HOME, 0);

    /** Settings, on its Storage tab. */
    public static final LauncherPage STORAGE = new LauncherPage(Kind.SETTINGS, 1);

    /** Settings, on its Steam tab. */
    public static final LauncherPage STEAM = new LauncherPage(Kind.SETTINGS, 2);

    /** Settings, on its Cutscenes tab. */
    public static final LauncherPage CUTSCENES = new LauncherPage(Kind.SETTINGS, 3);

    /** Settings, on its Saves tab. */
    public static final LauncherPage SAVES = new LauncherPage(Kind.SETTINGS, 4);

    /** Settings, on its Updates tab. */
    public static final LauncherPage UPDATES = new LauncherPage(Kind.SETTINGS, 5);

    /** Settings, on its Shaders tab. */
    public static final LauncherPage SHADERS = new LauncherPage(Kind.SETTINGS, 6);

    /** Settings, on its Mods tab. */
    public static final LauncherPage MODS = new LauncherPage(Kind.SETTINGS, 7);

    /** The progress of the shaders that Play waits for. */
    public static final LauncherPage SHADERS_AT_PLAY = new LauncherPage(Kind.SHADERS_AT_PLAY, 0);

    /** Builds, on its Now tab: how the last Build went. */
    public static final LauncherPage BUILD_NOW = new LauncherPage(Kind.BUILDS, 0);

    /**
     * The page of a Launcher that Android made again, after a rotation or after it had ended the App's process.
     *
     * @param kind the page's name as saved, perhaps by another version of the App; null when none was
     */
    public static LauncherPage restored(String kind, int tab) {
        for (Kind k : Kind.values()) {
            // (that the game is to follow isn't kept: the Player presses Play again)
            if (k.name().equals(kind) && k != Kind.SHADERS_AT_PLAY) return new LauncherPage(k, Math.max(0, tab));
        }
        return OPENED;
    }

    /** Whether the page is drawn anew when something on the device changed under it. */
    public boolean redrawnWhenTheDeviceChanged() {
        return kind == Kind.HOME || kind == Kind.SETUP;
    }

    /**
     * Whether the page is drawn anew when the Launcher comes forward: one that lists places for the game, since a card may have been put
     * in, or the Saves, since the game may have written one,
     * or the shaders or cutscenes, since what is done with them may have gone on.
     */
    public boolean isReadAgainInFront() {
        return kind == Kind.SETUP || equals(STORAGE) || equals(CUTSCENES) || equals(SAVES) || equals(SHADERS);
    }
}
