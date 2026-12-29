// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * In the debug APK alone: makes cutscenes smaller by the request that lies in the App's private folder (SmallerService), started over adb with
 * the App in front: {@code am broadcast -n PACKAGE/io.whiterecomp.android.SmallerStart}, or with {@code --ez end true} ended where it is.
 */
public final class SmallerStart extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent.getBooleanExtra("end", false)) SmallerService.end(context);
        else if (!GameProcess.runsOrStarts(context)) SmallerService.run(context);
    }
}
