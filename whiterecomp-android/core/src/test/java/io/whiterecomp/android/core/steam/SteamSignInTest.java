// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: each way to sign in to Steam and each way it fails, against a scripted SteamPort; what is kept of it, and what never is.
package io.whiterecomp.android.core.steam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.steam.SteamException.Kind;
import io.whiterecomp.android.core.steam.SteamSignIn.Stage;
import io.whiterecomp.android.core.steam.SteamSignIn.Status;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class SteamSignInTest {
    private static final class Kept implements SteamAccount.Store {
        volatile String text = "";
        boolean full;

        @Override
        public String read() {
            return text;
        }

        @Override
        public void write(String now) throws IOException {
            if (full) throw new IOException("no space left");
            text = now;
        }
    }

    private final ScriptedSteam steam = new ScriptedSteam();
    private final Kept kept = new Kept();
    private final SteamAccount account = new SteamAccount(kept);
    private final List<String> log = Collections.synchronizedList(new ArrayList<>());
    private final SteamSignIn signIn = new SteamSignIn(steam, account, work -> {
        Thread thread = new Thread(work);
        thread.setDaemon(true);
        thread.start();
    }, e -> log.add(e.toString()));

    @AfterEach
    void nothingSecretIsLoggedOrLeftOpen() throws InterruptedException {
        signIn.cancel();
        while (steam.stillOpen() > 0) Thread.sleep(1); // (@Timeout ends a wait for one that is never closed)
        assertFalse(log.toString().contains("secret-token") || log.toString().contains("pass word"), log.toString());
        assertFalse(kept.text.contains("pass word"), "the password is never kept");
    }

    private Status until(Predicate<Status> there) {
        while (true) {
            Status now = signIn.status();
            if (there.test(now)) return now;
            Thread.onSpinWait();
        }
    }

    private Status until(Stage stage) {
        return until(s -> s.stage() == stage);
    }

    private void byPassword() {
        signIn.byPassword(" cid ", " pass word ");
    }

    // ---- QR

    @Test
    void aScannedCodeSignsIn() {
        steam.qr.add((codes, s) -> {
            codes.accept("https://s.team/q/1");
            return ScriptedSteam.TOKEN;
        });
        signIn.byQr();
        assertEquals("", until(Stage.IDLE).problem());
        assertTrue(account.signedIn());
        assertEquals("cid", account.name());
        assertEquals("292120/292122", steam.asked);
    }

    @Test
    void aRenewedCodeTakesTheOldOnesPlace() {
        steam.qr.add((codes, s) -> {
            codes.accept("https://s.team/q/1");
            until(now -> now.qr().endsWith("1"));
            codes.accept("https://s.team/q/2");
            return s.waitForGood();
        });
        signIn.byQr();
        assertEquals(Stage.QR, until(now -> now.qr().equals("https://s.team/q/2")).stage());
    }

    @Test
    void aCodeThatRanOutIsFollowedByAnother() {
        steam.qr.add((codes, s) -> {
            codes.accept("old");
            throw new SteamException(Kind.EXPIRED, "scripted");
        });
        steam.qr.add((codes, s) -> {
            codes.accept("new");
            return s.waitForGood();
        });
        signIn.byQr();
        until(now -> now.qr().equals("new"));
        assertEquals(1, steam.stillOpen());
    }

    @Test
    void aPageLeftOpenDoesNotAskSteamForEver() {
        for (int i = 0; i < SteamSignIn.QR_ROUNDS; i++) {
            steam.qr.add((codes, s) -> {
                throw new SteamException(Kind.EXPIRED, "scripted");
            });
        }
        signIn.byQr();
        assertTrue(until(Stage.IDLE).problem().contains("in time"));
        assertTrue(steam.qr.isEmpty());
        assertFalse(account.signedIn());
    }

    @Test
    void aConnectionLostWhileTheCodeIsUpIsMadeAnew() {
        steam.qr.add((codes, s) -> {
            codes.accept("old");
            throw new SteamException(Kind.NO_CONNECTION, "scripted");
        });
        steam.qr.add((codes, s) -> ScriptedSteam.TOKEN);
        signIn.byQr();
        until(Stage.IDLE);
        assertTrue(account.signedIn());
    }

    @Test
    void withoutInternetItSaysSoAtOnce() {
        steam.connectFails = Kind.NO_CONNECTION;
        signIn.byQr();
        assertTrue(until(Stage.IDLE).problem().contains("can't be reached"));
    }

    // ---- password and Steam Guard

    @Test
    void aPasswordAloneSignsInWhereSteamGuardIsOff() {
        steam.password = (guard, s) -> ScriptedSteam.TOKEN;
        byPassword();
        assertEquals("", until(Stage.IDLE).problem());
        assertTrue(account.signedIn());
    }

    @Test
    void aWrongPasswordIsSaidAndAnotherTryWorks() {
        steam.password = (guard, s) -> ScriptedSteam.TOKEN;
        signIn.byPassword("cid", "wrong");
        assertTrue(until(Stage.IDLE).problem().contains("account name or password"));
        byPassword();
        assertEquals("", until(Stage.IDLE).problem());
        assertTrue(account.signedIn());
    }

    @Test
    void theSteamAppsApprovalIsWaitedFor() {
        steam.password = (guard, s) -> {
            guard.approveInApp(null);
            return s.waitForGood();
        };
        byPassword();
        assertFalse(until(Stage.APPROVE).codeTaken());
        assertFalse(account.signedIn());
    }

    @Test
    void aCodeInPlaceOfTheApprovalIsTakenAndAWrongOneAskedForAgain() {
        java.util.concurrent.CompletableFuture<Boolean> right = new java.util.concurrent.CompletableFuture<>();
        steam.password = (guard, s) -> {
            guard.approveInApp(code -> {
                if (!code.equals("ABCDE")) throw new SteamException(Kind.WRONG_CODE, "scripted");
                right.complete(true);
            });
            right.join();
            return ScriptedSteam.TOKEN;
        };
        byPassword();
        until(Status::codeTaken);
        signIn.code("XXXXX");
        assertEquals(Stage.APPROVE, until(now -> now.problem().contains("code wasn't right")).stage());
        signIn.code(" ABCDE ");
        assertEquals("", until(Stage.IDLE).problem());
        assertTrue(account.signedIn());
    }

    @Test
    void aCodeSentByEmailIsTypedAndAWrongOneAskedForAgain() {
        steam.password = (guard, s) -> {
            boolean again = false;
            while (!guard.code("c***@example.com", again).equals("ABCDE")) again = true;
            return ScriptedSteam.TOKEN;
        };
        byPassword();
        assertEquals("c***@example.com", until(Stage.CODE).email());
        signIn.code("XXXXX");
        until(now -> now.problem().contains("code wasn't right"));
        signIn.code("ABCDE");
        until(Stage.IDLE);
        assertTrue(account.signedIn());
    }

    @Test
    void tooManyTriesAreSaid() {
        steam.password = (guard, s) -> {
            throw new SteamException(Kind.TOO_MANY_TRIES, "scripted");
        };
        byPassword();
        assertTrue(until(Stage.IDLE).problem().contains("wait a while"));
    }

    // ---- the game, and what is kept

    @Test
    void anAccountWithoutTheGameIsNotKept() {
        steam.ownership = SteamPort.Ownership.NOT_OWNED;
        steam.qr.add((codes, s) -> ScriptedSteam.TOKEN);
        signIn.byQr();
        assertTrue(until(Stage.IDLE).problem().contains("cid doesn't own"));
        assertEquals("", kept.text);
    }

    @Test
    void anotherRegionalEditionIsNamedAsThat() {
        steam.ownership = SteamPort.Ownership.OTHER_EDITION;
        steam.qr.add((codes, s) -> ScriptedSteam.TOKEN);
        signIn.byQr();
        assertTrue(until(Stage.IDLE).problem().contains("another regional edition"));
        assertEquals("", kept.text);
    }

    @Test
    void aFullDeviceIsSaid() {
        kept.full = true;
        steam.qr.add((codes, s) -> ScriptedSteam.TOKEN);
        signIn.byQr();
        assertTrue(until(Stage.IDLE).problem().contains("storage may be full"));
        assertFalse(account.signedIn());
    }

    @Test
    void aCancelledSignInKeepsNothingAndLetsAnotherBegin() {
        steam.password = (guard, s) -> {
            guard.code("", false);
            return ScriptedSteam.TOKEN;
        };
        byPassword();
        until(Stage.CODE);
        signIn.cancel();
        assertEquals(new Status(Stage.IDLE, "", "", false, ""), signIn.status());
        assertEquals("", kept.text);
        steam.qr.add((codes, s) -> ScriptedSteam.TOKEN);
        signIn.byQr();
        until(Stage.IDLE);
        assertTrue(account.signedIn());
    }

    // ---- the account afterwards

    @Test
    void aTokenThatSteamRevokedSignsOutAndAsksAgain() throws IOException {
        account.keep(ScriptedSteam.TOKEN);
        steam.logOnFails = Kind.SIGNED_OUT;
        assertEquals(Kind.SIGNED_OUT, assertThrows(SteamException.class, () -> account.open(steam)).kind());
        assertFalse(account.signedIn());
        assertTrue(account.endedBySteam());
        assertFalse(kept.text.contains("secret-token"));
    }

    @Test
    void aSteamThatCannotBeReachedLeavesTheAppSignedIn() throws IOException {
        account.keep(ScriptedSteam.TOKEN);
        steam.logOnFails = Kind.NO_CONNECTION;
        assertThrows(SteamException.class, () -> account.open(steam));
        assertTrue(account.signedIn());
    }

    @Test
    void theKeptTokenOpensASignedInConnection() throws IOException {
        account.keep(ScriptedSteam.TOKEN);
        account.open(steam).close();
        assertEquals(ScriptedSteam.TOKEN, steam.loggedOn);
        account.signOut();
        assertFalse(account.signedIn() || account.endedBySteam());
        assertEquals(Kind.SIGNED_OUT, assertThrows(SteamException.class, () -> account.open(steam)).kind());
    }

    @Test
    void aTokenNeverWritesItselfOut() {
        assertFalse(ScriptedSteam.TOKEN.toString().contains("secret"));
    }
}
