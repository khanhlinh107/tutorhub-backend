package com.tutorhub.student;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.ApiTestSupport;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** Student and guardian profiles (FR04), and who may see them (docs/design/permissions.md). */
public class StudentAccessTests extends ApiTestSupport {

    @Test
    void profileIsCreatedUpdatedAndFoundWithoutAccents() {
        Account owner = owner("Lớp hồ sơ");
        var created = expect(201, post("/api/students", owner.token(),
                Map.of("fullName", " Đặng Nguyễn Ánh ", "dateOfBirth", "2012-05-20"))).body();
        assertThat(created.path("code").asString()).isEqualTo("HS0001");
        assertThat(created.path("fullName").asString()).isEqualTo("Đặng Nguyễn Ánh");
        createStudent(owner, "Trần Bình");
        expect(201, post("/api/students", owner.token(), Map.of("fullName", "Mã riêng", "code", "hs0004")));
        assertThat(expect(201, post("/api/students", owner.token(), Map.of("fullName", "Mã tự sinh"))).body()
                .path("code").asString()).isEqualTo("HS0005");
        expectCode(409, "STUDENT_CODE_TAKEN",
                post("/api/students", owner.token(), Map.of("fullName", "Trùng mã", "code", "Hs0001")));

        for (String q : new String[] {"dang nguyen", "ÁNH", "hs0001"}) {
            var page = get("/api/students?q=" + q, owner.token()).body();
            assertThat(page.path("total").asInt()).as(q).isEqualTo(1);
        }
        assertThat(get("/api/students?q=%", owner.token()).body().path("total").asInt()).isZero();
        assertThat(get("/api/students?size=2&page=1", owner.token()).body().path("items")).hasSize(2);

        // The profile changes as a whole, so a missing birthday clears it; the code is kept.
        var updated = expect(200, patch("/api/students/" + uuid(created.path("id")), owner.token(),
                Map.of("profile", Map.of("fullName", "Đặng Ánh")))).body();
        assertThat(updated.path("dateOfBirth").isNull()).isTrue();
        assertThat(updated.path("code").asString()).isEqualTo("HS0001");
        assertThat(get("/api/students?q=nguyen", owner.token()).body().path("total").asInt()).isZero();

        expect(400, post("/api/students", owner.token(), Map.of("fullName", " ")));
        expect(400, post("/api/students", owner.token(), Map.of("fullName", "X", "dateOfBirth", "2999-01-01")));
        expect(400, post("/api/students", owner.token(), Map.of("fullName", "X", "code", "mã có dấu")));
        expect(400, get("/api/students?status=KHAC", owner.token()));
    }

    @Test
    void guardianIsSharedBySiblingsAndUnlinkingKeepsHistory() {
        Account owner = owner("Lớp anh em");
        UUID older = createStudent(owner, "Anh Hai");
        UUID younger = createStudent(owner, "Em Út");
        String email = newEmail("me");
        var linked = expect(201, link(owner, older, Map.of("relationship", "MOTHER",
                "profile", Map.of("fullName", "Lê Thị Mẹ", "email", email.toUpperCase(), "phone", "0912 345.678"))))
                .body().path("guardian");
        UUID guardian = uuid(linked.path("id"));
        assertThat(linked.path("email").asString()).isEqualTo(email);
        assertThat(linked.path("phone").asString()).isEqualTo("0912345678");

        expectCode(409, "GUARDIAN_EMAIL_TAKEN", link(owner, younger, Map.of("relationship", "MOTHER",
                "profile", Map.of("fullName", "Lê Thị Mẹ", "email", email))));
        expect(201, link(owner, younger, Map.of("relationship", "MOTHER", "guardianId", guardian)));
        expectCode(409, "GUARDIAN_ALREADY_LINKED",
                link(owner, younger, Map.of("relationship", "MOTHER", "guardianId", guardian)));
        assertThat(get("/api/guardians?q=le thi", owner.token()).body().path("items").get(0).path("students"))
                .hasSize(2);

        expect(204, unlink(owner, younger, guardian));
        expect(404, unlink(owner, younger, guardian));
        assertThat(get("/api/students/" + younger, owner.token()).body().path("guardians")).isEmpty();
        expect(201, link(owner, younger, Map.of("relationship", "OTHER", "guardianId", guardian)));
        assertThat(jdbc.queryForObject("select count(*) from student_guardians where student_id = ?", Integer.class,
                younger)).isEqualTo(2);

        expectCode(409, "GUARDIAN_STILL_LINKED",
                patch("/api/guardians/" + guardian, owner.token(), Map.of("status", "ARCHIVED")));
        expect(204, unlink(owner, older, guardian));
        expect(204, unlink(owner, younger, guardian));
        expect(200, patch("/api/guardians/" + guardian, owner.token(), Map.of("status", "ARCHIVED")));
        expectCode(409, "PROFILE_ARCHIVED",
                link(owner, older, Map.of("relationship", "MOTHER", "guardianId", guardian)));

        expectCode(400, "GUARDIAN_CONTACT_REQUIRED",
                link(owner, older, Map.of("relationship", "FATHER", "profile", Map.of("fullName", "Không liên hệ"))));
        expectCode(400, "GUARDIAN_CHOICE_REQUIRED", link(owner, older, Map.of("relationship", "FATHER")));
        expect(400, link(owner, older, Map.of("relationship", "FATHER",
                "profile", Map.of("fullName", "X", "phone", "abc"))));
    }

