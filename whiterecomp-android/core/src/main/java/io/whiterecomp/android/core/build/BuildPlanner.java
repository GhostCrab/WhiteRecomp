// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import io.whiterecomp.android.core.BuildOptions;
import io.whiterecomp.android.core.build.BuildPlan.Kind;
import io.whiterecomp.android.core.build.BuildPlan.Unit;
import io.whiterecomp.android.core.files.Folders;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Plans the **Build** in Prepare's folder ({@code bundle/}, {@code kit/}) and the fork's own files beside them ({@code hooks/},
 * GameHooks.java): the units, their flags and the link. It is device-checks/game_build.sh in Java, whose header follows
 * Upstream's own Build step for step and lists every difference; BuildPlannerTest holds the two together, and
 * {@code on-device-build.sh --flags-only} holds that script to Upstream's Odin sources.
 */
final class BuildPlanner {
    private static final long BYTES_PER_JOB = 512L << 20;

    private final Path folder;
    private final String root;
    private final BuildOptions options;
    private final String kit;
    private final List<String> launch;

    /**
     * @param kit names the Toolchain kit: another one compiles everything again
     * @param launch what starts a program of the kit: Android's loader (ADR 0003)
     */
    BuildPlanner(Path folder, BuildOptions options, String kit, List<String> launch) {
        this.folder = folder;
        this.root = text(folder);
        this.options = options;
        this.kit = kit;
        this.launch = launch;
    }

    /** Upstream's rule: a compiler for each core, as far as there is half a gigabyte free for each. */
    static int jobs(int cores, long availableBytes) {
        return (int) Math.max(1, Math.min(cores, availableBytes / BYTES_PER_JOB));
    }

    private List<String> compiler() {
        List<String> clang = new ArrayList<>(launch);
        clang.add(root + "/kit/bin/clang");
        clang.add("-no-canonical-prefixes"); // (or it looks for its headers beside the loader)
        return clang;
    }

    private String profile() {
        return root + "/bundle/pgo/ff13.profdata";
    }

    private List<String> target() {
        return Arrays.asList("--target=aarch64-linux-android29", "--sysroot=" + root + "/bundle/cross/android_arm64/sysroot");
    }

    /** Whether most of the work is left to the link. */
    boolean linkTime() {
        return options.linkTime();
    }

    /** Upstream's test of whether this Clang can read the Bundle's profile (pgo_prepare), on a file of one function. */
    List<String> probe(String source, String object) {
        List<String> command = compiler();
        command.addAll(target());
        Collections.addAll(command, "-fprofile-instr-use=" + profile(), "-c", source, "-o", object);
        return command;
    }

