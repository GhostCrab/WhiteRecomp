// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.os.SystemClock;
import android.util.Log;
import in.dragonbra.javasteam.enums.EResult;
import in.dragonbra.javasteam.networking.steam3.ProtocolTypes;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesAuthSteamclient.CAuthentication_AllowedConfirmation;
import in.dragonbra.javasteam.protobufs.steamclient.SteammessagesAuthSteamclient.EAuthSessionGuardType;
import in.dragonbra.javasteam.steam.authentication.AuthPollResult;
import in.dragonbra.javasteam.steam.authentication.AuthSession;
import in.dragonbra.javasteam.steam.authentication.AuthSessionDetails;
import in.dragonbra.javasteam.steam.authentication.AuthenticationException;
import in.dragonbra.javasteam.steam.authentication.CredentialsAuthSession;
import in.dragonbra.javasteam.steam.authentication.QrAuthSession;
import in.dragonbra.javasteam.steam.authentication.SteamAuthentication;
import in.dragonbra.javasteam.steam.handlers.steamapps.SteamApps;
import in.dragonbra.javasteam.steam.handlers.steamuser.LogOnDetails;
import in.dragonbra.javasteam.steam.handlers.steamuser.SteamUser;
import in.dragonbra.javasteam.steam.handlers.steamuser.callback.LoggedOnCallback;
import in.dragonbra.javasteam.steam.steamclient.SteamClient;
import in.dragonbra.javasteam.steam.steamclient.callbackmgr.CallbackManager;
import in.dragonbra.javasteam.steam.steamclient.callbacks.ConnectedCallback;
import in.dragonbra.javasteam.steam.steamclient.callbacks.DisconnectedCallback;
import in.dragonbra.javasteam.steam.steamclient.configuration.SteamConfiguration;
import in.dragonbra.javasteam.steam.steamclient.AsyncJobFailedException;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamException.Kind;
import io.whiterecomp.android.core.steam.SteamPort;
import io.whiterecomp.android.core.steam.SteamToken;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * The core's way to Steam, over JavaSteam (MIT). From ff9-recomp-android's SteamLink.java (GPL-3.0). JavaSteam's own log
 * has no listener here, so nothing of a sign-in reaches Android's.
 */
final class JavaSteamPort implements SteamPort {
    /** Tells this session from the account's others: Steam ends the older of two with the same number. */
    private static final int LOGIN_ID = 0x0F13A;
    private static final int ANSWER_SECONDS = 30;
    /** How often in a row a sign-in may lose its connection before anything was heard from Steam. */
    private static final int LOST_IN_A_ROW = 5;

    @Override
    public Connection connect() throws SteamException {
        Session session = new Session();
        try {
            session.reconnect();
            return session;
        } catch (SteamException e) {
            session.close();
            throw e;
        }
    }

    private static final class Session implements Connection {
        // (WebSocket only: JavaSteam's own TCP way needs a cryptography library that the APK doesn't carry)
        private final SteamClient client = new SteamClient(SteamConfiguration.create(b -> b.withProtocolTypes(ProtocolTypes.WEB_SOCKET)));
        private final SteamUser user = client.getHandler(SteamUser.class);
        private volatile CompletableFuture<Boolean> connected = new CompletableFuture<>();
        private volatile CompletableFuture<LoggedOnCallback> loggedOn = new CompletableFuture<>();
        private volatile boolean open = true;
        private volatile int cell;

        Session() {
            CallbackManager callbacks = new CallbackManager(client);
            callbacks.subscribe(ConnectedCallback.class, c -> connected.complete(true));
            callbacks.subscribe(DisconnectedCallback.class, c -> lose());
            callbacks.subscribe(LoggedOnCallback.class, c -> loggedOn.complete(c));
            Thread pump = new Thread(() -> {
                while (open) callbacks.runWaitCallbacks(250L);
            }, "steam");
            pump.setDaemon(true);
            pump.start();
        }

        private void lose() {
            SteamException gone = new SteamException(Kind.NO_CONNECTION, "disconnected");
            connected.completeExceptionally(gone);
            loggedOn.completeExceptionally(gone);
        }

        /** Steam closes a connection after about a minute without anybody signed in on it. A sign-in that has begun outlives that. */
        void reconnect() throws SteamException {
            if (!open) throw new SteamException(Kind.NO_CONNECTION, "closed");
            connected = new CompletableFuture<>();
            loggedOn = new CompletableFuture<>();
            client.connect();
            answer(connected);
        }