    @Test
    void parentSeesOnlyLinkedChildrenAndLosesAccessWhenUnlinked() {
        Account owner = owner("Lớp phụ huynh");
        UUID child = createStudent(owner, "Con Mình");
        UUID other = createStudent(owner, "Con Người Khác");
        UUID classId = createClass(owner, "Toán 6", 10);
        expect(201, enroll(owner, classId, child));
        expect(201, enroll(owner, classId, other));
        String email = newEmail("phuhuynh");
        UUID guardian = linkNew(owner, child, email);

        expect(204, post("/api/guardians/" + guardian + "/invitation", owner.token(), null));
        assertThat(guardianAccount(owner, child)).isEqualTo("INVITED");
        Account parent = accept(email, 1);
        assertThat(guardianAccount(owner, child)).isEqualTo("ACTIVE");
        expectCode(409, "ACCOUNT_ALREADY_LINKED",
                post("/api/guardians/" + guardian + "/invitation", owner.token(), null));

        var list = expect(200, get("/api/students", parent.token())).body();
        assertThat(list.path("total").asInt()).isEqualTo(1);
        assertThat(uuid(list.path("items").get(0).path("id"))).isEqualTo(child);
        var detail = expect(200, get("/api/students/" + child, parent.token())).body();
        assertThat(detail.path("enrollments").get(0).path("className").asString()).isEqualTo("Toán 6");
        assertThat(detail.path("guardians").isNull()).isTrue();
        assertThat(detail.path("account").isNull()).isTrue();

        expect(404, get("/api/students/" + other, parent.token()));
        expect(403, get("/api/classes", parent.token()));
        expect(403, get("/api/classes/" + classId + "/enrollments", parent.token()));
        expect(403, get("/api/guardians", parent.token()));
        expect(403, patch("/api/students/" + child, parent.token(), Map.of("status", "ARCHIVED")));
        expect(403, post("/api/students", parent.token(), Map.of("fullName", "Tự thêm")));

        expectCode(409, "GUARDIAN_EMAIL_LOCKED", patch("/api/guardians/" + guardian, owner.token(),
                Map.of("profile", Map.of("fullName", "Phụ huynh", "email", newEmail("khac")))));
        expect(204, unlink(owner, child, guardian));
        expect(404, get("/api/students/" + child, parent.token()));
        assertThat(get("/api/students", parent.token()).body().path("total").asInt()).isZero();
    }

    @Test
    void onlyTheNewestInvitationOpensAProfile() {
        Account owner = owner("Lớp lời mời");
        UUID child = createStudent(owner, "Bé Na");
        String wrong = newEmail("nham");
        UUID guardian = linkNew(owner, child, wrong);
        expect(204, post("/api/guardians/" + guardian + "/invitation", owner.token(), null));
        String leaked = inbox.token(wrong, 1);

        // Fixing a mistyped address must stop the link that went to a stranger.
        String right = newEmail("dung");
        expect(200, patch("/api/guardians/" + guardian, owner.token(),
                Map.of("profile", Map.of("fullName", "Phụ huynh", "email", right))));
        expectCode(400, "INVALID_TOKEN", post("/api/auth/invitations/accept", null,
                Map.of("token", leaked, "fullName", "Người lạ", "password", PASSWORD)));
        expect(204, post("/api/guardians/" + guardian + "/invitation", owner.token(), null));
        assertThat(get("/api/students", accept(right, 1).token()).body().path("total").asInt()).isEqualTo(1);

        String first = newEmail("hs1");
        String second = newEmail("hs2");
        expect(204, inviteStudent(owner, child, first));
        expect(204, inviteStudent(owner, child, second));
        expect(400, post("/api/auth/invitations/accept", null,
                Map.of("token", inbox.token(first, 1), "fullName", "Cũ", "password", PASSWORD)));
        Account student = accept(second, 1);
        expectCode(409, "ACCOUNT_ALREADY_LINKED", inviteStudent(owner, child, newEmail("hs3")));
        expectCode(409, "EMAIL_IN_USE", inviteStudent(owner, createStudent(owner, "Bạn khác"), second));
        assertThat(uuid(get("/api/students", student.token()).body().path("items").get(0).path("id")))
                .isEqualTo(child);
    }

