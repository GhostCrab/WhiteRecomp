// SPDX-License-Identifier: GPL-3.0-or-later
// A log file in memory, for the tests of what is kept and shared of it.
package io.whiterecomp.android.core;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class FakeLog implements LogText.File {
    String text = "";
    long writtenAt = -1;

    @Override
    public long writtenAt() {
        return writtenAt;
    }

    @Override
    public long size() {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    @Override
    public byte[] read(long from, int most) {
        byte[] all = text.getBytes(StandardCharsets.UTF_8);
        return Arrays.copyOfRange(all, (int) from, (int) Math.min(all.length, from + most));
    }
}
