package com.tutorhub.learning;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.LearningTestSupport;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Creating, publishing and closing homework, and who sees it (FR15). */
public class AssignmentTests extends LearningTestSupport {

    @Test
    void aDraftIsHiddenUntilItIsPublished() {
        Account owner = owner("Bài nháp");
        UUID classId = createClass(owner, "Toán 9A", 10);
        Learner student = learner(owner, classId, "Nguyễn Minh An");
        UUID attached = file(owner, "de-bai.pdf");
        JsonNode draft = expect(201, assign(owner, classId, "DRAFT",
                homework("  Hệ thức Vi-ét ", inDays(7), true, attached))).body();
        UUID id = uuid(draft.path("id"));
        assertThat(draft.path("title").asString()).isEqualTo("Hệ thức Vi-ét");
        assertThat(draft.path("dueAt").asString()).startsWith(inDays(7).toString().substring(0, 13));
        assertThat(draft.at("/files/0/name").asString()).isEqualTo("de-bai.pdf");

        assertThat(titles(student)).isEmpty();
        expect(404, ownAssignment(student.account(), student, id));
        expect(404, ownAssignment(owner, student, id));
        expect(404, submit(student, id, 0, "Em nộp bài"));
        assertThat(downloadStatus(student.account(), attached)).isEqualTo(404);

        expect(200, patch("/api/assignments/" + id, owner.token(), Map.of("status", "PUBLISHED")));
        assertThat(titles(student)).containsExactly("Hệ thức Vi-ét");
        JsonNode seen = expect(200, ownAssignment(student.account(), student, id)).body();
        assertThat(seen.path("description").asString()).isEqualTo("Làm bài 1 đến bài 4.");
        assertThat(seen.path("canSubmit").asBoolean()).isTrue();
        assertThat(seen.path("state").asString()).isEqualTo("TODO");
        assertThat(downloadStatus(student.account(), attached)).isEqualTo(200);
        expectCode(400, "INVALID_ASSIGNMENT_STATUS",
                patch("/api/assignments/" + id, owner.token(), Map.of("status", "DRAFT")));
        assertThat(count("audit_events", "entity_id = ?", id)).isEqualTo(2);
    }

    @Test
    void validatesTheDeadlineTheMaximumAndTheStatus() {
        Account owner = owner("Kiểm tra bài");
        UUID classId = createClass(owner, "Toán 9A", 10);
        expectCode(400, "INVALID_DUE_DATE", assign(owner, classId, "PUBLISHED", homework("A", inDays(-1), true)));
        expectCode(400, "INVALID_DUE_DATE", assign(owner, classId, "DRAFT", homework("A", inDays(400), true)));
        expectCode(400, "INVALID_ASSIGNMENT_STATUS", assign(owner, classId, "CLOSED", homework("A", inDays(1), true)));
        for (Map<String, Object> wrong : List.<Map<String, Object>>of(Map.of("title", " "), Map.of("maxScore", 0),
                Map.of("maxScore", 101), Map.of("title", "a".repeat(201)),
                Map.of("fileIds", java.util.Collections.nCopies(11, UUID.randomUUID())))) {
            Map<String, Object> details = homework("A", inDays(1), true);
            details.putAll(wrong);
            expectCode(400, "VALIDATION_ERROR", assign(owner, classId, "DRAFT", details));
        }

        // A draft whose deadline has passed needs a new one before it goes out
        UUID draft = uuid(expect(201, assign(owner, classId, "DRAFT", homework("A", inDays(1), true))).body().path("id"));
        dueMinutesAgo(draft, 5);
        expectCode(400, "INVALID_DUE_DATE", patch("/api/assignments/" + draft, owner.token(),
                Map.of("status", "PUBLISHED")));
        expectCode(400, "INVALID_ASSIGNMENT_STATUS", patch("/api/assignments/" + draft, owner.token(),
                Map.of("status", "CLOSED")));
        expect(200, patch("/api/assignments/" + draft, owner.token(),
                Map.of("status", "PUBLISHED", "details", homework("A", inDays(1), true))));

        expect(200, patch("/api/classes/" + classId, owner.token(), Map.of("status", "CLOSED")));
        expectCode(409, "CLASS_CLOSED", assign(owner, classId, "DRAFT", homework("B", inDays(1), true)));
    }

