package com.tutorhub.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.ApiTestSupport;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class AccountFlowTests extends ApiTestSupport {

    @Test
    void registerVerifyLoginRefreshLogout() {
        String email = newEmail("flow");
        expect(201, register(email.toUpperCase(), "Lớp Toán Thầy Đức"));

        Result early = post("/api/auth/login", null, Map.of("email", email, "password", PASSWORD));
        assertThat(early.status()).isEqualTo(403);
        assertThat(early.code()).isEqualTo("EMAIL_NOT_VERIFIED");

        String token = inbox.token(email, 1);
        expect(204, post("/api/auth/verify-email", null, Map.of("token", token)));
        assertThat(expect(400, post("/api/auth/verify-email", null, Map.of("token", token))).code())
                .isEqualTo("INVALID_TOKEN");

        Account account = login(email, PASSWORD);
        assertThat(account.cookie().isHttpOnly()).isTrue();
        assertThat(account.cookie().getAttribute("SameSite")).isEqualTo("Strict");
        var me = get("/api/users/me", account.token()).body();
        assertThat(me.path("role").asString()).isEqualTo("OWNER");
        assertThat(me.path("organization").path("plan").path("code").asString()).isEqualTo("FREE");
        assertThat(me.path("organization").path("plan").path("maxStudents").asInt()).isEqualTo(60);
        assertThat(me.toString()).doesNotContain("password").doesNotContain("$2a$");
        assertThat(get("/api/organization", account.token()).body().path("slug").asString())
                .startsWith("lop-toan-thay-duc-");

        Result refreshed = expect(200, post("/api/auth/refresh", null, null, account.cookie()));
        expect(204, post("/api/auth/logout", null, null, refreshed.refreshCookie()));
        expect(401, post("/api/auth/refresh", null, null, refreshed.refreshCookie()));
        expect(401, post("/api/auth/refresh", null, null));
    }

    @Test
    void secretsAreStoredOnlyAsHashes() {
        Account account = owner("Lớp Văn");
        String hash = jdbc.queryForObject("select password_hash from users where email = ?", String.class,
                account.email());
        assertThat(hash).startsWith("$2a$");
        assertThat(jdbc.queryForObject("select count(*) from refresh_tokens where token_hash = ?", Integer.class,
                account.cookie().getValue())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from auth_tokens where token_hash = ?", Integer.class,
                inbox.token(account.email(), 1))).isZero();
    }

    @Test
    void replacedRefreshTokenIsAcceptedBrieflyThenRevokesTheSession() {
        Account account = owner("Lớp Lý");
        Result second = expect(200, post("/api/auth/refresh", null, null, account.cookie()));
        expect(200, post("/api/auth/refresh", null, null, account.cookie())); // another tab, same moment

        jdbc.update("update refresh_tokens set rotated_at = rotated_at - interval '1' minute where rotated_at is not null");
        expect(401, post("/api/auth/refresh", null, null, account.cookie()));
        expect(401, post("/api/auth/refresh", null, null, second.refreshCookie()));
    }

    @Test
    void passwordResetIsSingleUseAndEndsSessions() {
        Account account = owner("Lớp Hóa");
        expect(202, post("/api/auth/forgot-password", null, Map.of("email", account.email())));
        String oldToken = inbox.token(account.email(), 2);
        expect(202, post("/api/auth/forgot-password", null, Map.of("email", account.email())));
        String token = inbox.token(account.email(), 3);

        expect(400, post("/api/auth/reset-password", null, Map.of("token", oldToken, "password", "mat-khau-moi")));
        expect(204, post("/api/auth/reset-password", null, Map.of("token", token, "password", "mat-khau-moi")));
        expect(400, post("/api/auth/reset-password", null, Map.of("token", token, "password", "lan-thu-hai")));

        expect(401, post("/api/auth/refresh", null, null, account.cookie()));
        expect(401, post("/api/auth/login", null, Map.of("email", account.email(), "password", PASSWORD)));
        login(account.email(), "mat-khau-moi");
    }

    @Test
    void expiredLinkIsRejected() {
        String email = newEmail("expired");
        register(email, "Lớp Sử");
        String token = inbox.token(email, 1);
        jdbc.update("update auth_tokens set expires_at = created_at where user_id = (select id from users where email = ?)",
                email);
        expect(400, post("/api/auth/verify-email", null, Map.of("token", token)));

        expect(202, post("/api/auth/resend-verification", null, Map.of("email", email)));
        expect(204, post("/api/auth/verify-email", null, Map.of("token", inbox.token(email, 2))));
    }

    @Test
    void unknownEmailIsNotRevealed() {
        String unknown = newEmail("unknown");
        expect(202, post("/api/auth/forgot-password", null, Map.of("email", unknown)));
        expect(202, post("/api/auth/resend-verification", null, Map.of("email", unknown)));
        Result result = post("/api/auth/login", null, Map.of("email", unknown, "password", PASSWORD));
        assertThat(result.status()).isEqualTo(401);
        assertThat(result.code()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(inbox.count(unknown)).isZero();
    }

    @Test
    void invalidRegistrationsAreRejected() {
        String email = newEmail("dup");
        expect(201, register(email, "Lớp Một"));
        assertThat(expect(409, register(email.toUpperCase(), "Lớp Hai")).code()).isEqualTo("EMAIL_TAKEN");

        Result invalid = post("/api/auth/register", null, Map.of("fullName", " ", "email", "khong-phai-email",
                "password", "ngan", "organizationName", "Lớp"));
        assertThat(invalid.status()).isEqualTo(400);
        assertThat(invalid.body().path("errors")).hasSize(3);

        // 40 characters but 120 bytes: BCrypt would ignore the end of it.
        assertThat(expect(400, post("/api/auth/register", null, Map.of("fullName", "A", "email", newEmail("long"),
                "password", "ệ".repeat(40), "organizationName", "Lớp"))).code()).isEqualTo("PASSWORD_TOO_LONG");
    }

    @Test
    void repeatedLoginsAreLimited() {
        Account account = owner("Lớp Địa");
        Map<String, String> wrong = Map.of("email", account.email(), "password", "sai-mat-khau");
        for (int i = 0; i < 10; i++) {
            expect(401, callFrom("203.0.113.7", HttpMethod.POST, "/api/auth/login", null, wrong));
        }
        expect(429, callFrom("203.0.113.7", HttpMethod.POST, "/api/auth/login", null, wrong));
        login(account.email(), PASSWORD); // the real owner elsewhere is not locked out
    }

    @Test
    void invalidTokensAreUnauthorized() {
        expect(401, get("/api/users/me", null));
        expect(401, get("/api/users/me", "khong.phai.jwt"));
        expect(401, get("/api/users/me",
                "eyJhbGciOiJub25lIn0.eyJzdWIiOiIwMDAwMDAwMC0wMDAwLTAwMDAtMDAwMC0wMDAwMDAwMDAwMDAifQ."));
    }
}
