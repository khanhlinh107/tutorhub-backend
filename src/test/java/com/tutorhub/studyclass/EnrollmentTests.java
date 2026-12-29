package com.tutorhub.studyclass;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutorhub.support.ApiTestSupport;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** IOC 940 acceptance (FR05): leaving a class never deletes history, and a full class is refused. */
public class EnrollmentTests extends ApiTestSupport {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

    @Autowired
    private PlatformTransactionManager transactions;

    @Test
    void withdrawingKeepsTheHistoryAndTheStudentCanComeBack() {
        Account owner = owner("Lớp lịch sử");
        UUID classId = createClass(owner, "Toán 9A", 10);
        UUID student = createStudent(owner, "Nguyễn Minh An");
        UUID first = enrollFrom(owner, classId, student, TODAY.minusDays(30));

        var left = expect(200, patch(enrollment(classId, first), owner.token(),
                Map.of("status", "WITHDRAWN", "endDate", TODAY.minusDays(1).toString()))).body();
        assertThat(left.path("status").asString()).isEqualTo("WITHDRAWN");
        assertThat(size(owner, classId)).isZero();

        UUID second = uuid(expect(201, enroll(owner, classId, student)).body().path("id"));
        assertThat(second).isNotEqualTo(first);

        var history = get("/api/classes/" + classId + "/enrollments", owner.token()).body();
        assertThat(history).hasSize(2);
        assertThat(uuid(history.get(0).path("id"))).isEqualTo(first);
        assertThat(history.get(0).path("startDate").asString()).isEqualTo(TODAY.minusDays(30).toString());
        assertThat(history.get(0).path("endDate").asString()).isEqualTo(TODAY.minusDays(1).toString());
        assertThat(history.get(1).path("status").asString()).isEqualTo("ACTIVE");
        assertThat(get("/api/students/" + student, owner.token()).body().path("enrollments")).hasSize(2);
        assertThat(size(owner, classId)).isEqualTo(1);
        assertThat(jdbc.queryForList("select action from audit_events where org_id = ? and entity_type = 'enrollment'",
                String.class, owner.orgId()))
                .containsExactlyInAnyOrder("STUDENT_ENROLLED", "STUDENT_WITHDRAWN", "STUDENT_ENROLLED");
    }

    @Test
    void closingTheClassAndArchivingTheStudentAlsoKeepTheHistory() {
        Account owner = owner("Lớp đóng");
        UUID classId = createClass(owner, "Văn 8", 10);
        UUID student = createStudent(owner, "Trần Bảo");
        UUID id = uuid(expect(201, enroll(owner, classId, student)).body().path("id"));

        expectCode(409, "STUDENT_STILL_ENROLLED",
                patch("/api/students/" + student, owner.token(), Map.of("status", "ARCHIVED")));
        expect(200, patch(enrollment(classId, id), owner.token(), Map.of("status", "WITHDRAWN")));
        expect(200, patch("/api/students/" + student, owner.token(), Map.of("status", "ARCHIVED")));
        expect(200, patch("/api/classes/" + classId, owner.token(), Map.of("status", "CLOSED")));

        assertThat(get("/api/classes/" + classId + "/enrollments", owner.token()).body()).hasSize(1);
        assertThat(get("/api/students/" + student, owner.token()).body().path("enrollments")).hasSize(1);
        expectCode(409, "CLASS_CLOSED", enroll(owner, classId, createStudent(owner, "Lê Chi")));
        expect(200, patch("/api/classes/" + classId, owner.token(), Map.of("status", "ACTIVE")));
        expectCode(409, "PROFILE_ARCHIVED", enroll(owner, classId, student));
    }

    @Test
    void fullClassIsRefusedUntilAPlaceIsFree() {
        Account owner = owner("Lớp đầy");
        UUID classId = createClass(owner, "Anh 7", 2);
        UUID first = uuid(expect(201, enroll(owner, classId, createStudent(owner, "An"))).body().path("id"));
        expect(201, enroll(owner, classId, createStudent(owner, "Bình")));
        UUID waiting = createStudent(owner, "Chi");

        expectCode(409, "CLASS_FULL", enroll(owner, classId, waiting));
        assertThat(size(owner, classId)).isEqualTo(2);
        expectCode(409, "CAPACITY_TOO_LOW",
                patch("/api/classes/" + classId, owner.token(), Map.of("details", details("Anh 7", 1))));

        expect(200, patch(enrollment(classId, first), owner.token(), Map.of("status", "WITHDRAWN")));
        expect(201, enroll(owner, classId, waiting));
        expect(200, patch("/api/classes/" + classId, owner.token(), Map.of("details", details("Anh 7", 3))));
        expect(201, enroll(owner, classId, createStudent(owner, "Dũng")));
    }