        @Override
        public SteamToken signInByQr(Consumer<String> codes) throws SteamException {
            QrAuthSession session = answer(calling(() -> new SteamAuthentication(client).beginAuthSessionViaQR(details())));
            session.setChallengeUrlChanged(s -> codes.accept(s.getChallengeUrl()));
            codes.accept(session.getChallengeUrl());
            return approved(session);
        }

        @Override
        public SteamToken signInByPassword(String account, String password, Guard guard) throws SteamException {
            AuthSessionDetails details = details();
            details.username = account;
            details.password = password;
            CredentialsAuthSession session = answer(calling(() -> new SteamAuthentication(client).beginAuthSessionViaCredentials(details)));
            // (JavaSteam's own way through Steam Guard ends with the connection, long before a Player has found the phone. The first
            // is the one Steam would rather have)
            CAuthentication_AllowedConfirmation way = session.getAllowedConfirmations().get(0);
            EAuthSessionGuardType type = way.getConfirmationType();
            Log.i(LauncherActivity.TAG, "Steam Guard: " + type);
            switch (type) {
                case k_EAuthSessionGuardType_None: break;
                case k_EAuthSessionGuardType_DeviceCode: typed(session, type, guard, ""); break;
                case k_EAuthSessionGuardType_EmailCode:
                    typed(session, type, guard, way.getAssociatedMessage().isEmpty() ? "your e-mail address" : way.getAssociatedMessage());
                    break;
                case k_EAuthSessionGuardType_DeviceConfirmation:
                    guard.approveInApp(takesDeviceCode(session) ? code -> send(session, EAuthSessionGuardType.k_EAuthSessionGuardType_DeviceCode, code) : null);
                    break;
                default: throw new SteamException(Kind.OTHER, "Steam Guard: " + type);
            }
            return approved(session);
        }

        private void typed(CredentialsAuthSession session, EAuthSessionGuardType type, Guard guard, String email) throws SteamException {
            for (boolean again = false; ; again = true) {
                String code = guard.code(email, again);
                try {
                    send(session, type, code);
                    return;
                } catch (SteamException e) {
                    if (e.kind() != Kind.WRONG_CODE) throw e;
                }
            }
        }

        private void send(CredentialsAuthSession session, EAuthSessionGuardType type, String code) throws SteamException {
            if (!client.isConnected()) reconnect();
            answer(calling(() -> session.sendSteamGuardCode(code, type)));
        }

        private static boolean takesDeviceCode(CredentialsAuthSession session) {
            for (CAuthentication_AllowedConfirmation way : session.getAllowedConfirmations()) {
                if (way.getConfirmationType() == EAuthSessionGuardType.k_EAuthSessionGuardType_DeviceCode) return true;
            }
            return false;
        }

        private static AuthSessionDetails details() {
            AuthSessionDetails details = new AuthSessionDetails();
            details.deviceFriendlyName = "WhiteRecomp (" + android.os.Build.MODEL + ")"; // (in the account's list of devices)
            details.persistentSession = true; // (a token that goes on being valid)
            return details;
        }

        /** Asks until Steam has the Player's approval, or says that the sign-in ran out; over as many connections as that takes. */
        private SteamToken approved(AuthSession session) throws SteamException {
            for (int lost = 0; ; ) {
                try {
                    if (!client.isConnected()) reconnect();
                    AuthPollResult result = answer(calling(session::pollAuthSessionStatus));
                    if (result != null) return new SteamToken(result.getAccountName(), result.getRefreshToken());
                    lost = 0;
                } catch (SteamException e) {
                    if (!open || e.kind() != Kind.NO_CONNECTION && client.isConnected() || ++lost == LOST_IN_A_ROW) throw e;
                    Log.i(LauncherActivity.TAG, "Steam's connection was lost during the sign-in: " + e.getMessage());
                }
                long until = System.nanoTime() + (long) (Math.max(1, session.getPollingInterval()) * 1e9);
                while (open && System.nanoTime() < until) SystemClock.sleep(100);
                if (!open) throw new SteamException(Kind.NO_CONNECTION, "closed");
            }
        }