    @Test
    void archivedProfilesCannotAcceptAnEarlierInvitation() {
        Account owner = owner("Lớp lưu trữ");
        UUID student = createStudent(owner, "Nghỉ học");
        String email = newEmail("nghi");
        expect(204, inviteStudent(owner, student, email));
        expect(200, patch("/api/students/" + student, owner.token(), Map.of("status", "ARCHIVED")));
        expect(400, post("/api/auth/invitations/accept", null,
                Map.of("token", inbox.token(email, 1), "fullName", "Nghỉ học", "password", PASSWORD)));
        expectCode(409, "PROFILE_ARCHIVED", inviteStudent(owner, student, email));
        assertThat(get("/api/students?status=ACTIVE", owner.token()).body().path("total").asInt()).isZero();
        assertThat(get("/api/students?status=ARCHIVED", owner.token()).body().path("total").asInt()).isEqualTo(1);
    }

    @Test
    void teacherSeesOnlyAssignedClassesAndNoGuardianContacts() {
        Account owner = centerOwner("Trung tâm phân công", superAdmin());
        Account teacher = teacherOf(owner);
        UUID mine = createClass(owner, "Lớp của tôi", 10);
        UUID notMine = createClass(owner, "Lớp khác", 10);
        UUID both = createStudent(owner, "Học hai lớp");
        UUID stranger = createStudent(owner, "Học lớp khác");
        expect(201, enroll(owner, mine, both));
        expect(201, enroll(owner, notMine, both));
        expect(201, enroll(owner, notMine, stranger));
        linkNew(owner, both, newEmail("ph"));

        assertThat(expect(200, get("/api/classes", teacher.token())).body()).isEmpty();
        expect(404, get("/api/classes/" + mine, teacher.token()));
        assertThat(get("/api/students", teacher.token()).body().path("total").asInt()).isZero();

        String teachers = "/api/classes/" + mine + "/teachers";
        var assigned = expect(201, post(teachers, owner.token(), Map.of("teacherId", teacher.membershipId()))).body();
        assertThat(uuid(assigned.path("teachers").get(0).path("id"))).isEqualTo(teacher.membershipId());
        expectCode(409, "TEACHER_ALREADY_ASSIGNED",
                post(teachers, owner.token(), Map.of("teacherId", teacher.membershipId())));

        assertThat(get("/api/classes", teacher.token()).body()).hasSize(1);
        assertThat(expect(200, get("/api/classes/" + mine + "/enrollments", teacher.token())).body()).hasSize(1);
        expect(404, get("/api/classes/" + notMine, teacher.token()));
        expect(404, get("/api/classes/" + notMine + "/enrollments", teacher.token()));
        var students = get("/api/students", teacher.token()).body();
        assertThat(students.path("total").asInt()).isEqualTo(1);
        assertThat(students.path("items").get(0).path("classes")).hasSize(1);
        var detail = expect(200, get("/api/students/" + both, teacher.token())).body();
        assertThat(detail.path("enrollments")).hasSize(1);
        assertThat(detail.path("guardians").isNull()).isTrue();
        expect(404, get("/api/students/" + stranger, teacher.token()));
        expect(403, enroll(teacher, mine, stranger));
        expect(403, patch("/api/classes/" + mine, teacher.token(), Map.of("status", "CLOSED")));
        expect(403, post(teachers, teacher.token(), Map.of("teacherId", teacher.membershipId())));

        expect(200, patch("/api/classes/" + mine, owner.token(), Map.of("status", "DRAFT")));
        expect(404, get("/api/classes/" + mine, teacher.token()));
        expect(200, patch("/api/classes/" + mine, owner.token(), Map.of("status", "ACTIVE")));
        expect(204, call(HttpMethod.DELETE, teachers + "/" + teacher.membershipId(), owner.token(), null));
        expect(404, get("/api/classes/" + mine, teacher.token()));
        assertThat(jdbc.queryForObject("select count(*) from class_teachers where class_id = ? and end_date is not null",
                Integer.class, mine)).isEqualTo(1);
    }

