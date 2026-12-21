# SPDX-License-Identifier: GPL-3.0-or-later
# The stub game loader (game_loader.c), the APK's only native library: libgameloader.so, which GameActivity's
# manifest entry names (android.app.lib_name). Built by the NDK's ndk-build through Gradle (app/build.gradle).
LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := gameloader
LOCAL_SRC_FILES := game_loader.c
LOCAL_CFLAGS := -Wall -Wextra -Werror
LOCAL_LDLIBS := -landroid -llog
# (16 KB pages, as Android 15+ devices with 16 KB pages require: docs/android-constraints.md)
LOCAL_LDFLAGS := -Wl,-z,max-page-size=16384
include $(BUILD_SHARED_LIBRARY)