    @Test
    void afterTheDeadlineTheTextCanStillBeCorrected() {
        Account owner = owner("Sửa bài quá hạn");
        UUID classId = createClass(owner, "Toán 9A", 10);
        UUID kept = file(owner, "giu-lai.pdf");
        UUID dropped = file(owner, "bo-di.pdf");
        UUID id = published(owner, classId, "Bài co loi", kept, dropped);
        dueMinutesAgo(id, 60);
        String dueAt = assignment(owner, id).path("dueAt").asString();
        UUID added = file(owner, "them-moi.png");

        Map<String, Object> details = homework("Bài có lỗi", inDays(0), true, kept, added);
        details.put("dueAt", dueAt);
        JsonNode changed = expect(200, patch("/api/assignments/" + id, owner.token(), Map.of("details", details))).body();
        assertThat(changed.path("overdue").asBoolean()).isTrue();
        assertThat(changed.path("files").findValuesAsString("name")).containsExactly("giu-lai.pdf", "them-moi.png");
        assertThat(downloadStatus(owner, dropped)).isEqualTo(404);
        assertThat(count("file_contents", "storage_key NOT IN (SELECT storage_key FROM files)")).isZero();
    }

    @Test
    void countsWorkForStudentsInTheClassOnTheDeadline() {
        Account owner = owner("Đếm bài nộp");
        UUID classId = createClass(owner, "Toán 9A", 10);
        Learner an = learner(owner, classId, "Nguyễn Minh An");
        Learner bao = learner(owner, classId, "Trần Quốc Bảo");
        Learner left = learner(owner, classId, "Lê Đã Nghỉ");
        UUID id = published(owner, classId, "Bài 1");
        assertThat(row(owner, "PUBLISHED", id).path("expected").asInt()).isEqualTo(3);

        expect(201, submit(an, id, 0, "Bài của An"));
        withdraw(owner, classId, left);
        JsonNode row = row(owner, "PUBLISHED", id);
        assertThat(row.path("expected").asInt()).isEqualTo(2);
        assertThat(row.path("submitted").asInt()).isEqualTo(1);
        assertThat(row.path("ungraded").asInt()).isEqualTo(1);
        assertThat(assignment(owner, id).path("students").findValuesAsString("fullName"))
                .containsExactly("Nguyễn Minh An", "Trần Quốc Bảo");
        JsonNode waiting = expect(200, get("/api/assignments/waiting", owner.token())).body();
        assertThat(waiting).hasSize(1);
        assertThat(waiting.at("/0/waiting").asInt()).isEqualTo(1);

        // Whoever handed in work stays in the list after leaving
        withdraw(owner, classId, an);
        assertThat(assignment(owner, id).path("students").findValuesAsString("fullName"))
                .containsExactly("Nguyễn Minh An", "Trần Quốc Bảo");
        expect(200, grade(owner, workOf(owner, id, an), 1, 8, null));
        assertThat(row(owner, "PUBLISHED", id).path("ungraded").asInt()).isZero();
        assertThat(expect(200, get("/api/assignments/waiting", owner.token())).body()).isEmpty();
        assertThat(row(owner, id, bao).path("work").isNull()).isTrue();
    }

