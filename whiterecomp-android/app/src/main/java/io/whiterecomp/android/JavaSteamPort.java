// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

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
import in.dragonbra.javasteam.steam.authentication.IAuthenticator;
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
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamException.Kind;
import io.whiterecomp.android.core.steam.SteamPort;
import io.whiterecomp.android.core.steam.SteamToken;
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

    @Override
    public Connection connect() throws SteamException {
        Session session = new Session();
        try {
            answer(session.connected);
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
        final CompletableFuture<Boolean> connected = new CompletableFuture<>();
        private final CompletableFuture<LoggedOnCallback> loggedOn = new CompletableFuture<>();
        /** Never completed but by an error: the connection is gone. */
        private final CompletableFuture<Object> lost = new CompletableFuture<>();
        private volatile boolean open = true;

        Session() {
            CallbackManager callbacks = new CallbackManager(client);
            callbacks.subscribe(ConnectedCallback.class, c -> connected.complete(true));
            callbacks.subscribe(DisconnectedCallback.class, c -> lose());
            callbacks.subscribe(LoggedOnCallback.class, loggedOn::complete);
            Thread pump = new Thread(() -> {
                client.connect();
                while (open) callbacks.runWaitCallbacks(250L);
            }, "steam");
            pump.setDaemon(true);
            pump.start();
        }

        private void lose() {
            SteamException gone = new SteamException(Kind.NO_CONNECTION, "disconnected");
            connected.completeExceptionally(gone);
            loggedOn.completeExceptionally(gone);
            lost.completeExceptionally(gone);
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
            CompletableFuture<CredentialsAuthSession> begun = new CompletableFuture<>();
            AuthSessionDetails details = details();
            details.username = account;
            details.password = password;
            details.authenticator = new IAuthenticator() {
                @Override
                public CompletableFuture<Boolean> acceptDeviceConfirmation() {
                    CredentialsAuthSession session = begun.join(); // (complete: Steam Guard is asked about after that)
                    guard.approveInApp(takesDeviceCode(session) ? code -> answer(calling(() ->
                            session.sendSteamGuardCode(code, EAuthSessionGuardType.k_EAuthSessionGuardType_DeviceCode))) : null);
                    return CompletableFuture.completedFuture(true);
                }

                @Override
                public CompletableFuture<String> getDeviceCode(boolean again) {
                    return typed(guard, "", again);
                }

                @Override
                public CompletableFuture<String> getEmailCode(String email, boolean again) {
                    return typed(guard, email == null || email.isEmpty() ? "your e-mail address" : email, again);
                }
            };
            begun.complete(answer(calling(() -> new SteamAuthentication(client).beginAuthSessionViaCredentials(details))));
            return approved(begun.join());
        }

        private static CompletableFuture<String> typed(Guard guard, String email, boolean again) {
            CompletableFuture<String> code = new CompletableFuture<>();
            Thread wait = new Thread(() -> { // (JavaSteam's few threads aren't for waiting on a person)
                try {
                    code.complete(guard.code(email, again));
                } catch (SteamException e) {
                    code.completeExceptionally(e);
                }
            }, "steam-guard");
            wait.setDaemon(true);
            wait.start();
            return code;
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

        /** Waits as long as Steam lets the sign-in stand, or until the connection is gone. */
        private SteamToken approved(AuthSession session) throws SteamException {
            CompletableFuture<AuthPollResult> poll = calling(session::pollingWaitForResult);
            try {
                CompletableFuture.anyOf(poll, lost).get();
                AuthPollResult result = poll.join();
                return new SteamToken(result.getAccountName(), result.getRefreshToken());
            } catch (InterruptedException | ExecutionException e) {
                poll.cancel(true);
                throw failure(e);
            }
        }

        @Override
        public void logOn(SteamToken token) throws SteamException {
            LogOnDetails details = new LogOnDetails();
            details.setUsername(token.account());
            details.setAccessToken(token.secret());
            details.setLoginID(LOGIN_ID);
            details.setShouldRememberPassword(true);
            user.logOn(details);
            EResult result = answer(loggedOn).getResult();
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

        private static boolean denied(EResult result) {
            return result == EResult.AccessDenied || result == EResult.Blocked;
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

    private interface Call<T> {
        CompletableFuture<T> make() throws Exception;
    }

    private static <T> CompletableFuture<T> calling(Call<T> call) throws SteamException {
        try {
            return call.make();
        } catch (Exception e) {
            throw failure(e);
        }
    }

    private static <T> T answer(Future<T> pending) throws SteamException {
        try {
            return pending.get(ANSWER_SECONDS, TimeUnit.SECONDS);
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
            if (t instanceof TimeoutException) return new SteamException(Kind.NO_CONNECTION, "no answer");
        }
        while (e.getCause() != null) e = e.getCause();
        // (its class alone: what a library writes into a message isn't known to be free of secrets)
        return new SteamException(e instanceof java.io.IOException ? Kind.NO_CONNECTION : Kind.OTHER, e.getClass().getName());
    }

    private static Kind kind(EResult result) {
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