    @Test
    void simultaneousRequestsCannotTakeTheSameLastPlace() throws Exception {
        Account owner = owner("Lớp tranh chỗ");
        UUID classId = createClass(owner, "Lý 10", 3);
        List<UUID> students = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            students.add(createStudent(owner, "Học sinh " + i));
        }
        List<Result> results = together(8, i -> enroll(owner, classId, students.get(i)));
        assertThat(results).filteredOn(r -> r.status() == 201).hasSize(3);
        assertThat(results).filteredOn(r -> r.code().equals("CLASS_FULL")).hasSize(5);
        assertThat(size(owner, classId)).isEqualTo(3);
    }

    @Test
    void theSameStudentIsNeverEnrolledTwice() throws Exception {
        Account owner = owner("Lớp trùng");
        UUID classId = createClass(owner, "Hóa 11", 10);
        UUID student = createStudent(owner, "Phạm Duy");
        List<Result> results = together(4, i -> enroll(owner, classId, student));
        assertThat(results).filteredOn(r -> r.status() == 201).hasSize(1);
        assertThat(results).filteredOn(r -> r.code().equals("ALREADY_ENROLLED")).hasSize(3);

        // Even code that skips the service cannot write a second active row.
        assertThatThrownBy(() -> insertEnrollment(owner.orgId(), classId, student))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void periodsOfOneStudentNeverOverlap() {
        Account owner = owner("Lớp kỳ học");
        UUID classId = createClass(owner, "Sinh 12", 10);
        UUID student = createStudent(owner, "Hoàng Em");
        UUID first = enrollFrom(owner, classId, student, TODAY.minusDays(20));
        expect(200, patch(enrollment(classId, first), owner.token(), Map.of("status", "WITHDRAWN")));

        expectCode(409, "ENROLLMENT_OVERLAP", enroll(owner, classId, student)); // today is still the last day
        UUID second = enrollFrom(owner, classId, student, TODAY.plusDays(1));
        expectCode(409, "ENROLLMENT_OVERLAP", patch(enrollment(classId, second), owner.token(),
                Map.of("startDate", TODAY.toString())));
        expect(200, patch(enrollment(classId, second), owner.token(),
                Map.of("startDate", TODAY.plusDays(7).toString())));

        // Leaving before the first day covers no day at all, so it blocks nothing later.
        var cancelled = expect(200, patch(enrollment(classId, second), owner.token(),
                Map.of("status", "WITHDRAWN"))).body();
        assertThat(cancelled.path("endDate").asString()).isEqualTo(TODAY.plusDays(6).toString());
        enrollFrom(owner, classId, student, TODAY.plusDays(1));
        assertThat(get("/api/classes/" + classId + "/enrollments", owner.token()).body()).hasSize(3);
    }

    @Test
    void enrollmentDatesAreValidated() {
        Account owner = owner("Lớp ngày");
        UUID classId = createClass(owner, "Sử 9", 10);
        UUID student = createStudent(owner, "Vũ Giang");
        String path = "/api/classes/" + classId + "/enrollments";
        expectCode(400, "INVALID_START_DATE",
                post(path, owner.token(), Map.of("studentId", student, "startDate", "0206-01-05")));
        expect(400, post(path, owner.token(), Map.of("studentId", student, "startDate", "2026-02-30")));
        expect(400, post(path, owner.token(), Map.of()));

        UUID id = enrollFrom(owner, classId, student, TODAY.minusDays(5));
        String one = enrollment(classId, id);
        expectCode(400, "INVALID_END_DATE", patch(one, owner.token(),
                Map.of("status", "WITHDRAWN", "endDate", TODAY.plusDays(1).toString())));
        expectCode(400, "INVALID_END_DATE", patch(one, owner.token(),
                Map.of("status", "WITHDRAWN", "endDate", TODAY.minusDays(6).toString())));
        expectCode(400, "INVALID_ENROLLMENT_CHANGE", patch(one, owner.token(), Map.of()));
        expectCode(400, "INVALID_ENROLLMENT_CHANGE", patch(one, owner.token(),
                Map.of("status", "WITHDRAWN", "startDate", TODAY.toString())));
        expect(200, patch(one, owner.token(), Map.of("status", "WITHDRAWN")));
        expectCode(409, "ALREADY_WITHDRAWN", patch(one, owner.token(), Map.of("status", "WITHDRAWN")));
    }

    @Test
    void freePlanAllowsTwoClassesThatAreNotClosed() {
        Account owner = owner("Lớp Free");
        UUID first = createClass(owner, "Lớp 1", 10);
        expect(201, post("/api/classes", owner.token(),
                Map.of("details", details("Lớp 2", 10), "status", "DRAFT")));
        Map<String, Object> third = Map.of("details", details("Lớp 3", 10));
        expectCode(409, "PLAN_LIMIT_REACHED", post("/api/classes", owner.token(), third));

        expect(200, patch("/api/classes/" + first, owner.token(), Map.of("status", "CLOSED")));
        expect(201, post("/api/classes", owner.token(), third));
        expectCode(409, "PLAN_LIMIT_REACHED",
                patch("/api/classes/" + first, owner.token(), Map.of("status", "ACTIVE")));
        assertThat(get("/api/classes/" + first, owner.token()).body().path("status").asString()).isEqualTo("CLOSED");
        assertThat(get("/api/organization", owner.token()).body().path("usage").path("classes").asInt()).isEqualTo(2);

        expect(201, post("/api/admin/organizations/" + owner.orgId() + "/subscriptions", superAdmin().token(),
                Map.of("plan", "PREMIUM", "months", 1)));
        expect(200, patch("/api/classes/" + first, owner.token(), Map.of("status", "ACTIVE")));
        expect(201, post("/api/classes", owner.token(), Map.of("details", details("Lớp 4", 10))));

        // The plan expires: four classes keep working, a fifth is refused.
        jdbc.update("update subscriptions set starts_at = starts_at - interval '60' day, "
                + "ends_at = ends_at - interval '60' day where org_id = ?", owner.orgId());
        assertThat(get("/api/classes", owner.token()).body()).hasSize(4);
        expect(200, patch("/api/classes/" + first, owner.token(), Map.of("details", details("Lớp 1 mới", 12))));
        expect(201, enroll(owner, first, createStudent(owner, "Vẫn học")));
        expectCode(409, "PLAN_LIMIT_REACHED",
                post("/api/classes", owner.token(), Map.of("details", details("Lớp 5", 10))));
    }

    @Test
    void freePlanStopsAtSixtyStudentsEvenForSimultaneousRequests() throws Exception {
        Account owner = owner("Lớp 60");
        UUID archived = createStudent(owner, "Đã nghỉ");
        expect(200, patch("/api/students/" + archived, owner.token(), Map.of("status", "ARCHIVED")));
        for (int i = 0; i < 59; i++) {
            createStudent(owner, "Học sinh " + i);
        }
        // Own codes, so the unique code cannot hide a missing lock.
        List<Result> results = together(8, i -> post("/api/students", owner.token(),
                Map.of("fullName", "Cuối " + i, "code", "CUOI" + i)));
        assertThat(results).filteredOn(r -> r.status() == 201).hasSize(1);
        assertThat(results).filteredOn(r -> r.code().equals("PLAN_LIMIT_REACHED")).hasSize(7);
        expectCode(409, "PLAN_LIMIT_REACHED",
                patch("/api/students/" + archived, owner.token(), Map.of("status", "ACTIVE")));
        assertThat(get("/api/organization", owner.token()).body().path("usage").path("students").asInt())
                .isEqualTo(60);
        // Editing someone who already counts is not blocked by the limit.
        UUID last = uuid(get("/api/students?status=ACTIVE&size=1", owner.token()).body().path("items").get(0)
                .path("id"));
        expect(200, patch("/api/students/" + last, owner.token(), Map.of("status", "ACTIVE")));
    }

    /** Does not depend on lucky timing: another transaction holds the organization while the request arrives. */
    @Test
    void aNewStudentWaitsForTheOrganizationLockBeforeCounting() throws Exception {
        Account owner = owner("Lớp chờ khóa");
        for (int i = 0; i < 59; i++) {
            insertStudent(owner.orgId(), "HS" + i);
        }
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<Result> request = new TransactionTemplate(transactions).execute(tx -> {
                jdbc.queryForList("select id from organizations where id = ? for update", owner.orgId());
                insertStudent(owner.orgId(), "HS59");
                Future<Result> waiting = pool.submit(() -> post("/api/students", owner.token(),
                        Map.of("fullName", "Đến sau", "code", "DENSAU")));
                assertThatThrownBy(() -> waiting.get(500, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                return waiting;
            });
            expectCode(409, "PLAN_LIMIT_REACHED", request.get());
        }
    }

    @Test
    void anotherOrganizationCannotReachClassesOrEnrollments() {
        Account a = owner("Đơn vị A");
        Account b = owner("Đơn vị B");
        UUID classOfB = createClass(b, "Toán của B", 10);
        UUID studentOfB = createStudent(b, "Học sinh của B");
        UUID enrollmentOfB = uuid(expect(201, enroll(b, classOfB, studentOfB)).body().path("id"));
        UUID classOfA = createClass(a, "Toán của A", 10);
        UUID studentOfA = createStudent(a, "Học sinh của A");

        assertThat(get("/api/classes", a.token()).body()).hasSize(1);
        expect(404, get("/api/classes/" + classOfB, a.token()));
        expect(404, get("/api/classes/" + classOfB + "/enrollments", a.token()));
        expect(404, patch("/api/classes/" + classOfB, a.token(), Map.of("status", "CLOSED")));
        expect(404, enroll(a, classOfA, studentOfB));
        expect(404, enroll(a, classOfB, studentOfA));
        expect(404, patch(enrollment(classOfB, enrollmentOfB), a.token(), Map.of("status", "WITHDRAWN")));
        expect(404, patch(enrollment(classOfA, enrollmentOfB), a.token(), Map.of("status", "WITHDRAWN")));
        assertThat(size(b, classOfB)).isEqualTo(1);

        // The composite foreign keys refuse a cross-organization row whichever org_id it carries.
        for (UUID org : List.of(a.orgId(), b.orgId())) {
            assertThatThrownBy(() -> insertEnrollment(org, classOfA, studentOfB))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Test
    void classInputIsValidated() {
        Account owner = owner("Lớp kiểm tra");
        expect(400, post("/api/classes", owner.token(), Map.of()));
        expect(400, post("/api/classes", owner.token(), Map.of("details", details(" ", 10))));
        expect(400, post("/api/classes", owner.token(), Map.of("details", details("Lớp", 0))));
        expectCode(400, "INVALID_CLASS_STATUS", post("/api/classes", owner.token(),
                Map.of("details", details("Lớp", 10), "status", "CLOSED")));
        expect(400, get("/api/classes/khong-phai-uuid", owner.token()));
        expect(401, get("/api/classes", null));
    }

    private UUID enrollFrom(Account owner, UUID classId, UUID student, LocalDate start) {
        return uuid(expect(201, post("/api/classes/" + classId + "/enrollments", owner.token(),
                Map.of("studentId", student, "startDate", start.toString()))).body().path("id"));
    }

    private int size(Account owner, UUID classId) {
        return get("/api/classes/" + classId, owner.token()).body().path("activeStudents").asInt();
    }

    private void insertStudent(UUID orgId, String code) {
        jdbc.update("insert into students (id, org_id, code, full_name, search_text, status, created_at, updated_at) "
                + "values (?, ?, ?, ?, ?, 'ACTIVE', current_timestamp, current_timestamp)",
                UUID.randomUUID(), orgId, code, code, code.toLowerCase());
    }

    private void insertEnrollment(UUID orgId, UUID classId, UUID studentId) {
        jdbc.update("insert into enrollments (id, org_id, class_id, student_id, start_date, status, active_marker, "
                + "created_at, updated_at) values (?, ?, ?, ?, current_date, 'ACTIVE', true, "
                + "current_timestamp, current_timestamp)", UUID.randomUUID(), orgId, classId, studentId);
    }

    private static String enrollment(UUID classId, UUID id) {
        return "/api/classes/" + classId + "/enrollments/" + id;
    }

    /** Starts all calls at the same moment on separate threads. */
    private static List<Result> together(int count, IntFunction<Result> action) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(count)) {
            List<Future<Result>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return action.apply(index);
                }));
            }
            start.countDown();
            List<Result> results = new ArrayList<>();
            for (Future<Result> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
