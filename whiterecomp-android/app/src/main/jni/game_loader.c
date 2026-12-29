// SPDX-License-Identifier: GPL-3.0-or-later
// The stub game loader: the APK's only native library (libgameloader.so, Android.mk). NativeActivity loads just the
// library its manifest entry names, and only from the APK, but the game library is Built on the device into the
// App's private folder. So GameActivity (java/.../GameActivity.java) names this stub, and its startup entry loads the
// real game library from there and calls the game's own entry with the same arguments. From then on NativeActivity
// talks to the game through the callbacks the game's glue sets in the ANativeActivity, as if it had loaded the game
// itself. The game library is Upstream's libmain.so, linked to keep its glue's ANativeActivity_onCreate and to leave
// nothing undefined (docs/upstream-touchpoints.md, "Game library entry"), so it loads on its own.
//
// Nothing here is unloaded: NativeActivity never dlcloses the library it loaded, and the game stays loaded for the
// life of the ":game" process, as in Upstream's APK.
#include <android/log.h>
#include <android/native_activity.h>
#include <dlfcn.h>
#include <jni.h>
#include <stdlib.h>
#include <string.h>

#define TAG "WhiteRecomp"

typedef void (*Native_Activity_Entry)(ANativeActivity *activity, void *saved_state, size_t saved_state_size);
typedef void (*Dock_Start)(ANativeActivity *activity);
typedef void (*Prepare_Start)(const char *files);
typedef const char *(*Smaller_Start)(const char *request);

// The game library's path from GameActivity.gameLibraryPath() (the core's GameLibrary decides it), malloc'd; NULL
// when there is none. activity->clazz is the GameActivity object itself (the NDK's name for it is historical).
static char *game_library_path(ANativeActivity *activity) {
	JNIEnv *env = activity->env;
	jclass cls = (*env)->GetObjectClass(env, activity->clazz);
	jmethodID method = (*env)->GetMethodID(env, cls, "gameLibraryPath", "()Ljava/lang/String;");
	(*env)->DeleteLocalRef(env, cls);
	if (method == NULL) {
		(*env)->ExceptionClear(env);
		__android_log_print(ANDROID_LOG_ERROR, TAG, "the game Activity has no gameLibraryPath() for the stub loader");
		return NULL;
	}
	jstring jpath = (jstring)(*env)->CallObjectMethod(env, activity->clazz, method);
	if ((*env)->ExceptionCheck(env)) {
		(*env)->ExceptionDescribe(env);
		(*env)->ExceptionClear(env);
		return NULL;
	}
	if (jpath == NULL) return NULL;
	const char *chars = (*env)->GetStringUTFChars(env, jpath, NULL);
	char *path = NULL;
	if (chars != NULL) {
		path = strdup(chars);
		(*env)->ReleaseStringUTFChars(env, jpath, chars);
	} else {
		(*env)->ExceptionClear(env); // (an OutOfMemoryError: left pending, the next JNI call would abort)
	}
	(*env)->DeleteLocalRef(env, jpath);
	return path;
}

// Logs why the game library can't be started and tells GameActivity.gameLibraryFailed(), which keeps it for Home to show.
static void library_failed(ANativeActivity *activity, const char *path, const char *reason) {
	JNIEnv *env = activity->env;
	__android_log_print(ANDROID_LOG_ERROR, TAG, "cannot load the game library %s: %s", path, reason);
	jclass cls = (*env)->GetObjectClass(env, activity->clazz);
	jmethodID method = (*env)->GetMethodID(env, cls, "gameLibraryFailed", "(Ljava/lang/String;)V");
	(*env)->DeleteLocalRef(env, cls);
	jstring jreason = method == NULL ? NULL : (*env)->NewStringUTF(env, reason);
	if (jreason != NULL) {
		(*env)->CallVoidMethod(env, activity->clazz, method, jreason);
		(*env)->DeleteLocalRef(env, jreason);
	}
	if ((*env)->ExceptionCheck(env)) { // (left pending, the next JNI call would abort)
		(*env)->ExceptionDescribe(env);
		(*env)->ExceptionClear(env);
	}
}

// SmallerService's: the game library in the mode that makes cutscenes smaller (game-hooks/smaller.c), with no Activity at all. NULL when it
// has begun, on a thread of its own; else why it hasn't.
JNIEXPORT jstring JNICALL Java_io_whiterecomp_android_SmallerService_start(JNIEnv *env, jclass cls, jstring library, jstring request) {
	(void)cls;
	const char *path = (*env)->GetStringUTFChars(env, library, NULL), *file = (*env)->GetStringUTFChars(env, request, NULL);
	const char *why = "no memory";
	if (path != NULL && file != NULL) {
		void *game = dlopen(path, RTLD_NOW | RTLD_LOCAL);
		Smaller_Start start = game == NULL ? NULL : (Smaller_Start)dlsym(game, "whiterecomp_smaller_start");
		if (game == NULL) why = dlerror();
		else if (start == NULL) why = "this Build can't make cutscenes smaller";
		else why = start(file);
	}
	if (path != NULL) (*env)->ReleaseStringUTFChars(env, library, path);
	if (file != NULL) (*env)->ReleaseStringUTFChars(env, request, file);
	return why == NULL || (*env)->ExceptionCheck(env) ? NULL : (*env)->NewStringUTF(env, why);
}

// NativeActivity's startup call. Every failure is logged and closes the game Activity, never crashes: the
// Launcher, in the main process, is unaffected either way.
JNIEXPORT void ANativeActivity_onCreate(ANativeActivity *activity, void *saved_state, size_t saved_state_size) {
	char *path = game_library_path(activity);
	if (path == NULL) {
		__android_log_print(ANDROID_LOG_WARN, TAG, "no game library to start in %s", activity->internalDataPath);
		ANativeActivity_finish(activity);
		return;
	}
	void *game = dlopen(path, RTLD_NOW | RTLD_LOCAL);
	if (game == NULL) {
		const char *reason = dlerror();
		library_failed(activity, path, reason != NULL ? reason : "the loader gives no reason");
		free(path);
		ANativeActivity_finish(activity);
		return;
	}
	Native_Activity_Entry entry = (Native_Activity_Entry)dlsym(game, "ANativeActivity_onCreate");
	if (entry == NULL) {
		library_failed(activity, path, "it has no ANativeActivity_onCreate");
		free(path);
		ANativeActivity_finish(activity);
		return;
	}
	__android_log_print(ANDROID_LOG_INFO, TAG, "starting the game library %s", path);
	free(path);
	// (game-hooks/prepare.c: with a request in the App's private folder, the game only compiles shaders)
	Prepare_Start prepare_start = (Prepare_Start)dlsym(game, "whiterecomp_prepare_start");
	if (prepare_start != NULL) prepare_start(activity->internalDataPath);
	// (the Build's own hook, game-hooks/dock.c: it opens the Dock. A library Built without it, or the checks' stand-in, has none)
	Dock_Start dock_start = (Dock_Start)dlsym(game, "whiterecomp_dock_start");
	if (dock_start != NULL) dock_start(activity);
	entry(activity, saved_state, saved_state_size);
}
