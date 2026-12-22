// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.os.Bundle;

/**
 * Nothing to see: it lies between the Launcher and the game, to be closed in the Launcher's place. When an Activity
 * crashes, Android also closes the one right below it in the same task, so that it can't start the crashing one again
 * (docs/android-constraints.md). That would be the Launcher, and the Player would land on the device's own home screen.
 *
 * Android makes it only when it comes to the front, which is when the game above it has ended: then it leaves too.
 */
public final class UnderGameActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        finish();
    }
}
