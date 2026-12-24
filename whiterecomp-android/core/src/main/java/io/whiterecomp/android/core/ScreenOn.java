// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/**
 * Whether the screen is kept on while the Launcher is in front, by what runs: a Build with the step before it, and a preparing of shaders, so
 * that the handheld can be put down from the Build to "Ready to play" (the owner's decision, 2026-12-24). The shaders can only begin with
 * the App in front. Not while either waits: for a charger, or the shaders for the Player to come back.
 */
public final class ScreenOn {
    private ScreenOn() {}

    /**
     * @param prepareStep setup's Prepare step runs, which the Build follows, and asks nothing
     * @param build a Build runs, and {@code buildPaused} it waits for a charger
     * @param shaders shaders are being prepared, and {@code stage} is where that is; null before it has said
     */
    public static boolean stays(boolean prepareStep, boolean build, boolean buildPaused, boolean shaders, ShaderPreparation.Stage stage) {
        return prepareStep || build && !buildPaused
                || shaders && stage != ShaderPreparation.Stage.PAUSED && stage != ShaderPreparation.Stage.WAITING;
    }
}
