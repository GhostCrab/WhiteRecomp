// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** The preparing's view of the game's files (ShaderPreparation.Source): the reading of GameShaders, ended once all that is wanted is found. */
public final class GameSource implements ShaderPreparation.Source {
    private final Path game;
    private final List<Path> models;

    /**
     * @param game the folder "FINAL FANTASY XIII"
     * @param models the model files that installed Mods bring, on or off: the kept list may still name their shaders
     */
    public GameSource(Path game, List<Path> models) {
        this.game = game;
        this.models = models;
    }

    /** Ends the reading, through GameShaders' sink. */
    private static final class AllFound extends IOException {}

    @Override
    public boolean read(Set<Long> vertex, Set<Long> pixel, Consumer<GameShaders.Shader> sink, GameShaders.Progress progress) throws IOException {
        Set<Long> vertexLeft = new HashSet<>(vertex);
        Set<Long> pixelLeft = new HashSet<>(pixel);
        try {
            return GameShaders.read(game, s -> {
                if (!(s.pixel() ? pixelLeft : vertexLeft).remove(s.hash())) return;
                sink.accept(s);
                if (vertexLeft.isEmpty() && pixelLeft.isEmpty()) throw new AllFound();
            }, progress, models).unreadable() == 0;
        } catch (AllFound e) {
            return true;
        }
    }
}
