package com.tutorhub.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.ApiTestSupport;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** IOC 939 acceptance: organization A can neither read nor change data of organization B. */
public class TenantIsolationTests extends ApiTestSupport {

    private Account admin;
    private Account a;
    private Account b;
    private UUID roomOfB;

    @BeforeEach
    void twoCentersWithTheSameData() {
        admin = superAdmin();
        a = centerOwner("Trung tâm Trùng Tên", admin);
        b = centerOwner("Trung tâm Trùng Tên", admin);
        createRoom(a, "Phòng 101");
        roomOfB = createRoom(b, "Phòng 101");
    }

    @Test
    void ownerSeesOnlyTheirOwnOrganization() {
        assertThat(uuid(expect(200, get("/api/organization", a.token())).body().path("id"))).isEqualTo(a.orgId());
        assertThat(uuid(expect(200, get("/api/organization", b.token())).body().path("id"))).isEqualTo(b.orgId());
        assertThat(a.orgId()).isNotEqualTo(b.orgId());
    }

    @Test
    void changingOwnOrganizationLeavesTheOtherUntouched() {
        expect(200, patch("/api/organization", a.token(), Map.of("id", b.orgId(), "orgId", b.orgId(), "name", "Tên mới",
                "bankAccount", Map.of("bin", "970436", "accountNo", "0123456789", "accountName", "NGUYEN VAN A"))));

        var other = get("/api/organization", b.token()).body();
        assertThat(other.path("name").asString()).isEqualTo("Trung tâm Trùng Tên");
        assertThat(other.path("bankAccountNo").isNull()).isTrue();
    }

    @Test
    void roomsOfAnotherOrganizationCannotBeListedOrChanged() {
        var list = expect(200, get("/api/rooms", a.token())).body();
        assertThat(list).hasSize(1);
        assertThat(uuid(list.get(0).path("id"))).isNotEqualTo(roomOfB);

        Result attack = patch("/api/rooms/" + roomOfB, a.token(),
                Map.of("name", "Bị sửa", "capacity", 1, "status", "ARCHIVED"));
        assertThat(attack.status()).isEqualTo(404);
        assertThat(attack.code()).isEqualTo("NOT_FOUND");

        var room = get("/api/rooms", b.token()).body().get(0);
        assertThat(room.path("name").asString()).isEqualTo("Phòng 101");
        assertThat(room.path("capacity").asInt()).isEqualTo(20);
        assertThat(room.path("status").asString()).isEqualTo("ACTIVE");
    }

    @Test
    void organizationIdSentByTheClientIsIgnored() {
        expect(201, call(HttpMethod.POST, "/api/rooms?orgId=" + b.orgId(), a.token(),
                Map.of("name", "Phòng 102", "capacity", 10, "orgId", b.orgId(), "org_id", b.orgId())));

        assertThat(get("/api/rooms?orgId=" + b.orgId(), a.token()).body()).hasSize(2);
        assertThat(get("/api/rooms", b.token()).body()).hasSize(1);
    }

    @Test
    void teachersAndInvitationsOfAnotherOrganizationAreProtected() {
        Account teacherOfB = teacherOf(b);
        String invited = newEmail("invited");
        UUID invitationOfB = uuid(expect(201,
                post("/api/teachers/invitations", b.token(), Map.of("email", invited))).body().path("id"));

        assertThat(expect(200, get("/api/teachers", a.token())).body()).isEmpty();
        assertThat(expect(200, get("/api/teachers/invitations", a.token())).body()).isEmpty();
        expect(404, patch("/api/teachers/" + teacherOfB.membershipId() + "/status", a.token(),
                Map.of("status", "LOCKED")));
        expect(404, call(HttpMethod.DELETE, "/api/teachers/invitations/" + invitationOfB, a.token(), null));

        assertThat(get("/api/teachers", b.token()).body().get(0).path("status").asString()).isEqualTo("ACTIVE");
        assertThat(get("/api/teachers/invitations", b.token()).body()).hasSize(1);
        expect(200, get("/api/users/me", teacherOfB.token()));
    }

    @Test
    void sessionCannotSwitchToSomeoneElsesMembership() {
        Result result = post("/api/auth/switch-organization", a.token(),
                Map.of("membershipId", b.membershipId()), a.cookie());
        assertThat(result.status()).isEqualTo(403);
        assertThat(result.refreshCookie()).isNull();
    }

    @Test
    void tokenWithAChangedOrganizationIsRejected() {
        String[] mine = a.token().split("\\.");
        String[] theirs = b.token().split("\\.");
        expect(401, get("/api/organization", mine[0] + "." + theirs[1] + "." + mine[2]));
    }

    @Test
    void onePersonInTwoOrganizationsSeesOnlyTheSelectedOne() {
        expect(201, post("/api/teachers/invitations", b.token(), Map.of("email", a.email())));
        expect(204, post("/api/auth/invitations/accept", null, Map.of("token", inbox.token(a.email(), 2))));

        var memberships = get("/api/users/me", a.token()).body().path("memberships");
        assertThat(memberships).hasSize(2);
        UUID teaching = uuid(memberships.get(1).path("id"));

        Result switched = expect(200,
                post("/api/auth/switch-organization", a.token(), Map.of("membershipId", teaching), a.cookie()));
        String teacherToken = switched.body().path("accessToken").asString();
        var me = get("/api/users/me", teacherToken).body();
        assertThat(uuid(me.path("organization").path("id"))).isEqualTo(b.orgId());
        assertThat(me.path("role").asString()).isEqualTo("TEACHER");

        // OWNER in A gives no owner rights in B, and the choice survives a refresh.
        expect(403, get("/api/rooms", teacherToken));
        Result refreshed = expect(200, post("/api/auth/refresh", null, null, switched.refreshCookie()));
        assertThat(uuid(refreshed.body().path("membershipId"))).isEqualTo(teaching);
    }

    @Test
    void rolesAreEnforced() {
        Account teacher = teacherOf(b);
        for (String path : new String[] {"/api/organization", "/api/teachers", "/api/rooms"}) {
            assertThat(get(path, null).status()).as("anonymous " + path).isEqualTo(401);
            assertThat(get(path, teacher.token()).status()).as("teacher " + path).isEqualTo(403);
            assertThat(get(path, admin.token()).status()).as("super admin " + path).isEqualTo(403);
        }
        expect(403, get("/api/admin/organizations", a.token()));
        expect(403, post("/api/admin/organizations/" + a.orgId() + "/subscriptions", a.token(),
                Map.of("plan", "BUSINESS", "months", 12)));
    }

    @Test
    void lockingTakesEffectOnTokensAlreadyIssued() {
        Account teacher = teacherOf(b);
        expect(200, patch("/api/teachers/" + teacher.membershipId() + "/status", b.token(), Map.of("status", "LOCKED")));
        Result denied = get("/api/users/me", teacher.token());
        assertThat(denied.status()).isEqualTo(403);
        assertThat(denied.code()).isEqualTo("ACCESS_LOCKED");
        expect(403, post("/api/auth/refresh", null, null, teacher.cookie()));

        jdbc.update("update organizations set status = 'LOCKED' where id = ?", b.orgId());
        expect(403, get("/api/organization", b.token()));
        expect(200, get("/api/organization", a.token()));
    }

    private UUID createRoom(Account owner, String name) {
        return uuid(expect(201, post("/api/rooms", owner.token(), Map.of("name", name, "capacity", 20)))
                .body().path("id"));
    }
}
