package com.tutorhub.registration;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.support.ApiTestSupport;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** IOC 941 acceptance (FR06): families apply online and nobody is enrolled twice. */
public class RegistrationTests extends ApiTestSupport {

    @Test
    void aFamilyAppliesConfirmsTheEmailAndIsEnrolledOnApproval() {
        Account owner = owner("Lớp tuyển sinh");
        UUID classId = openClass(owner, "Toán 9A", 10);
        String email = newEmail("ph");

        assertThat(page(owner).at("/classes/0/fee").isNull()).isTrue();
        expect(200, patch("/api/classes/" + classId + "/fee-policy", owner.token(), Map.of(
                "from", YearMonth.now(BusinessTime.ZONE).toString(), "feeType", "MONTHLY", "unitPrice", 800_000,
                "excusedAbsenceRule", "DEDUCT")));
        assertThat(page(owner).at("/classes/0/fee/unitPrice").asInt()).isEqualTo(800_000);

        expect(202, submit(owner, classId, "Nguyễn Minh An", email));
        assertThat(pending(owner)).isEmpty();
        JsonNode verified = expect(200, verify(owner, email, 1)).body();
        assertThat(verified.path("className").asString()).isEqualTo("Toán 9A");
        expect(200, verify(owner, email, 1));

        JsonNode request = pending(owner).get(0);
        assertThat(request.path("studentName").asString()).isEqualTo("Nguyễn Minh An");
        assertThat(request.path("matches")).isEmpty();
        JsonNode approved = expect(200, decide(owner, request, Map.of("decision", "APPROVE"))).body();
        assertThat(approved.path("status").asString()).isEqualTo("APPROVED");

        assertThat(pending(owner)).isEmpty();
        JsonNode student = get("/api/students/" + approved.path("studentId").asString(), owner.token()).body();
        assertThat(student.path("enrollments").get(0).path("className").asString()).isEqualTo("Toán 9A");
        assertThat(student.path("guardians").get(0).path("guardian").path("email").asString()).isEqualTo(email);
        assertThat(student.path("guardians").get(0).path("relationship").asString()).isEqualTo("MOTHER");
        inbox.await(email, "đã được chấp nhận", 1);
        expectCode(409, "REGISTRATION_DECIDED", decide(owner, request, Map.of("decision", "REJECT")));
    }

    @Test
    void theSameFamilyHasOneOpenRequestPerStudentAndClass() throws Exception {
        Account owner = owner("Lớp gửi trùng");
        UUID classId = openClass(owner, "Toán", 10);
        String email = newEmail("ph");

        for (Result result : together(4, i -> submit(owner, classId, "Trần Bảo", email))) {
            expect(202, result);
        }
        assertThat(count(owner)).isEqualTo(1);
        int works = 0;
        for (int n = 1; n <= 4; n++) {
            works += verify(owner, email, n).status() == 200 ? 1 : 0;
        }
        assertThat(works).as("only the newest link works").isEqualTo(1);

        // Already received: nothing new is stored, and the answer does not tell a stranger about it.
        expect(202, submit(owner, classId, "  TRAN   bao ", email));
        assertThat(count(owner)).isEqualTo(1);
        inbox.await(email, "đã được nhận trước đó", 1);
        expect(200, decide(owner, pending(owner).get(0), Map.of("decision", "WAITLIST")));
        expect(202, submit(owner, classId, "Trần Bảo", newEmail("nguoi-khac")));
        assertThat(count(owner)).isEqualTo(2);
    }