        @Override
        public void logOn(SteamToken token) throws SteamException {
            LogOnDetails details = new LogOnDetails();
            details.setUsername(token.account());
            details.setAccessToken(token.secret());
            details.setLoginID(LOGIN_ID);
            details.setShouldRememberPassword(true);
            if (!client.isConnected()) reconnect();
            user.logOn(details);
            LoggedOnCallback answer = answer(loggedOn);
            cell = answer.getCellID();
            EResult result = answer.getResult();
            switch (result) {
                case OK: return;
                case AccessDenied:
                case InvalidPassword:
                case Expired:
                case Revoked: throw new SteamException(Kind.SIGNED_OUT, "log on: " + result);
                default: throw new SteamException(kind(result), "log on: " + result);
            }
        }

        @Override
        public Ownership ownership(int app, int depot) throws SteamException {
            SteamApps apps = client.getHandler(SteamApps.class);
            EResult game = answer(apps.getAppOwnershipTicket(app).toFuture()).getResult();
            Log.i(LauncherActivity.TAG, "Steam: app " + app + ": " + game);
            if (denied(game)) return Ownership.NOT_OWNED;
            if (game != EResult.OK) throw new SteamException(kind(game), "ownership: " + game);
            // (the editions are depots of the one app, and Steam gives a depot's key only to an account that has it)
            EResult edition = answer(apps.getDepotDecryptionKey(depot, app).toFuture()).getResult();
            Log.i(LauncherActivity.TAG, "Steam: depot " + depot + ": " + edition);
            if (denied(edition)) return Ownership.OTHER_EDITION;
            if (edition != EResult.OK) throw new SteamException(kind(edition), "depot key: " + edition);
            return Ownership.OWNED;
        }

        @Override
        public Depot depot(int app, int depot) throws SteamException {
            return new JavaSteamDepot(client, cell, app, depot);
        }

        @Override
        public Cloud cloud(int app, long device) {
            return new JavaSteamCloud(client, cell, app, device);
        }

        @Override
        public void close() {
            if (!open) return;
            lose();
            Thread end = new Thread(() -> { // (Android lets nobody use the network on the thread that draws)
                try {
                    user.logOff();
                } catch (RuntimeException e) {
                    // (it was never signed in, or is gone already)
                }
                client.disconnect();
                open = false;
            }, "steam-close");
            end.setDaemon(true);
            end.start();
        }
    }

    // ---- JavaSteam's answers and errors

    interface Call<T> {
        CompletableFuture<T> make() throws Exception;
    }

    static boolean denied(EResult result) {
        return result == EResult.AccessDenied || result == EResult.Blocked;
    }

    static <T> CompletableFuture<T> calling(Call<T> call) throws SteamException {
        try {
            return call.make();
        } catch (Exception e) {
            throw failure(e);
        }
    }

    static <T> T answer(Future<T> pending) throws SteamException {
        return answer(pending, ANSWER_SECONDS);
    }

    static <T> T answer(Future<T> pending, int seconds) throws SteamException {
        try {
            return pending.get(seconds, TimeUnit.SECONDS);
        } catch (CancellationException e) { // (what waited for an answer when the connection went)
            throw new SteamException(Kind.NO_CONNECTION, "no answer any more");
        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            throw failure(e);
        }
    }

    private static SteamException failure(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SteamException) return (SteamException) t;
            if (t instanceof AuthenticationException && ((AuthenticationException) t).getResult() != null) {
                EResult result = ((AuthenticationException) t).getResult();
                return new SteamException(kind(result), "sign-in: " + result);
            }
            if (t instanceof TimeoutException || t instanceof CancellationException || t instanceof AsyncJobFailedException) return new SteamException(Kind.NO_CONNECTION, "no answer");
        }
        while (e.getCause() != null) e = e.getCause();
        // (its class alone: what a library writes into a message isn't known to be free of secrets)
        return new SteamException(e instanceof java.io.IOException ? Kind.NO_CONNECTION : Kind.OTHER, e.getClass().getName());
    }

    static Kind kind(EResult result) {
        switch (result) {
            case InvalidPassword:
            case AccountNotFound: return Kind.WRONG_PASSWORD;
            case InvalidLoginAuthCode:
            case TwoFactorCodeMismatch: return Kind.WRONG_CODE;
            case RateLimitExceeded:
            case AccountLoginDeniedThrottle: return Kind.TOO_MANY_TRIES;
            case Expired:
            case FileNotFound: return Kind.EXPIRED;
            case NoConnection:
            case ServiceUnavailable:
            case TryAnotherCM:
            case Timeout: return Kind.NO_CONNECTION;
            default: return Kind.OTHER;
        }
    }
}
