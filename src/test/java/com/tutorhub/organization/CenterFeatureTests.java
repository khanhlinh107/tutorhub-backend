package com.tutorhub.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.organization.entity.Role;
import com.tutorhub.organization.service.OrganizationService;
import com.tutorhub.plan.entity.PlanCode;
import com.tutorhub.plan.service.PlanService;
import com.tutorhub.support.ApiTestSupport;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

/** Plans (FR26), teachers and rooms (FR03). */
class CenterFeatureTests extends ApiTestSupport {

    @Autowired
    private PlanService plans;
    @Autowired
    private OrganizationService organizations;

    private Account admin;

    @BeforeEach
    void createAdmin() {
        admin = superAdmin();
    }

    @Test
    void teachersAndRoomsNeedBusinessPlanAndCenterModel() {
        Account owner = owner("Lớp nhỏ");
        Map<String, Object> room = Map.of("name", "P1", "capacity", 10);
        assertThat(expect(403, post("/api/rooms", owner.token(), room)).code()).isEqualTo("PLAN_UPGRADE_REQUIRED");
        assertThat(expect(403, patch("/api/organization", owner.token(), Map.of("model", "CENTER"))).code())
                .isEqualTo("PLAN_UPGRADE_REQUIRED");

        activate(owner, "PREMIUM");
        assertThat(expect(403, post("/api/teachers/invitations", owner.token(), Map.of("email", newEmail("t"))))
                .code()).isEqualTo("PLAN_UPGRADE_REQUIRED");

        activate(owner, "BUSINESS");
        assertThat(expect(403, post("/api/rooms", owner.token(), room)).code()).isEqualTo("CENTER_MODEL_REQUIRED");
        expect(200, patch("/api/organization", owner.token(), Map.of("model", "CENTER")));
        expect(201, post("/api/rooms", owner.token(), room));
    }

    @Test
    void expiredBusinessPlanBlocksTeachersButKeepsData() {
        Account owner = centerOwner("Trung tâm hết hạn", admin);
        Account teacher = teacherOf(owner);
        expect(201, post("/api/rooms", owner.token(), Map.of("name", "P1", "capacity", 10)));

        jdbc.update("update subscriptions set starts_at = starts_at - interval '60' day, "
                + "ends_at = ends_at - interval '60' day where org_id = ?", owner.orgId());
        assertThat(expect(403, get("/api/users/me", teacher.token())).code()).isEqualTo("PLAN_UPGRADE_REQUIRED");
        expect(403, get("/api/rooms", owner.token()));
        assertThat(get("/api/organization", owner.token()).body().path("plan").path("code").asString())
                .isEqualTo("FREE");

        activate(owner, "BUSINESS");
        expect(200, get("/api/users/me", teacher.token()));
        assertThat(get("/api/rooms", owner.token()).body()).hasSize(1);
        assertThat(get("/api/teachers", owner.token()).body()).hasSize(1);
    }

    @Test
    void teacherOfAnExpiredCenterCanStillUseTheirOwnClass() {
        Account center = centerOwner("Trung tâm cũ", admin);
        Account teacher = teacherOf(center);
        Account other = centerOwner("Trung tâm mới", admin);
        expect(201, post("/api/teachers/invitations", other.token(), Map.of("email", teacher.email())));
        expect(204, post("/api/auth/invitations/accept", null, Map.of("token", inbox.token(teacher.email(), 2))));

        jdbc.update("update subscriptions set starts_at = starts_at - interval '60' day, "
                + "ends_at = ends_at - interval '60' day where org_id = ?", center.orgId());
        assertThat(login(teacher.email(), PASSWORD).orgId()).isEqualTo(other.orgId());
    }

    /** Regression: a start time rounded up by the database made a new plan look inactive for a moment. */
    @Test
    void activatedPlanWorksImmediately() {
        UUID adminId = jdbc.queryForObject("select id from users where email = ?", UUID.class, admin.email());
        CurrentUser caller = new CurrentUser(adminId, null, null, Role.SUPER_ADMIN);
        for (int i = 0; i < 300; i++) {
            UUID orgId = organizations.create("Kích hoạt").getId();
            plans.activate(caller, orgId, PlanCode.BUSINESS, 1, null);
            assertThat(plans.currentPlan(orgId)).as("run " + i).isEqualTo(PlanCode.BUSINESS);
        }
    }

    @Test
    void samePlanExtendsAndOnlyOneSubscriptionRuns() {
        Account owner = owner("Lớp gia hạn");
        String first = activate(owner, "PREMIUM").body().path("endsAt").asString();
        String second = activate(owner, "PREMIUM").body().path("endsAt").asString();
        assertThat(second).isGreaterThan(first);
        assertThat(jdbc.queryForObject("select count(*) from subscriptions where org_id = ? and active_marker = true",
                Integer.class, owner.orgId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from audit_events where org_id = ? and action = 'PLAN_ACTIVATED'",
                Integer.class, owner.orgId())).isEqualTo(2);

        expect(400, post(subscriptions(owner), admin.token(), Map.of("plan", "FREE", "months", 1)));
        expect(400, post(subscriptions(owner), admin.token(), Map.of("plan", "PREMIUM", "months", 0)));
        expect(404, post("/api/admin/organizations/00000000-0000-0000-0000-000000000000/subscriptions", admin.token(),
                Map.of("plan", "PREMIUM", "months", 1)));
    }