    @Test
    void aStudentWhoIsAlreadyInTheClassIsNeverEnrolledAgain() {
        Account owner = owner("Lớp ghi danh trùng");
        UUID classId = openClass(owner, "Toán", 10);
        UUID other = openClass(owner, "Văn", 10);
        UUID student = createStudent(owner, "Lê Thu Hà");
        expect(201, enroll(owner, classId, student));

        JsonNode request = apply(owner, classId, "lê thu hà", newEmail("ph"));
        JsonNode match = request.path("matches").get(0);
        assertThat(uuid(match.path("id"))).isEqualTo(student);
        assertThat(match.path("inClass").asBoolean()).isTrue();
        assertThat(match.path("sameContact").asBoolean()).isFalse();
        expectCode(409, "STUDENT_MATCH_FOUND", decide(owner, request, Map.of("decision", "APPROVE")));
        expectCode(409, "ALREADY_ENROLLED",
                decide(owner, request, Map.of("decision", "APPROVE", "studentId", student)));
        assertThat(get("/api/students", owner.token()).body().path("total").asInt()).isEqualTo(1);
        assertThat(pending(owner)).hasSize(1);

        // The same child asking for another class keeps one profile. A stranger's email is not linked to it.
        JsonNode second = apply(owner, other, "Lê Thu Hà", newEmail("ph"));
        JsonNode approved = expect(200,
                decide(owner, second, Map.of("decision", "APPROVE", "studentId", student))).body();
        assertThat(uuid(approved.path("studentId"))).isEqualTo(student);
        JsonNode detail = get("/api/students/" + student, owner.token()).body();
        assertThat(detail.path("enrollments")).hasSize(2);
        assertThat(detail.path("guardians")).isEmpty();

        // A namesake is a different child once the owner says so.
        expect(200, decide(owner, request, Map.of("decision", "APPROVE", "confirmNew", true)));
        assertThat(get("/api/students", owner.token()).body().path("total").asInt()).isEqualTo(2);
    }

    @Test
    void simultaneousApprovalsCreateOneStudentAndOneEnrollment() throws Exception {
        Account owner = owner("Lớp duyệt cùng lúc");
        UUID classId = openClass(owner, "Toán", 10);
        JsonNode fromMother = apply(owner, classId, "Phạm Gia Huy", newEmail("me"));
        JsonNode fromFather = apply(owner, classId, "Phạm Gia Huy", newEmail("bo"));

        List<Result> results = together(6, i -> decide(owner, i % 2 == 0 ? fromMother : fromFather,
                Map.of("decision", "APPROVE")));
        assertThat(results).filteredOn(r -> r.status() == 200).hasSize(1);
        assertThat(results).filteredOn(r -> r.status() != 200).extracting(Result::code)
                .containsOnly("REGISTRATION_DECIDED", "STUDENT_MATCH_FOUND");
        assertThat(get("/api/students", owner.token()).body().path("total").asInt()).isEqualTo(1);
        assertThat(get("/api/classes/" + classId, owner.token()).body().path("activeStudents").asInt()).isEqualTo(1);
    }

    @Test
    void aFullClassKeepsTheRequestAndLeavesNothingHalfDone() {
        Account owner = owner("Lớp hết chỗ");
        UUID classId = openClass(owner, "Toán", 1);
        expect(201, enroll(owner, classId, createStudent(owner, "Đang học")));
        assertThat(page(owner).path("classes").get(0).path("freePlaces").asInt()).isZero();

        JsonNode request = apply(owner, classId, "Đỗ Linh", newEmail("ph"));
        expectCode(409, "CLASS_FULL", decide(owner, request, Map.of("decision", "APPROVE")));
        assertThat(get("/api/students", owner.token()).body().path("total").asInt()).isEqualTo(1);
        assertThat(get("/api/guardians", owner.token()).body().path("total").asInt()).isZero();

        expect(200, decide(owner, request, Map.of("decision", "WAITLIST", "note", "Chờ lớp mới")));
        assertThat(inbox.await(request.path("email").asString(), "danh sách chờ", 1)).contains("Chờ lớp mới");
        expectCode(409, "REGISTRATION_DECIDED", decide(owner, request, Map.of("decision", "WAITLIST")));
        expect(200, patch("/api/classes/" + classId, owner.token(), Map.of("details", details("Toán", 2))));
        expect(200, decide(owner, request, Map.of("decision", "APPROVE")));
        assertThat(jdbc.queryForList("select action from audit_events where org_id = ? and entity_type = ?",
                String.class, owner.orgId(), "registration_request"))
                .containsExactlyInAnyOrder("REGISTRATION_WAITLISTED", "REGISTRATION_APPROVED");
    }

    @Test
    void theFreePlanLimitAlsoAppliesToApprovals() {
        Account owner = owner("Lớp đủ 60");
        UUID classId = openClass(owner, "Toán", 100);
        for (int i = 0; i < 60; i++) {
            jdbc.update("insert into students (id, org_id, code, full_name, search_text, status, created_at, "
                    + "updated_at) values (?, ?, ?, ?, ?, 'ACTIVE', current_timestamp, current_timestamp)",
                    UUID.randomUUID(), owner.orgId(), "C" + i, "C" + i, "c" + i);
        }
        JsonNode request = apply(owner, classId, "Người thứ 61", newEmail("ph"));
        expectCode(409, "PLAN_LIMIT_REACHED", decide(owner, request, Map.of("decision", "APPROVE")));
        assertThat(get("/api/guardians", owner.token()).body().path("total").asInt()).isZero();
        assertThat(pending(owner)).hasSize(1);
    }