    /**
     * @param profile whether Clang can read the Bundle's profile
     * @param jobs how many threads link-time optimization may use
     */
    BuildPlan plan(boolean profile, int jobs) throws IOException {
        String level = "-O" + options.level();
        String bundle = root + "/bundle";
        String sysroot = bundle + "/cross/android_arm64/sysroot";
        String include = bundle + "/include";
        String runtime = bundle + "/runtime";

        List<String> common = words("-mcpu=generic -ffast-math -fno-associative-math -fno-reciprocal-math -fsigned-zeros -fno-finite-math-only -ffp-contract=off"
                + " -fPIC -fvisibility=hidden -mbranch-protection=none -fno-stack-protector" + (options.linkTime() ? " -flto=thin" : ""));
        if (profile) common.add("-fprofile-instr-use=" + profile());

        Map<Kind, List<String>> flags = new EnumMap<>(Kind.class);
        List<String> page = join(target(), words(level), common, words("-w -fno-strict-aliasing -fwrapv -fno-addrsig -I"), Arrays.asList(include));
        flags.put(Kind.PAGE, page);
        flags.put(Kind.MATCH, join(page, Arrays.asList("-I", runtime)));
        List<String> rt = join(target(), words(level + " -w"), common, words("-fno-addrsig -DXRC_FRAME_LIMIT=60 -DXRC_NO_TOOLS"),
                Arrays.asList("-I", include, "-I", runtime, "-I", bundle + "/ffmpeg/include", "-I", runtime + "/mimalloc/include", "-include", runtime + "/xrc_alloc.h",
                        "-DXRC_VULKAN", "-I", bundle + "/vulkan/include", "-I", sysroot + "/glue"));
        flags.put(Kind.RUNTIME, rt);
        flags.put(Kind.GLUE, join(rt, words("-fvisibility=default")));
        flags.put(Kind.HOOK, join(target(), words(level), common, words("-Wall -Wextra"),
                Arrays.asList("-DWHITERECOMP_TURNIP_DIR=\"" + bundle + "/cross/android_arm64/turnip\"")));

        List<String> link = join(target(), words("-shared -fuse-ld=lld"), Arrays.asList("--ld-path=" + root + "/kit/bin/ld.lld"),
                words("-Wl,-z,max-page-size=16384 -Wl,--no-undefined -u ANativeActivity_onCreate -nodefaultlibs -s"
                        // (what each line of these is for: game_build.sh, flag_sets)
                        + " -Wl,--wrap=fopen,--wrap=fopen64,--wrap=stat,--wrap=stat64,--wrap=lstat,--wrap=access,--wrap=opendir,--wrap=readdir,--wrap=readdir64,--wrap=closedir"
                        + " -Wl,--wrap=AAssetManager_open,--wrap=AAsset_getLength64,--wrap=AAsset_read,--wrap=AAsset_close"
                        + " -Wl,--wrap=xrc_touch_show"
                        + " -Wl,--wrap=xrc_android_player,--wrap=xrc_touch_pad,--wrap=xrc_input_release_all,--wrap=AKeyEvent_getKeyCode"
                        + " -Wl,--wrap=xrc_boost_on,--wrap=xrc_osd_show"
                        + " -Wl,--wrap=xrc_menu_show,--wrap=xrc_menu_key,--wrap=AInputQueue_getEvent,--wrap=xrc_android_frame,--wrap=host_audio_queued_ms"
                        + ",--wrap=xrc_vk_window_lost,--wrap=xrc_vk_window_new,--wrap=xrc_bench_time,--wrap=xrc_bench_on,--wrap=AAudioStreamBuilder_setDataCallback,--wrap=xrc_exit_now"
                        + " -Wl,--wrap=xrc_translation_of"
                        + " -Wl,--wrap=d3_be_init,--wrap=dlsym,--wrap=host_steam_cloud_sync"
                        + " -Wl,--wrap=xrc_bink_attach"
                        + " -Wl,--threads=1"));
        if (options.linkTime()) link.addAll(words("-flto=thin " + level + " -Wl,--thinlto-jobs=" + jobs));
        List<String> libraries = join(Arrays.asList(sysroot + "/builtins/libclang_rt.builtins-aarch64-android.a"), words("-landroid -llog -laaudio -lmediandk -lm -ldl -lc"));
        String madeBy = kit + (profile ? " with the profile of " + Files.getLastModifiedTime(folder.resolve("bundle/pgo/ff13.profdata")).toMillis() : " without a profile");
        return new BuildPlan(folder, madeBy, compiler(), launch, units(), flags, link, libraries);
    }

    /** Sorted by source, as Upstream links them. */
    private List<Unit> units() throws IOException {
        List<Unit> units = new ArrayList<>();
        add(units, Kind.PAGE, "bundle/gen/src", "");
        add(units, Kind.MATCH, "bundle/gen/match", "m_");
        add(units, Kind.RUNTIME, "bundle/runtime", "rt_");
        add(units, Kind.RUNTIME, "bundle/gen/src/overrides", "ovr_");
        add(units, Kind.HOOK, "hooks", "hook_");
        units.add(unit(Kind.RUNTIME, folder.resolve("bundle/gen/xrc_table.c"), ""));
        units.add(unit(Kind.GLUE, folder.resolve("bundle/cross/android_arm64/sysroot/glue/android_native_app_glue.c"), "rt_"));
        units.sort(Comparator.comparing(Unit::source));
        return units;
    }

    private void add(List<Unit> units, Kind kind, String in, String prefix) throws IOException {
        for (Path source : Folders.list(folder.resolve(in), ".c")) units.add(unit(kind, source, prefix));
    }

    private Unit unit(Kind kind, Path source, String prefix) throws IOException {
        String name = source.getFileName().toString();
        return new Unit(kind, text(source), root + "/obj/" + prefix + name.substring(0, name.length() - 2) + ".o", Files.size(source));
    }

    private static String text(Path path) {
        return path.toString().replace(File.separatorChar, '/');
    }

    private static List<String> words(String line) {
        return new ArrayList<>(Arrays.asList(line.trim().split(" ")));
    }

    @SafeVarargs
    private static List<String> join(List<String>... parts) {
        List<String> all = new ArrayList<>();
        for (List<String> part : parts) all.addAll(part);
        return all;
    }
}
