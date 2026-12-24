// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;

/**
 * Nothing but a tie: in the process ":shaders", bound by the Launcher's process while that one compiles (ShaderProcess), so that Android
 * counts it with the work that it does for the App.
 */
public final class ShaderKeepService extends Service {
    @Override
    public IBinder onBind(Intent intent) {
        return new Binder();
    }
}
