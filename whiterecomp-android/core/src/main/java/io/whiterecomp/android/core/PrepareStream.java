// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * The stream of shaders that the game's library compiles from (game-hooks/prepare.c, whose header has the layout): "WRSHDR01", then records
 * of a type, a length and that many bytes.
 */
public final class PrepareStream {
    private PrepareStream() {}

    public static byte[] start() {
        return "WRSHDR01".getBytes(StandardCharsets.US_ASCII);
    }

    /** A vertex shader is kept until the process ends, a pixel shader until its batch does. */
    public static byte[] shader(GameShaders.Shader shader) {
        return record(shader.pixel() ? 2 : 1, shader.code());
    }

    public static byte[] endOfBatch() {
        return record(3, new byte[0]);
    }

    public static byte[] end() {
        return record(4, new byte[0]);
    }

    private static byte[] record(int type, byte[] bytes) {
        ByteBuffer b = ByteBuffer.allocate(8 + bytes.length).order(ByteOrder.LITTLE_ENDIAN);
        return b.putInt(type).putInt(bytes.length).put(bytes).array();
    }
}
