# SPDX-License-Identifier: GPL-3.0-or-later
# Code shrinking is off today (app/build.gradle); these rules keep what native code reaches by name if it is turned on.
# The stub game loader (src/main/jni/game_loader.c) calls these two of GameActivity through JNI.
-keep class io.whiterecomp.android.GameActivity {
    java.lang.String gameLibraryPath();
    void gameLibraryFailed(java.lang.String);
}