    @Test
    void invitationLifecycle() {
        Account owner = centerOwner("Trung tâm mời", admin);
        String email = newEmail("teacher");
        expect(201, post("/api/teachers/invitations", owner.token(), Map.of("email", email)));
        expect(201, post("/api/teachers/invitations", owner.token(), Map.of("email", email.toUpperCase())));
        assertThat(get("/api/teachers/invitations", owner.token()).body()).hasSize(1);

        // Emails are sent in the background, so wait for both before reading either.
        String newest = inbox.token(email, 2);
        String oldest = inbox.token(email, 1);
        expect(400, post("/api/auth/invitations/preview", null, Map.of("token", oldest)));
        var preview = expect(200, post("/api/auth/invitations/preview", null, Map.of("token", newest))).body();
        assertThat(preview.path("organizationName").asString()).isEqualTo("Trung tâm mời");
        assertThat(preview.path("accountExists").asBoolean()).isFalse();

        assertThat(expect(400, post("/api/auth/invitations/accept", null, Map.of("token", newest))).code())
                .isEqualTo("ACCOUNT_DETAILS_REQUIRED");
        Map<String, String> accept = Map.of("token", newest, "fullName", "Cô Lan", "password", PASSWORD);
        expect(204, post("/api/auth/invitations/accept", null, accept));
        expect(400, post("/api/auth/invitations/accept", null, accept));
        login(email, PASSWORD);
        assertThat(expect(409, post("/api/teachers/invitations", owner.token(), Map.of("email", email))).code())
                .isEqualTo("ALREADY_MEMBER");
    }

    @Test
    void cancelledInvitationCannotBeAccepted() {
        Account owner = centerOwner("Trung tâm hủy mời", admin);
        String email = newEmail("cancelled");
        var id = expect(201, post("/api/teachers/invitations", owner.token(), Map.of("email", email)))
                .body().path("id").asString();
        expect(204, call(HttpMethod.DELETE, "/api/teachers/invitations/" + id, owner.token(), null));
        expect(400, post("/api/auth/invitations/accept", null,
                Map.of("token", inbox.token(email, 1), "fullName", "X", "password", PASSWORD)));
    }

    @Test
    void invitationReplacesThePasswordOfAnUnverifiedAccount() {
        String email = newEmail("squatted");
        register(email, "Đăng ký hộ"); // someone else registered this address and never verified it
        Account owner = centerOwner("Trung tâm thật", admin);
        expect(201, post("/api/teachers/invitations", owner.token(), Map.of("email", email)));
        String token = inbox.token(email, 2);
        expect(204, post("/api/auth/invitations/accept", null,
                Map.of("token", token, "fullName", "Chủ hộp thư", "password", "mat-khau-cua-toi")));
        expect(401, post("/api/auth/login", null, Map.of("email", email, "password", PASSWORD)));
        login(email, "mat-khau-cua-toi");
    }

    @Test
    void roomValidation() {
        Account owner = centerOwner("Trung tâm phòng", admin);
        String id = expect(201, post("/api/rooms", owner.token(), Map.of("name", "P1", "capacity", 10)))
                .body().path("id").asString();
        assertThat(expect(409, post("/api/rooms", owner.token(), Map.of("name", " p1 ", "capacity", 5))).code())
                .isEqualTo("ROOM_NAME_TAKEN");
        expect(400, post("/api/rooms", owner.token(), Map.of("name", "P2", "capacity", 0)));
        expect(400, patch("/api/rooms/khong-phai-uuid", owner.token(), Map.of("capacity", 5)));
        var updated = expect(200, patch("/api/rooms/" + id, owner.token(), Map.of("status", "ARCHIVED"))).body();
        assertThat(updated.path("status").asString()).isEqualTo("ARCHIVED");
        assertThat(updated.path("capacity").asInt()).isEqualTo(10);
    }

    @Test
    void bankAccountIsValidatedAndAudited() {
        Account owner = owner("Lớp ngân hàng");
        expect(400, patch("/api/organization", owner.token(),
                Map.of("bankAccount", Map.of("bin", "97", "accountNo", "1", "accountName", ""))));
        expect(200, patch("/api/organization", owner.token(), Map.of("bankAccount",
                Map.of("bin", "970436", "accountNo", "0123456789", "accountName", "NGUYEN VAN A"))));
        assertThat(jdbc.queryForObject("select after_data from audit_events where org_id = ?", String.class,
                owner.orgId())).contains("0123456789");
    }

    private Result activate(Account owner, String plan) {
        return expect(201, post(subscriptions(owner), admin.token(), Map.of("plan", plan, "months", 1)));
    }

    private static String subscriptions(Account owner) {
        return "/api/admin/organizations/" + owner.orgId() + "/subscriptions";
    }
}
