// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import static io.whiterecomp.android.JavaSteamPort.answer;

import android.util.Log;
import com.google.protobuf.ByteString;
import com.google.protobuf.GeneratedMessage;
import in.dragonbra.javasteam.enums.EResult;
import in.dragonbra.javasteam.enums.ESteamRealm;
import in.dragonbra.javasteam.protobufs.steamclient.Enums.ECloudStoragePersistState;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesCloudSteamclient.CCloud_BeginAppUploadBatch_Request;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesCloudSteamclient.CCloud_ClientBeginFileUpload_Request;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesCloudSteamclient.CCloud_ClientCommitFileUpload_Request;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesCloudSteamclient.CCloud_ClientFileDownload_Request;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesCloudSteamclient.CCloud_CompleteAppUploadBatch_Request;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesCloudSteamclient.CCloud_GetAppFileChangelist_Request;
import in.dragonbra.javasteam.rpc.service.Cloud;
import in.dragonbra.javasteam.steam.handlers.steamcloud.AppFileChangeList;
import in.dragonbra.javasteam.steam.handlers.steamcloud.AppFileInfo;
import in.dragonbra.javasteam.steam.handlers.steamcloud.FileDownloadInfo;
import in.dragonbra.javasteam.steam.handlers.steamcloud.FileUploadBlockDetails;
import in.dragonbra.javasteam.steam.handlers.steamcloud.FileUploadInfo;
import in.dragonbra.javasteam.steam.handlers.steamcloud.HttpHeaders;
import in.dragonbra.javasteam.steam.handlers.steamunifiedmessages.SteamUnifiedMessages;
import in.dragonbra.javasteam.steam.handlers.steamunifiedmessages.callback.ServiceMethodResponse;
import in.dragonbra.javasteam.steam.steamclient.SteamClient;
import in.dragonbra.javasteam.types.AsyncJobSingle;
import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.CloudFile;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamException.Kind;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.zip.ZipInputStream;

/**
 * A game's files on Steam Cloud, over JavaSteam: Steam lists them and says where each goes or comes from, and they travel over
 * HTTPS. From ff9-recomp-android's SteamFiles.java (GPL-3.0). The names in the log are the game's; no address is logged, since
 * whoever has one can read the file.
 *
 * <p>It asks Steam's Cloud service itself. JavaSteam's own handler for it (SteamCloud) leaves out Steam's result: there, a list
 * that Steam refused to give looks like a cloud with nothing in it, and every save here would be put over the one on Steam.
 */
final class JavaSteamCloud implements SteamPort.Cloud {
    /** No save comes near it; a file is held whole. */
    private static final int MOST_BYTES = 16 << 20;
    private static final int CONNECT_MILLIS = 15_000;
    private static final int READ_MILLIS = 30_000;
    private static final int EVERY_PLATFORM = -1;
    /** Steam's numbers for the ways to send a part of a file. */
    private static final String[] METHODS = {"", "GET", "HEAD", "POST", "PUT", "DELETE"};

    private final Cloud cloud;
    private final int cell;
    private final int app;
    private final long device;

    /** @param cell Steam's region for this connection, which names the servers near it */
    JavaSteamCloud(SteamClient steam, int cell, int app, long device) {
        cloud = steam.getHandler(SteamUnifiedMessages.class).createService(Cloud.class);
        this.cell = cell;
        this.app = app;
        this.device = device;
    }

    /** What Steam answers, once it has said that it did what it was asked. */
    private static <T extends GeneratedMessage.Builder<T>> T done(String what, AsyncJobSingle<ServiceMethodResponse<T>> asked) throws SteamException {
        ServiceMethodResponse<T> response = answer(asked.toFuture());
        EResult result = response.getResult();
        if (result == EResult.OK) return response.getBody();
        throw new SteamException(JavaSteamPort.kind(result) == Kind.NO_CONNECTION ? Kind.NO_CONNECTION : Kind.OTHER, "cloud, " + what + ": " + result);
    }

    @Override
    public List<CloudFile> files() throws SteamException {
        AppFileChangeList list = new AppFileChangeList(done("list", cloud.getAppFileChangelist(
                CCloud_GetAppFileChangelist_Request.newBuilder().setAppid(app).setSyncedChangeNumber(0).build())));
        // (asked for from the beginning, so all of them: what a shorter list lacks would be taken for gone)
        if (list.isOnlyDelta()) throw new SteamException(Kind.OTHER, "cloud, list: only a part");
        List<CloudFile> files = new ArrayList<>();
        for (AppFileInfo f : list.getFiles()) {
            if (f.getPersistState() == ECloudStoragePersistState.k_ECloudStoragePersistStateDeleted) continue;
            int prefix = f.getPathPrefixIndex();
            String folder = prefix >= 0 && prefix < list.getPathPrefixes().size() ? list.getPathPrefixes().get(prefix) : "";
            files.add(new CloudFile(folder + f.getFilename(), f.getRawFileSize(), Sha1.hex(f.getShaFile()), f.getTimestamp().getTime()));
        }
        Log.i(LauncherActivity.TAG, "Steam Cloud has " + files.size() + " files of the game's");
        for (CloudFile f : files) Log.i(LauncherActivity.TAG, "Steam Cloud: " + f.name() + ", " + f.size() + " bytes, " + new Date(f.changedAt()));
        return files;
    }