    @Test
    void siblingsShareTheGuardianAndRejectedFamiliesMayApplyAgain() {
        Account owner = owner("Lớp anh em");
        UUID classId = openClass(owner, "Toán", 10);
        String email = newEmail("ph");
        expect(200, decide(owner, apply(owner, classId, "Vũ An", email), Map.of("decision", "APPROVE")));
        JsonNode sibling = apply(owner, classId, "Vũ Bình", email);
        expect(200, decide(owner, sibling, Map.of("decision", "REJECT")));
        expect(200, decide(owner, apply(owner, classId, "Vũ Bình", email), Map.of("decision", "APPROVE")));

        JsonNode guardians = get("/api/guardians", owner.token()).body();
        assertThat(guardians.path("total").asInt()).isEqualTo(1);
        assertThat(guardians.path("items").get(0).path("students")).hasSize(2);
        // The known family applying for a second time is recognised by its email.
        assertThat(apply(owner, classId, "Vũ An", email).path("matches").get(0).path("sameContact").asBoolean())
                .isTrue();
    }

    @Test
    void onlyOpenClassesAreShownWithoutAnyPersonalData() {
        Account owner = owner("Lớp công khai");
        UUID open = openClass(owner, "Toán mở", 5);
        UUID hidden = createClass(owner, "Văn kín", 5);
        expect(201, enroll(owner, open, createStudent(owner, "Học sinh bí mật")));

        JsonNode page = page(owner);
        assertThat(page.path("organizationName").asString()).isEqualTo("Lớp công khai");
        assertThat(page.path("classes")).hasSize(1);
        assertThat(page.path("classes").get(0).path("info").asString()).isEqualTo("Tối thứ 3, 500.000đ/tháng");
        assertThat(page.path("classes").get(0).path("freePlaces").asInt()).isEqualTo(4);
        assertThat(page.toString()).doesNotContain("bí mật", owner.email());

        expectCode(409, "ADMISSIONS_CLOSED", submit(owner, hidden, "An", newEmail("ph")));
        expectCode(409, "ADMISSIONS_CLOSED", submit(owner, UUID.randomUUID(), "An", newEmail("ph")));
        // Closing hides the class, and reopening does not publish it again.
        expect(200, patch("/api/classes/" + open, owner.token(), Map.of("status", "CLOSED")));
        expectCode(409, "CLASS_NOT_ACTIVE", patch("/api/classes/" + open, owner.token(), admissions(true)));
        expect(200, patch("/api/classes/" + open, owner.token(), Map.of("status", "ACTIVE")));
        assertThat(page(owner).path("classes")).isEmpty();

        expect(404, get("/api/public/khong-co/classes", null));
        jdbc.update("update organizations set status = 'LOCKED' where id = ?", owner.orgId());
        expect(404, get("/api/public/" + slug(owner) + "/classes", null));
    }

    @Test
    void anotherOrganizationCannotSeeOrDecideRequests() {
        Account a = owner("Đơn vị A");
        Account b = owner("Đơn vị B");
        UUID classOfB = openClass(b, "Toán B", 10);
        JsonNode request = apply(b, classOfB, "Hồ Mai", newEmail("ph"));

        assertThat(pending(a)).isEmpty();
        expect(404, decide(a, request, Map.of("decision", "APPROVE")));
        expectCode(409, "ADMISSIONS_CLOSED", submit(a, classOfB, "Hồ Mai", newEmail("ph")));
        // A student id of A is not found for a request of B.
        UUID studentOfA = createStudent(a, "Hồ Mai");
        expect(404, decide(b, request, Map.of("decision", "APPROVE", "studentId", studentOfA)));
        assertThat(pending(b)).hasSize(1);
        expect(401, get("/api/registrations", null));
        String email = newEmail("ph");
        expect(202, submit(b, classOfB, "Hồ Nam", email));
        expectCode(400, "INVALID_TOKEN", post("/api/public/" + slug(a) + "/registrations/verify", null,
                Map.of("token", inbox.token(email, 1))));
    }

