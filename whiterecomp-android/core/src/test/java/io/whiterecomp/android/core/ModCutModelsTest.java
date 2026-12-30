// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the same as ModCutTest for the Mods that come as models and as packs, on two storages, and from a PC.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModCutModelsTest extends ModCutRig {
    @Test
    void addingAndReplacingModels() throws Exception {
        cuts(w -> {}, w -> w.add(both("first")), both("first"));
        cuts(w -> w.add(both("first")), w -> w.add(both("second")), both("second"));
    }

    @Test
    void removingModels() throws Exception {
        cuts(w -> w.add(both("first")), w -> w.remove("hd_models"), models("first"));
        cuts(w -> w.add(both("first")), w -> w.remove("sculpt"), bodies("first"));
    }

    @Test
    void addingReplacingAndRemovingAPack() throws Exception {
        cuts(w -> {}, w -> w.add(pack(1)), pack(1));
        cuts(w -> w.add(pack(1)), w -> w.add(pack(2)), pack(2));
        cuts(w -> w.add(pack(1)), w -> w.remove("translations/made"), pack(1));
    }

    @Test
    void anOlderCopyOnTheOtherStorage() throws Exception {
        Act both = w -> {
            w.places.add(w.top.resolve("card-mods"));
            w.places.add(0, w.places.remove(1)); // (the game was there once: the Mod was added to it)
            w.add(models("older"));
            Path older = w.places.get(0).resolve("hd_models");
            w.places.add(0, w.places.remove(1));
            w.add(models("first"));
            MadeUpHd.write(older, models("older")); // (and its copy was left there)
            Files.write(older.resolve(".whiterecomp"), "bytes=1\n".getBytes(StandardCharsets.UTF_8));
            Files.write(older.resolve("info.txt"), Files.readAllBytes(w.places.get(0).resolve("hd_models/info.txt")));
        };
        cuts(both, w -> w.remove("hd_models"), models("first"));
    }

    @Test
    void receivingModelsFromAPc() throws Exception {
        Act receive = w -> {
            PcInbox inbox = PcInbox.of(w.folders(), PcMod.HD_MODELS);
            List<PcInbox.Offered> offered = new ArrayList<>();
            Map<String, byte[]> files = models("first");
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                offered.add(new PcInbox.Offered(file.getKey(), file.getValue().length, PcInbox.hex(PcClient.sha(file.getValue()))));
            }
            long[] have = inbox.reconcile(offered);
            for (int i = 0; i < offered.size(); i++) {
                if (have[i] == offered.get(i).size()) continue;
                byte[] content = files.get(offered.get(i).name());
                try (PcInbox.Arriving arriving = inbox.arriving(offered.get(i), have[i])) {
                    arriving.write(Arrays.copyOfRange(content, (int) have[i], content.length));
                    assertEquals(true, arriving.finish());
                }
            }
            try (ModSource source = ModSource.folder(inbox.files())) {
                ModImport imports = w.imports();
                ModImport.Found found = imports.add(source, imports.look(source), (done, of) -> {});
                w.mods().added(found, true);
                w.mods().writeLines(w.config);
            }
            inbox.clear();
        };
        cuts(w -> {}, receive, models("first"));
        // (the transfer goes on after each cut as well)
        cuts(receive, receive, models("first"));
    }
}
