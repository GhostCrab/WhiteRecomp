// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.steam;

/**
 * A file on Steam Cloud, as Steam lists it.
 *
 * @param name its whole name, with the folder if Steam keeps it in one
 * @param sha1 of what is in it, in lower-case hex
 * @param changedAt when it was last written on the device it came from, in milliseconds since 1970
 */
public record CloudFile(String name, long size, String sha1, long changedAt) {}
