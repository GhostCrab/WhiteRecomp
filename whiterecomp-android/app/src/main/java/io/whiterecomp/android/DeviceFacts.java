// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageManager;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.os.Build;
import android.util.Log;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.Readiness;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.function.Consumer;

/**
 * What the device says about itself, for the core's Readiness: the processor and the memory from Android, the Vulkan version its maker
 * declares, and the graphics processor's name from its OpenGL driver, which comes with the Vulkan one. Nothing of Vulkan is
 * called here: a driver that crashes would take the Launcher along. It takes a moment, with a part of the game there a long one, so
 * the pages have it looked up on a thread of its own ({@link #look}).
 */
final class DeviceFacts {
    private static String[] gpu; // (its name and its driver's version, which don't change)

    private DeviceFacts() {}

    /** @param then given the answer on the thread that draws */
    static void look(Activity a, DeviceStorage storage, Consumer<Readiness> then) {
        new Thread(() -> {
            Readiness found = readiness(a, storage);
            a.runOnUiThread(() -> then.accept(found));
        }, "device-facts").start();
    }

    /** Not for the thread that draws. */
    static Readiness readiness(Context context, DeviceStorage storage) {
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        context.getSystemService(ActivityManager.class).getMemoryInfo(memory);
        String[] graphics = gpu();
        return Readiness.look(new Readiness.Device(chip(), vulkan(context), graphics[0], graphics[1], memory.totalMem), storage, gameBytes(storage));
    }

    /** Android 11 and older name no processor: those devices' chips are older than any that is supported. */
    private static String chip() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || Build.UNKNOWN.equals(Build.SOC_MODEL) ? "" : Build.SOC_MODEL;
    }

    private static int vulkan(Context context) {
        for (FeatureInfo f : context.getPackageManager().getSystemAvailableFeatures()) {
            if (PackageManager.FEATURE_VULKAN_HARDWARE_VERSION.equals(f.name)) return f.version;
        }
        return 0;
    }

    /** Only while the game's place lacks the game: a download that isn't over. */
    private static long gameBytes(DeviceStorage storage) {
        GameFiles game = GameFiles.look(storage);
        if (game.state() != GameFiles.State.MISSING) return 0;
        try {
            return Folders.bytes(Paths.get(game.folder()));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's folder can't be measured", e);
            return 0;
        }
    }

    /** Empty texts when it doesn't say. The driver only answers a thread that has a drawing surface, here one of a single dot. */
    private static synchronized String[] gpu() {
        if (gpu != null) return gpu;
        gpu = new String[] {"", ""};
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return gpu;
        EGLConfig[] configs = new EGLConfig[1];
        int[] found = new int[1];
        EGL14.eglChooseConfig(display, new int[] {EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_RENDERABLE_TYPE,
                EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE}, 0, configs, 0, 1, found, 0);
        if (found[0] == 0) return gpu;
        EGLContext context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface dot = EGL14.eglCreatePbufferSurface(display, configs[0], new int[] {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
        if (EGL14.eglMakeCurrent(display, dot, dot, context)) {
            gpu = new String[] {said(GLES20.GL_RENDERER), said(GLES20.GL_VERSION)};
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
        }
        // (the display isn't ended: Android draws the Launcher itself through the same one)
        if (dot != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, dot);
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context);
        EGL14.eglReleaseThread();
        return gpu;
    }

    private static String said(int name) {
        String text = GLES20.glGetString(name);
        return text == null ? "" : text;
    }
}
