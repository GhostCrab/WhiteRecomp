// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import static io.whiterecomp.android.JavaSteamPort.answer;
import static io.whiterecomp.android.JavaSteamPort.calling;

import android.util.Log;
import in.dragonbra.javasteam.enums.EDepotFileFlag;
import in.dragonbra.javasteam.enums.EResult;
import in.dragonbra.javasteam.steam.cdn.Client;
import in.dragonbra.javasteam.steam.cdn.Server;
import in.dragonbra.javasteam.steam.handlers.steamapps.PICSProductInfo;
import in.dragonbra.javasteam.steam.handlers.steamapps.PICSRequest;
import in.dragonbra.javasteam.steam.handlers.steamapps.SteamApps;
import in.dragonbra.javasteam.steam.handlers.steamapps.callback.DepotKeyCallback;
import in.dragonbra.javasteam.steam.handlers.steamapps.callback.PICSProductInfoCallback;
import in.dragonbra.javasteam.steam.handlers.steamcontent.SteamContent;
import in.dragonbra.javasteam.steam.steamclient.SteamClient;
import in.dragonbra.javasteam.types.ChunkData;
import in.dragonbra.javasteam.types.DepotManifest;
import in.dragonbra.javasteam.types.FileData;
import in.dragonbra.javasteam.types.KeyValue;
import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamException.Kind;
import io.whiterecomp.android.core.steam.SteamPort;
import java.security.Security;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import kotlinx.coroutines.GlobalScope;
import kotlinx.coroutines.future.FutureKt;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

/**
 * A depot of the signed-in account's, over JavaSteam: its list of files and their chunks from Steam's download servers, decrypted
 * and unpacked. From ff9-recomp-android's SteamFiles.java (GPL-3.0).
 */
final class JavaSteamDepot implements SteamPort.Depot {
    private static final int SERVERS = 20;
    /** How many servers are asked for the list of files before it is given up. */
    private static final int MANIFEST_TRIES = 4;
    /** For a chunk, or the list of files: eight chunks of 1 MB at a time are a lot for a slow connection. */
    private static final int DOWNLOAD_SECONDS = 120;

    static {
        // (JavaSteam decrypts with the provider named "BC", and Android's own of that name has had no AES since Android 9.
        // Android's connections go through another provider and don't notice)
        Security.removeProvider("BC");
        Security.addProvider(new BouncyCastleProvider());
    }

    private final int depot;
    private final byte[] key;
    private final List<Server> servers = new ArrayList<>();
    private final AtomicInteger next = new AtomicInteger();
    private final Client client;
    private final List<DepotFile> files = new ArrayList<>();
    private final Map<String, ChunkData> chunks = new HashMap<>();

    /** @param cell Steam's region for this connection, which names the servers near it */
    JavaSteamDepot(SteamClient steam, int cell, int app, int depot) throws SteamException {
        this.depot = depot;
        SteamApps apps = steam.getHandler(SteamApps.class);
        DepotKeyCallback answer = answer(apps.getDepotDecryptionKey(depot, app).toFuture());
        if (JavaSteamPort.denied(answer.getResult())) throw new SteamException(Kind.NO_GAME, "depot key: " + answer.getResult());
        if (answer.getResult() != EResult.OK) throw new SteamException(JavaSteamPort.kind(answer.getResult()), "depot key: " + answer.getResult());
        key = answer.getDepotKey();
        long manifest = newest(apps, app, depot);
        SteamContent content = steam.getHandler(SteamContent.class);
        for (Server s : answer(FutureKt.asCompletableFuture(content.getServersForSteamPipe(cell, SERVERS, GlobalScope.INSTANCE)))) {
            if ("CDN".equals(s.getType()) || "SteamCache".equals(s.getType())) servers.add(s);
        }
        if (servers.isEmpty()) throw new SteamException(Kind.NO_CONNECTION, "no download server");
        client = new Client(steam);
        try {
            read(manifest(manifest, answer(FutureKt.asCompletableFuture(content.getManifestRequestCode(depot, app, manifest, "public", null, GlobalScope.INSTANCE)))));
        } catch (SteamException | RuntimeException e) {
            client.close();
            throw e;
        }
        Log.i(LauncherActivity.TAG, "Steam: depot " + depot + ", version " + Long.toUnsignedString(manifest) + ": " + files.size() + " files, " + servers.size() + " servers");
    }

    private static long newest(SteamApps apps, int app, int depot) throws SteamException {
        Long token = answer(apps.picsGetAccessTokens(app, null).toFuture()).getAppTokens().get(app);
        List<PICSProductInfoCallback> found = answer(apps.picsGetProductInfo(
                Collections.singletonList(new PICSRequest(app, token == null ? 0 : token)), Collections.emptyList()).toFuture()).getResults();
        for (PICSProductInfoCallback c : found) {
            PICSProductInfo info = c.getApps().get(app);
            if (info == null) continue;
            KeyValue version = info.getKeyValues().get("depots").get(Integer.toString(depot)).get("manifests").get("public");
            String id = version.get("gid").getValue() != null ? version.get("gid").getValue() : version.getValue();
            if (id != null) return Long.parseUnsignedLong(id);
        }
        throw new SteamException(Kind.OTHER, "no public version of depot " + depot);
    }

    private DepotManifest manifest(long id, long code) throws SteamException {
        for (int tried = 1; ; tried++) {
            Server server = nextServer();
            try {
                DepotManifest manifest = answer(calling(() -> client.downloadManifestFuture(depot, id, code, server, key)), DOWNLOAD_SECONDS);
                if (manifest.getFilenamesEncrypted() && !manifest.decryptFilenames(key)) throw new SteamException(Kind.OTHER, "the names of the depot's files");
                return manifest;
            } catch (SteamException e) {
                if (tried == Math.min(MANIFEST_TRIES, servers.size())) throw e;
            }
        }
    }

    private void read(DepotManifest manifest) {
        for (FileData f : manifest.getFiles()) {
            if (f.getFlags().contains(EDepotFileFlag.Directory)) continue;
            List<DepotFile.Chunk> parts = new ArrayList<>();
            for (ChunkData c : f.getChunks()) {
                String sha1 = Sha1.hex(c.getChunkID());
                chunks.put(sha1, c);
                parts.add(new DepotFile.Chunk(sha1, c.getOffset(), c.getUncompressedLength()));
            }
            parts.sort(java.util.Comparator.comparingLong(DepotFile.Chunk::offset));
            files.add(new DepotFile(f.getFileName().replace('\\', '/'), f.getTotalSize(), Sha1.hex(f.getFileHash()), parts));
        }
    }

    private Server nextServer() {
        return servers.get(Math.floorMod(next.getAndIncrement(), servers.size()));
    }

    @Override
    public List<DepotFile> files() {
        return files;
    }

    @Override
    public byte[] chunk(DepotFile.Chunk chunk) throws SteamException {
        ChunkData data = chunks.get(chunk.sha1());
        // (JavaSteam puts the packed chunk into the same array first, and one that doesn't pack well is the larger)
        byte[] buf = new byte[Math.max(data.getUncompressedLength(), data.getCompressedLength())];
        Server server = nextServer();
        int n = answer(calling(() -> client.downloadDepotChunkFuture(depot, data, server, buf, key)), DOWNLOAD_SECONDS);
        return n == buf.length ? buf : Arrays.copyOf(buf, Math.max(0, n));
    }

    @Override
    public void close() {
        client.close();
    }
}