    @Test
    void onlyAssignmentsWithoutWorkCanBeDeleted() {
        Account owner = owner("Xóa bài");
        UUID classId = createClass(owner, "Toán 9A", 10);
        Learner student = learner(owner, classId, "Nguyễn Minh An");
        UUID attached = file(owner, "de-bai.pdf");
        UUID empty = published(owner, classId, "Giao nhầm", attached);
        UUID used = published(owner, classId, "Có bài nộp");
        expect(201, submit(student, used, 0, "Em nộp bài"));

        expect(204, delete("/api/assignments/" + empty, owner));
        expect(404, get("/api/assignments/" + empty, owner.token()));
        assertThat(count("files", "id = ?", attached)).isZero();
        expectCode(409, "ASSIGNMENT_HAS_WORK", delete("/api/assignments/" + used, owner));

        expect(200, patch("/api/assignments/" + used, owner.token(), Map.of("status", "CLOSED")));
        JsonNode closed = expect(200, get("/api/assignments?status=CLOSED&classId=" + classId, owner.token())).body();
        assertThat(closed.path("total").asInt()).isEqualTo(1);
        assertThat(closed.path("closed").asInt()).isEqualTo(1);
        assertThat(closed.path("published").asInt()).isZero();
        expect(200, patch("/api/assignments/" + used, owner.token(), Map.of("status", "PUBLISHED")));
    }

    @Test
    void teachersWorkOnlyWithTheirClasses() {
        Account owner = centerOwner("Phạm vi giáo viên", superAdmin());
        Account teacher = teacherOf(owner);
        UUID own = createClass(owner, "Lớp của tôi", 10);
        UUID other = createClass(owner, "Lớp người khác", 10);
        expect(201, post("/api/classes/" + own + "/teachers", owner.token(), Map.of("teacherId", teacher.membershipId())));
        Learner student = learner(owner, own, "Nguyễn Minh An");
        expect(201, enroll(owner, other, student.id()));
        UUID attached = file(owner, "de-bai.pdf");
        UUID foreign = published(owner, other, "Bài lớp khác", attached);
        expect(201, submit(student, foreign, 0, "Bài nộp ở lớp khác"));
        String work = workOf(owner, foreign, student);

        UUID mine = published(teacher, own, "Bài lớp tôi");
        assertThat(expect(200, get("/api/assignments?status=PUBLISHED", teacher.token())).body().path("items")
                .findValuesAsString("title")).containsExactly("Bài lớp tôi");
        assertThat(expect(200, get("/api/assignments/waiting", teacher.token())).body()).isEmpty();
        expect(404, get("/api/assignments?status=PUBLISHED&classId=" + other, teacher.token()));
        expect(404, assign(teacher, other, "DRAFT", homework("Lấn lớp", inDays(1), true)));
        expect(404, get("/api/assignments/" + foreign, teacher.token()));
        expect(404, patch("/api/assignments/" + foreign, teacher.token(), Map.of("status", "CLOSED")));
        expect(404, delete("/api/assignments/" + foreign, teacher));
        expect(404, get("/api/submissions/" + work, teacher.token()));
        expect(404, grade(teacher, work, 1, 10, null));
        expect(404, post("/api/assignments/" + foreign + "/grades/publish", teacher.token(), null));
        assertThat(downloadStatus(teacher, attached)).isEqualTo(404);
        // The student is in both classes, but the teacher only sees the work of the own class
        expect(404, ownAssignment(teacher, student, foreign));
        assertThat(expect(200, get("/api/students/" + student.id() + "/assignments", teacher.token())).body()
                .findValuesAsString("title")).containsExactly("Bài lớp tôi");

        Account stranger = owner("Đơn vị khác");
        expect(404, get("/api/assignments/" + mine, stranger.token()));
        expect(404, get("/api/submissions/" + work, stranger.token()));
        expect(404, assign(stranger, own, "DRAFT", homework("Khác đơn vị", inDays(1), true)));
        for (Account reader : List.of(student.account(), parentOf(owner, student.id()), superAdmin())) {
            expect(403, get("/api/assignments?status=PUBLISHED", reader.token()));
            expect(403, get("/api/assignments/" + mine, reader.token()));
            expect(403, assign(reader, own, "DRAFT", homework("Không có quyền", inDays(1), true)));
        }
    }

    private List<String> titles(Learner student) {
        return expect(200, get("/api/students/" + student.id() + "/assignments", student.account().token())).body()
                .findValuesAsString("title");
    }

    private JsonNode row(Account user, String status, UUID id) {
        return expect(200, get("/api/assignments?status=" + status, user.token())).body().path("items").valueStream()
                .filter(a -> id.equals(uuid(a.path("id")))).findFirst().orElseThrow();
    }
}