    @Test
    void assigningTeachersNeedsACenterAndAnActiveTeacherOfThatCenter() {
        Account admin = superAdmin();
        Account small = owner("Lớp nhỏ");
        UUID smallClass = createClass(small, "Toán", 10);
        expectCode(403, "PLAN_UPGRADE_REQUIRED", post("/api/classes/" + smallClass + "/teachers", small.token(),
                Map.of("teacherId", small.membershipId())));

        Account a = centerOwner("Trung tâm A", admin);
        Account b = centerOwner("Trung tâm B", admin);
        Account teacherOfB = teacherOf(b);
        UUID classOfA = createClass(a, "Toán A", 10);
        String teachers = "/api/classes/" + classOfA + "/teachers";
        expect(404, post(teachers, a.token(), Map.of("teacherId", teacherOfB.membershipId())));
        expect(201, post(teachers, a.token(), Map.of("teacherId", a.membershipId()))); // the owner teaches too

        UUID classOfB = createClass(b, "Toán B", 10);
        expect(200, patch("/api/teachers/" + teacherOfB.membershipId() + "/status", b.token(),
                Map.of("status", "LOCKED")));
        expectCode(409, "TEACHER_LOCKED", post("/api/classes/" + classOfB + "/teachers", b.token(),
                Map.of("teacherId", teacherOfB.membershipId())));
    }

    @Test
    void anotherOrganizationCannotReachStudentsOrGuardians() {
        Account a = owner("Hồ sơ A");
        Account b = owner("Hồ sơ B");
        UUID studentOfB = createStudent(b, "Trẻ của B");
        UUID guardianOfB = linkNew(b, studentOfB, newEmail("ph.b"));
        UUID studentOfA = createStudent(a, "Trẻ của A");

        assertThat(get("/api/students?q=tre", a.token()).body().path("total").asInt()).isEqualTo(1);
        assertThat(get("/api/guardians", a.token()).body().path("total").asInt()).isZero();
        expect(404, get("/api/students/" + studentOfB, a.token()));
        expect(404, patch("/api/students/" + studentOfB, a.token(), Map.of("status", "ARCHIVED")));
        expect(404, patch("/api/guardians/" + guardianOfB, a.token(), Map.of("status", "ARCHIVED")));
        expect(404, inviteStudent(a, studentOfB, newEmail("x")));
        expect(404, post("/api/guardians/" + guardianOfB + "/invitation", a.token(), null));
        expect(404, link(a, studentOfA, Map.of("relationship", "OTHER", "guardianId", guardianOfB)));
        expect(404, link(a, studentOfB, Map.of("relationship", "OTHER",
                "profile", Map.of("fullName", "X", "phone", "0912345678"))));
        expect(404, unlink(a, studentOfB, guardianOfB));

        Map<String, Object> forged = new LinkedHashMap<>(Map.of("fullName", "Gửi kèm org", "orgId", b.orgId()));
        expect(201, post("/api/students?orgId=" + b.orgId(), a.token(), forged));
        assertThat(get("/api/students", b.token()).body().path("total").asInt()).isEqualTo(1);

        Account admin = superAdmin();
        for (String path : new String[] {"/api/students", "/api/students/" + studentOfB, "/api/guardians",
                "/api/classes"}) {
            expect(403, get(path, admin.token()));
            expect(401, get(path, null));
        }
    }

    private Result link(Account owner, UUID student, Map<String, ?> body) {
        return post("/api/students/" + student + "/guardians", owner.token(), body);
    }

    private UUID linkNew(Account owner, UUID student, String email) {
        return uuid(expect(201, link(owner, student, Map.of("relationship", "MOTHER",
                "profile", Map.of("fullName", "Phụ huynh", "email", email)))).body().path("guardian").path("id"));
    }

    private Result unlink(Account owner, UUID student, UUID guardian) {
        return call(HttpMethod.DELETE, "/api/students/" + student + "/guardians/" + guardian, owner.token(), null);
    }

    private Result inviteStudent(Account owner, UUID student, String email) {
        return post("/api/students/" + student + "/invitation", owner.token(), Map.of("email", email));
    }

    private String guardianAccount(Account owner, UUID student) {
        return get("/api/students/" + student, owner.token()).body().path("guardians").get(0).path("guardian")
                .path("account").asString();
    }

    private Account accept(String email, int emailNumber) {
        expect(204, post("/api/auth/invitations/accept", null, Map.of("token", inbox.token(email, emailNumber),
                "fullName", "Người nhận", "password", PASSWORD)));
        return login(email, PASSWORD);
    }
}
