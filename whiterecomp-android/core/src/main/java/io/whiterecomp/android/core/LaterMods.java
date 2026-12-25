// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.util.function.Predicate;

/**
 * The mods that the App knows by what is in them and can't take, with the sentence that says so. A ticket that builds one takes its line
 * out here and adds a recognizer of its own (ModKind.java). Each is told by a file that no other has; the names are those of the mods'
 * downloads and of the folders Upstream's launcher makes (.scratch/mods).
 */
final class LaterMods implements ModKind {
    private final Predicate<ModSource.Item> told;
    private final String sentence;

    private LaterMods(Predicate<ModSource.Item> told, String sentence) {
        this.told = told;
        this.sentence = sentence;
    }

    static final ModKind[] ALL = {
        new LaterMods(i -> i.lower().endsWith("hd_textures/hash_database.txt"), "That is HD Fonts and GUI, which is added to the App in a later version."),
        new LaterMods(i -> i.named("whiterecomp_hd.txt"), "That is a folder of HD Textures made on a PC, which is added to the App in a later version."),
        new LaterMods(i -> i.named("translation.txt"), "That is a translation pack, which is added to the App in a later version."),
        new LaterMods(i -> i.named("xiii_sculpting.bin"), "That is Body Sculpting's download, which is a Windows program. Make its models on a PC with Upstream's launcher."),
        new LaterMods(i -> i.named("ffxiii_alternate_models.bin"), "That is HD Models Plus's download, which is a Windows program. Make its models on a PC with Upstream's launcher."),
        new LaterMods(i -> i.named("loadhdenemy.txt"), "That is the HD Project's download, which is a Windows program. Make HD Textures on a PC with Upstream's launcher."),
    };

    @Override
    public ModImport.Found look(ModSource source) throws IOException {
        if (source.items().stream().anyMatch(told)) throw new ModRefused(sentence);
        return null;
    }

    @Override
    public void unpack(ModSource source, ModStaging into) {
        throw new IllegalStateException("never found");
    }
}