    @Override
    public byte[] download(CloudFile file) throws SteamException {
        FileDownloadInfo from = new FileDownloadInfo(done("download", cloud.clientFileDownload(CCloud_ClientFileDownload_Request.newBuilder()
                .setAppid(app).setFilename(file.name()).setRealm(ESteamRealm.SteamGlobal.code()).setForceProxy(false).build())));
        if (from.getUrlHost() == null || from.getUrlHost().isEmpty()) throw new SteamException(Kind.OTHER, "no address for " + file.name());
        try {
            HttpURLConnection c = open(from.getUrlHost(), from.getUrlPath(), from.getRequestHeaders());
            try {
                if (c.getResponseCode() != 200) throw new SteamException(Kind.OTHER, "download: HTTP " + c.getResponseCode());
                byte[] bytes;
                try (InputStream in = c.getInputStream()) {
                    bytes = whole(in);
                }
                return from.getRawFileSize() != from.getFileSize() ? unpacked(bytes) : bytes;
            } finally {
                c.disconnect();
            }
        } catch (IOException e) {
            throw failure("download", e);
        }
    }

    /** Steam keeps some files as a ZIP with that one in it. */
    private static byte[] unpacked(byte[] bytes) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            return zip.getNextEntry() == null ? bytes : whole(zip);
        }
    }

    private static byte[] whole(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) >= 0; ) {
            out.write(buf, 0, n);
            if (out.size() > MOST_BYTES) throw new IOException("too large");
        }
        return out.toByteArray();
    }

    /** Steam puts the file in place of the old one only with the commit at the end, and only when every part of it arrived. */
    @Override
    public void upload(String name, byte[] bytes, long changedAt) throws SteamException {
        ByteString sha1 = ByteString.copyFrom(Sha1.bytes(bytes));
        long batch = done("begin", cloud.beginAppUploadBatch(CCloud_BeginAppUploadBatch_Request.newBuilder()
                .setAppid(app).setMachineName("WhiteRecomp (" + android.os.Build.MODEL + ")").addFilesToUpload(name)
                .setClientId(device).setAppBuildId(0).build())).getBatchId();
        EResult result = EResult.Fail;
        try {
            FileUploadInfo to = new FileUploadInfo(done("upload", cloud.clientBeginFileUpload(CCloud_ClientBeginFileUpload_Request.newBuilder()
                    .setAppid(app).setFileSize(bytes.length).setRawFileSize(bytes.length).setFileSha(sha1).setTimeStamp(changedAt / 1000)
                    .setFilename(name).setPlatformsToSync(EVERY_PLATFORM).setCellId(cell).setCanEncrypt(false).setIsSharedFile(false)
                    .setUploadBatchId(batch).build())));
            try {
                for (FileUploadBlockDetails part : to.getBlockRequests()) send(part, bytes);
            } catch (SteamException e) {
                try {
                    commit(name, sha1, false);
                } catch (SteamException again) { // (Steam gives up on it by itself too)
                    Log.w(LauncherActivity.TAG, "Steam Cloud wasn't told of a failed upload", again);
                }
                throw e;
            }
            if (!commit(name, sha1, true)) throw new SteamException(Kind.OTHER, "Steam didn't take " + name);
            result = EResult.OK;
            Log.i(LauncherActivity.TAG, "Steam Cloud took " + name);
        } finally {
            try {
                done("end", cloud.completeAppUploadBatchBlocking(CCloud_CompleteAppUploadBatch_Request.newBuilder()
                        .setAppid(app).setBatchId(batch).setBatchEresult(result.code()).build()));
            } catch (SteamException e) { // (the file is there or it isn't, whatever becomes of this)
                Log.w(LauncherActivity.TAG, "Steam Cloud: the end of an upload", e);
            }
        }
    }

    private boolean commit(String name, ByteString sha1, boolean arrived) throws SteamException {
        return done("commit", cloud.clientCommitFileUpload(CCloud_ClientCommitFileUpload_Request.newBuilder()
                .setTransferSucceeded(arrived).setAppid(app).setFileSha(sha1).setFilename(name).build())).getFileCommitted();
    }

    private static void send(FileUploadBlockDetails part, byte[] bytes) throws SteamException {
        byte[] own = part.getExplicitBodyData();
        int from = (int) part.getBlockOffset();
        byte[] body = own != null && own.length > 0 ? own : Arrays.copyOfRange(bytes, from, from + part.getBlockLength());
        try {
            HttpURLConnection c = open(part.getUrlHost(), part.getUrlPath(), part.getRequestHeaders());
            try {
                int method = part.getHttpMethod();
                c.setRequestMethod(method > 0 && method < METHODS.length ? METHODS[method] : "PUT");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(body.length);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(body);
                }
                int code = c.getResponseCode();
                if (code < 200 || code >= 300) throw new SteamException(Kind.OTHER, "upload: HTTP " + code);
            } finally {
                c.disconnect();
            }
        } catch (IOException e) {
            throw failure("upload", e);
        }
    }

    /** Always HTTPS: Android refuses anything else, and a save isn't for others to read. */
    private static HttpURLConnection open(String host, String path, List<HttpHeaders> headers) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL("https://" + host + path).openConnection();
        c.setConnectTimeout(CONNECT_MILLIS);
        c.setReadTimeout(READ_MILLIS);
        for (HttpHeaders h : headers) c.setRequestProperty(h.getName(), h.getValue());
        return c;
    }

    /** (the error's class alone: its message may have the address in it) */
    private static SteamException failure(String what, IOException e) {
        return e instanceof SteamException ? (SteamException) e : new SteamException(Kind.NO_CONNECTION, what + ": " + e.getClass().getName());
    }
}
