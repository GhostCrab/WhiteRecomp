// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: which page the Launcher shows when it is opened, made again by Android, or finds the device changed.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.LauncherPage.Kind;
import org.junit.jupiter.api.Test;

class LauncherPageTest {
    @Test
    void openedItShowsHome() {
        assertEquals(new LauncherPage(Kind.HOME, 0), LauncherPage.OPENED);
    }

    @Test
    void madeAgainItShowsThePageAndTabItHad() {
        for (Kind kind : Kind.values()) {
            if (kind == Kind.SHADERS_AT_PLAY) continue;
            LauncherPage page = new LauncherPage(kind, 2);
            assertEquals(page, LauncherPage.restored(page.kind().name(), page.tab()));
        }
    }

    /** That the game is to follow the shaders isn't kept, so the page that waits for them isn't either. */
    @Test
    void thePageThatPlayWaitsOnIsHomeAgain() {
        assertEquals(LauncherPage.OPENED, LauncherPage.restored(Kind.SHADERS_AT_PLAY.name(), 0));
    }

    @Test
    void aPageThatThisVersionOfTheAppLacksIsHome() {
        assertEquals(LauncherPage.OPENED, LauncherPage.restored("LATER", 1)); // (saved before an update of the App)
        assertEquals(LauncherPage.OPENED, LauncherPage.restored(null, 0));
        assertEquals(new LauncherPage(Kind.SETTINGS, 0), LauncherPage.restored("SETTINGS", -1));
    }

    @Test
    void whatIsOnTheDeviceRedrawsOnlyThePagesThatShowIt() {
        assertTrue(new LauncherPage(Kind.HOME, 0).redrawnWhenTheDeviceChanged());
        assertTrue(new LauncherPage(Kind.SETUP, 0).redrawnWhenTheDeviceChanged());
        assertFalse(new LauncherPage(Kind.SETTINGS, 0).redrawnWhenTheDeviceChanged()); // (the Player may be amid a choice)
        assertFalse(new LauncherPage(Kind.BUILDS, 0).redrawnWhenTheDeviceChanged());
    }

    @Test
    void broughtForwardThePagesWithPlacesAndSavesLookAgain() {
        assertTrue(new LauncherPage(Kind.SETUP, 0).isReadAgainInFront());
        assertTrue(LauncherPage.SAVES.isReadAgainInFront());
        assertTrue(LauncherPage.STORAGE.isReadAgainInFront());
        assertTrue(LauncherPage.CUTSCENES.isReadAgainInFront());
        assertFalse(new LauncherPage(Kind.SETTINGS, 0).isReadAgainInFront());
        assertFalse(LauncherPage.OPENED.isReadAgainInFront());
        assertFalse(new LauncherPage(Kind.BUILDS, LauncherPage.STORAGE.tab()).isReadAgainInFront());
    }
}