    @Test
    void expiredLinksAreRefusedAndTheirDataIsRemoved() {
        Account owner = owner("Lớp hết hạn");
        UUID classId = openClass(owner, "Toán", 10);
        String email = newEmail("ph");
        expect(202, submit(owner, classId, "Hết Hạn", email));
        jdbc.update("update registration_requests set verify_expires_at = ? where org_id = ?",
                Timestamp.from(Instant.now().minus(1, ChronoUnit.MINUTES)), owner.orgId());
        expectCode(400, "INVALID_TOKEN", verify(owner, email, 1));
        expect(202, submit(owner, classId, "Người khác", newEmail("ph")));
        assertThat(count(owner)).isEqualTo(1);
    }

    @Test
    void inputIsValidatedAndLimited() {
        Account owner = owner("Lớp kiểm tra");
        UUID classId = openClass(owner, "Toán", 10);
        String path = "/api/public/" + slug(owner) + "/registrations";
        expect(400, post(path, null, Map.of()));
        for (var wrong : Map.of("email", "khong-phai-email", "phone", "abc", "studentName", " ",
                "dateOfBirth", "2999-01-01", "relationship", "BAN").entrySet()) {
            Map<String, Object> body = new HashMap<>(form(classId, "An", newEmail("ph")));
            body.put(wrong.getKey(), wrong.getValue());
            expect(400, post(path, null, body));
        }
        expect(400, get("/api/registrations?status=UNVERIFIED", owner.token()));
        expect(400, patch("/api/registrations/" + UUID.randomUUID() + "/decision", owner.token(), Map.of()));

        String email = newEmail("ph");
        for (int i = 0; i < 5; i++) {
            expect(202, submit(owner, classId, "An", email));
        }
        expectCode(429, "TOO_MANY_REQUESTS", submit(owner, classId, "An", email));
        for (int i = 0; i < 20; i++) {
            callFrom("203.0.113.9", HttpMethod.POST, path, null, form(classId, "An", newEmail("ph")));
        }
        expect(429, callFrom("203.0.113.9", HttpMethod.POST, path, null, form(classId, "An", newEmail("ph"))));
    }

    private UUID openClass(Account owner, String name, int capacity) {
        UUID id = createClass(owner, name, capacity);
        expect(200, patch("/api/classes/" + id, owner.token(), admissions(true)));
        return id;
    }

    private static Map<String, Object> admissions(boolean open) {
        return Map.of("admissions", Map.of("open", open, "info", "Tối thứ 3, 500.000đ/tháng"));
    }

    private String slug(Account owner) {
        return jdbc.queryForObject("select slug from organizations where id = ?", String.class, owner.orgId());
    }

    private JsonNode page(Account owner) {
        return expect(200, get("/api/public/" + slug(owner) + "/classes", null)).body();
    }

    private static Map<String, Object> form(UUID classId, String studentName, String email) {
        return Map.of("classId", classId, "studentName", studentName, "guardianName", "Phụ Huynh",
                "relationship", "MOTHER", "email", email, "phone", "0912 345 678");
    }

    private Result submit(Account owner, UUID classId, String studentName, String email) {
        return post("/api/public/" + slug(owner) + "/registrations", null, form(classId, studentName, email));
    }

    private Result verify(Account owner, String email, int mail) {
        return post("/api/public/" + slug(owner) + "/registrations/verify", null,
                Map.of("token", inbox.token(email, mail)));
    }

    /** Submits, confirms the newest email and returns the request as the owner sees it. */
    private JsonNode apply(Account owner, UUID classId, String studentName, String email) {
        int links = inbox.links(email);
        expect(202, submit(owner, classId, studentName, email));
        expect(200, verify(owner, email, links + 1));
        JsonNode pending = pending(owner);
        return pending.get(pending.size() - 1);
    }

    private JsonNode pending(Account owner) {
        return expect(200, get("/api/registrations", owner.token())).body().path("items");
    }

    private Result decide(Account owner, JsonNode request, Map<String, Object> decision) {
        return patch("/api/registrations/" + request.path("id").asString() + "/decision", owner.token(), decision);
    }

    private int count(Account owner) {
        return jdbc.queryForObject("select count(*) from registration_requests where org_id = ?", Integer.class,
                owner.orgId());
    }
}
