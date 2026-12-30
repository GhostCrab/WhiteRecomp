// SPDX-License-Identifier: GPL-3.0-or-later
// What PcSenderTest and PcSenderBreakTest share, two classes so that they run side by side: the PC's program (mod-sender/), built with the compiler that comes with Windows, run without its window, on
// made-up folders of a launcher, over this computer's loopback. On a PC without that compiler the tests are skipped.
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.ModSender.Ran;
import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

@org.junit.jupiter.api.Timeout(120)
abstract class PcSenderRig {
    @TempDir static Path built;
    @TempDir Path dir;

    static Path program;

    @BeforeAll
    static void build() throws Exception {
        program = ModSender.build(built);
    }

    private final ModsTest.FakeStore store = new ModsTest.FakeStore();
    private final FakeConfig config = new FakeConfig("A=1\n");
    PcReceiver receiver;
    volatile Runnable onReceiving = () -> {};
    final List<String> ended = Collections.synchronizedList(new ArrayList<>());
    Path game, data, gameOfThePc;

    private ModFolders folders() {
        return new ModFolders(Collections.singletonList(dir.resolve("handheld/mods")));
    }

    final class Host implements PcReceiver.Host, ModImport.Device {
        @Override
        public ModImport.Device device() {
            return this;
        }

        @Override
        public ModFolders folders() {
            return PcSenderRig.this.folders();
        }

        @Override
        public String begin(List<String> mods) {
            return null;
        }

        @Override
        public PcCutscenes.Device cutscenes() {
            return null; // (PcSenderCutscenesTest's)
        }

        @Override
        public String beginCutscenes() {
            return "Not here.";
        }

        @Override
        public void receiving(String mod, long done, long total) {
            if (done > 0) onReceiving.run();
        }

        @Override
        public String added(ModImport.Found found) throws IOException {
            Mods mods = Mods.of(config, folders(), store, change -> "");
            String more = mods.added(found, true);
            mods.writeLines(config);
            return more;
        }

        @Override
        public void ended(String said, boolean wrong) {
            ended.add(said);
        }

        @Override
        public String busy() {
            return null;
        }

        @Override
        public long freeBytes(Path folder) {
            return -1;
        }

        @Override
        public boolean stopped() {
            return false;
        }

        @Override
        public boolean batteryLow() {
            return false;
        }

        @Override
        public void pause() {}

        @Override
        public Path game() {
            return game;
        }

        @Override
        public boolean moves() {
            return true;
        }
    }

    @BeforeEach
    void aLauncherAndAHandheld() throws IOException {
        game = MadeUpHd.game(dir.resolve("handheld/card"));
        gameOfThePc = dir.resolve("pc/steam/FINAL FANTASY XIII");
        data = dir.resolve("pc/launcher/WhiteRecomp_data");
        Files.createDirectories(data);
        Files.write(data.resolve("settings.txt"), ("settings_version 4\ngame_dir " + gameOfThePc + "\nhd 1\n").getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> textures = MadeUpHd.folder(300_000);
        textures.put("whiterecomp_hd_gui.txt", "# made up\narchive=fonts.rar\narchive_path=C:/private/fonts.rar\nfiles=2\n".getBytes(StandardCharsets.UTF_8));
        textures.put("hd_textures/hash_database.txt", "0123456789abcdef one\n".getBytes(StandardCharsets.UTF_8));
        textures.put("hd_textures/gui_scene00000/one.dds", new byte[200]);
        MadeUpHd.write(gameOfThePc.resolve("white_data_hd"), textures);
        new MadeUpModels.Folder("hd").marker("hope.txt", "Ultimate").models("c204", "c004").write(data.resolve("hdmodels/out"));
        new MadeUpModels.Folder("sc").marker("c205.txt", "5555555").models("c205", "c005").write(data.resolve("sculpt/out"));
        receiver = PcReceiver.open(new Host(), InetAddress.getLoopbackAddress(), 0);
    }

    @AfterEach
    void over() {
        if (receiver != null) receiver.close();
        PcReceiver.beatMs = 5_000;
    }

    @AfterEach
    void theCopyThatWasRunIsGone() throws Exception {
        ModSender.deleteOnceFree(dir.resolve("copy/sender.exe"));
    }

    @AfterAll
    static void theProgramThatWasRunIsGone() throws Exception {
        if (program != null) ModSender.deleteOnceFree(program);
    }

    Process start(Path exe, Map<String, String> environment, String... args) throws IOException {
        return ModSender.start(exe, environment, args);
    }

    Ran run(String... args) throws Exception {
        return run(program, Collections.emptyMap(), args);
    }

    Ran run(Path exe, Map<String, String> environment, String... args) throws Exception {
        return ModSender.run(exe, environment, args);
    }

    String[] send(String... more) {
        List<String> args = new ArrayList<>(Arrays.asList("--data", data.toString(), "--to", "127.0.0.1:" + receiver.port(),
                "--code", receiver.code().toLowerCase(java.util.Locale.ROOT)));
        args.addAll(Arrays.asList(more));
        return args.toArray(new String[0]);
    }

    static String snapshot(Path folder) throws IOException {
        try (Stream<Path> walk = Files.walk(folder)) {
            StringBuilder all = new StringBuilder();
            for (Path path : (Iterable<Path>) walk.sorted()::iterator) {
                all.append(path);
                if (Files.isRegularFile(path)) all.append(' ').append(Arrays.hashCode(Files.readAllBytes(path))).append(' ').append(Files.getLastModifiedTime(path));
                all.append('\n');
            }
            return all.toString();
        }
    }

    Path handheld(String rel) {
        return dir.resolve("handheld/mods").resolve(rel);
    }
}
