package com.tutorhub.learning;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.LearningTestSupport;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Handing in work, grading it and publishing the grades (FR16). */
public class SubmissionTests extends LearningTestSupport {

    @Test
    void lateWorkIsMarkedAndOverdueAssignmentsStayOpen() {
        Account owner = owner("Nộp muộn");
        UUID classId = createClass(owner, "Toán 9A", 10);
        Learner onTime = learner(owner, classId, "Nguyễn Đúng Hạn");
        Learner late = learner(owner, classId, "Trần Nộp Muộn");
        Learner missing = learner(owner, classId, "Lê Không Nộp");
        UUID id = published(owner, classId, "Hệ thức Vi-ét");

        JsonNode first = expect(201, submit(onTime, id, 0, "  Em nộp bài ạ. ", file(onTime.account(), "trang-1.png"))).body();
        assertThat(first.path("state").asString()).isEqualTo("SUBMITTED");
        assertThat(first.at("/work/minutesLate").asInt()).isZero();
        assertThat(first.at("/work/content").asString()).isEqualTo("Em nộp bài ạ.");
        assertThat(first.at("/work/files/0/name").asString()).isEqualTo("trang-1.png");

        dueMinutesAgo(id, 75);
        assertThat(expect(200, ownAssignment(late.account(), late, id)).body().path("canSubmit").asBoolean()).isTrue();
        assertThat(expect(201, submit(late, id, 0, "Em nộp muộn")).body().at("/work/minutesLate").asInt()).isEqualTo(75);
        assertThat(row(owner, id, late).at("/work/minutesLate").asInt()).isEqualTo(75);
        // Work that is late cannot be replaced any more
        expectCode(409, "RESUBMIT_NOT_ALLOWED", submit(late, id, 1, "Nộp lại"));

        expect(200, patch("/api/assignments/" + id, owner.token(), Map.of("status", "CLOSED")));
        expectCode(409, "ASSIGNMENT_CLOSED", submit(missing, id, 0, "Quá muộn"));
        assertThat(expect(200, ownAssignment(missing.account(), missing, id)).body().path("state").asString())
                .isEqualTo("MISSED");
    }

    @Test
    void theWholeLastMinuteIsOnTime() {
        Account owner = owner("Phút cuối");
        UUID classId = createClass(owner, "Toán 9A", 10);
        Learner student = learner(owner, classId, "Nguyễn Minh An");
        UUID id = published(owner, classId, "Bài 1");
        jdbc.update("UPDATE assignments SET due_at = ? WHERE id = ?",
                java.time.OffsetDateTime.now().minusSeconds(30), id);
        JsonNode seen = expect(201, submit(student, id, 0, "Vừa kịp")).body();
        assertThat(seen.at("/work/minutesLate").asInt()).isZero();
        assertThat(seen.path("canSubmit").asBoolean()).isTrue();
    }

    @Test
    void workCanBeReplacedUntilTheDeadline() {
        Account owner = owner("Nộp lại");
        UUID classId = createClass(owner, "Toán 9A", 10);
        Learner student = learner(owner, classId, "Nguyễn Minh An");
        UUID id = published(owner, classId, "Bài 1");
        expectCode(400, "EMPTY_SUBMISSION", submit(student, id, 0, "  "));

        UUID page1 = file(student.account(), "trang-1.png");
        UUID page2 = file(student.account(), "trang-2-mo.png");
        expect(201, submit(student, id, 0, null, page1, page2));
        String work = workOf(owner, id, student);
        expect(200, grade(owner, work, 1, 5, "Trang 2 mờ quá"));

        // Another device still shows the assignment without any work
        expectCode(409, "SUBMISSION_CHANGED", submit(student, id, 0, "Từ máy khác"));
        UUID page3 = file(student.account(), "trang-2-ro.png");
        JsonNode again = expect(201, submit(student, id, 1, "Em chụp lại trang 2", page1, page3)).body();
        assertThat(again.at("/work/attemptNo").asInt()).isEqualTo(2);
        assertThat(again.at("/work/files").findValuesAsString("name")).containsExactly("trang-1.png", "trang-2-ro.png");
        assertThat(downloadStatus(owner, page2)).isEqualTo(404);

        // The grade belonged to the old work, and a teacher who still reads the old work cannot save one
        assertThat(row(owner, id, student).at("/work/score").isNull()).isTrue();
        expectCode(409, "SUBMISSION_CHANGED", grade(owner, work, 1, 5, null));
        expect(200, grade(owner, work, 2, 9, null));

        Map<String, Object> once = homework("Bài 1", inDays(7), false);
        expect(200, patch("/api/assignments/" + id, owner.token(), Map.of("details", once)));
        expectCode(409, "RESUBMIT_NOT_ALLOWED", submit(student, id, 2, "Lần nữa"));
        assertThat(expect(200, ownAssignment(student.account(), student, id)).body().path("canSubmit").asBoolean())
                .isFalse();
    }

    @Test
    void gradesAreHiddenUntilTheyArePublished() {
        Account owner = owner("Công bố điểm");
        UUID classId = createClass(owner, "Toán 9A", 10);
        Learner student = learner(owner, classId, "Nguyễn Minh An");
        Learner ungraded = learner(owner, classId, "Trần Quốc Bảo");
        Account parent = parentOf(owner, student.id());
        UUID id = published(owner, classId, "Căn bậc hai");
        expect(201, submit(student, id, 0, "Bài của An"));
        expect(201, submit(ungraded, id, 0, "Bài của Bảo"));
        String work = workOf(owner, id, student);
        expectCode(409, "NOTHING_TO_PUBLISH", post("/api/assignments/" + id + "/grades/publish", owner.token(), null));

        expectCode(400, "SCORE_ABOVE_MAX", grade(owner, work, 1, 10.5, null));
        for (Object wrong : List.of(-1, 8.555, 1000)) {
            expectCode(400, "VALIDATION_ERROR", grade(owner, work, 1, wrong, null));
        }
        JsonNode graded = expect(200, grade(owner, work, 1, 8.5, "Bài 3 thiếu điều kiện xác định.")).body();
        assertThat(graded.path("score").asDouble()).isEqualTo(8.5);
        assertThat(graded.path("gradedBy").asString()).isEqualTo("Nguyễn Văn Thử");
        for (Account reader : List.of(student.account(), parent)) {
            JsonNode hidden = expect(200, ownAssignment(reader, student, id)).body();
            assertThat(hidden.path("state").asString()).isEqualTo("SUBMITTED");
            assertThat(hidden.at("/work/score").isNull()).isTrue();
            assertThat(hidden.at("/work/feedback").isNull()).isTrue();
            assertThat(hidden.at("/work/gradedBy").isNull()).isTrue();
            assertThat(expect(200, get("/api/students/" + student.id() + "/assignments", reader.token())).body()
                    .at("/0/score").isNull()).isTrue();
        }

        JsonNode after = expect(200, post("/api/assignments/" + id + "/grades/publish", owner.token(), null)).body();
        assertThat(after.path("students").valueStream().filter(s -> s.at("/work/gradePublished").asBoolean())).hasSize(1);
        for (Account reader : List.of(student.account(), parent)) {
            JsonNode shown = expect(200, ownAssignment(reader, student, id)).body();
            assertThat(shown.path("state").asString()).isEqualTo("GRADED");
            assertThat(shown.at("/work/score").asDouble()).isEqualTo(8.5);
            assertThat(shown.at("/work/feedback").asString()).startsWith("Bài 3");
            assertThat(shown.path("canSubmit").asBoolean()).isFalse();
        }
        assertThat(expect(200, ownAssignment(ungraded.account(), ungraded, id)).body().path("state").asString())
                .isEqualTo("SUBMITTED");
        expectCode(409, "RESUBMIT_NOT_ALLOWED", submit(student, id, 1, "Sửa sau khi có điểm"));

        // A correction is shown at once and both values stay in the audit log
        expect(200, grade(owner, work, 1, 9, "Chấm lại bài 3."));
        assertThat(expect(200, ownAssignment(student.account(), student, id)).body().at("/work/score").asDouble())
                .isEqualTo(9);
        assertThat(jdbc.queryForObject("SELECT before_data FROM audit_events WHERE entity_id = ? "
                + "AND action = 'WORK_GRADED' AND before_data IS NOT NULL", String.class, UUID.fromString(work)))
                .contains("8.50");
        Map<String, Object> changed = homework("Căn bậc hai", inDays(7), true);
        changed.put("maxScore", 5);
        expectCode(409, "MAX_SCORE_LOCKED", patch("/api/assignments/" + id, owner.token(), Map.of("details", changed)));
    }

    @Test
    void onlyMembersOfTheClassHandInAndDownload() {
        Account owner = owner("Quyền nộp bài");
        UUID classId = createClass(owner, "Toán 9A", 10);
        UUID otherClass = createClass(owner, "Văn 7", 10);
        Learner member = learner(owner, classId, "Nguyễn Minh An");
        Learner classmate = learner(owner, classId, "Trần Quốc Bảo");
        Learner outsider = learner(owner, otherClass, "Lê Lớp Khác");
        UUID attached = file(owner, "de-bai.pdf");
        UUID id = published(owner, classId, "Bài 1", attached);
        UUID page = file(member.account(), "trang-1.png");
        expect(201, submit(member, id, 0, null, page));

        assertThat(downloadStatus(member.account(), attached)).isEqualTo(200);
        assertThat(downloadStatus(member.account(), page)).isEqualTo(200);
        assertThat(downloadStatus(owner, page)).isEqualTo(200);
        Account parent = parentOf(owner, member.id());
        assertThat(downloadStatus(parent, attached)).isEqualTo(200);
        assertThat(downloadStatus(parent, page)).isEqualTo(200);

        // A classmate reads the assignment but never the work of others
        assertThat(downloadStatus(classmate.account(), attached)).isEqualTo(200);
        assertThat(downloadStatus(classmate.account(), page)).isEqualTo(404);
        expect(404, ownAssignment(classmate.account(), member, id));
        expectCode(400, "FILE_NOT_USABLE", submit(classmate, id, 0, null, page));

        for (Account stranger : List.of(outsider.account(), parentOf(owner, outsider.id()), owner("Đơn vị khác"))) {
            assertThat(downloadStatus(stranger, attached)).isEqualTo(404);
            assertThat(downloadStatus(stranger, page)).isEqualTo(404);
        }
        expect(404, submit(outsider, id, 0, "Không phải lớp em"));
        expect(404, ownAssignment(outsider.account(), outsider, id));
        for (Account other : List.of(owner, parent)) {
            expect(403, post("/api/assignments/" + id + "/submissions", other.token(),
                    Map.of("content", "Nộp hộ", "fileIds", List.of(), "previousAttempt", 0)));
        }
    }

    @Test
    void leavingTheClassClosesItsFilesButKeepsOwnWork() {
        Account owner = owner("Rút lớp");
        UUID classId = createClass(owner, "Toán 9A", 10);
        Learner student = learner(owner, classId, "Nguyễn Minh An");
        UUID attached = file(owner, "de-bai.pdf");
        UUID done = published(owner, classId, "Đã nộp", attached);
        UUID open = published(owner, classId, "Chưa nộp");
        UUID page = file(student.account(), "trang-1.png");
        expect(201, submit(student, done, 0, null, page));
        expect(200, grade(owner, workOf(owner, done, student), 1, 7, "Khá"));
        expect(200, post("/api/assignments/" + done + "/grades/publish", owner.token(), null));

        withdraw(owner, classId, student);
        assertThat(downloadStatus(student.account(), attached)).isEqualTo(404);
        assertThat(downloadStatus(student.account(), page)).isEqualTo(200);
        assertThat(expect(200, get("/api/students/" + student.id() + "/assignments", student.account().token())).body()
                .findValuesAsString("title")).containsExactly("Đã nộp");
        expect(404, submit(student, open, 0, "Nộp sau khi nghỉ"));
        JsonNode seen = expect(200, ownAssignment(student.account(), student, done)).body();
        assertThat(seen.path("inClass").asBoolean()).isFalse();
        assertThat(seen.path("files")).isEmpty();
        assertThat(seen.at("/work/score").asInt()).isEqualTo(7);

        // Coming back continues with the same work instead of starting a second one
        expect(200, patch("/api/classes/" + classId + "/enrollments/" + student.enrollmentId(), owner.token(),
                Map.of("discount", Map.of("type", "NONE"))));
        jdbc.update("UPDATE enrollments SET start_date = ?, end_date = ? WHERE id = ?",
                java.time.LocalDate.now().minusDays(9), java.time.LocalDate.now().minusDays(5), student.enrollmentId());
        expect(201, enroll(owner, classId, student.id()));
        assertThat(expect(200, ownAssignment(student.account(), student, done)).body().path("inClass").asBoolean())
                .isTrue();
        assertThat(assignment(owner, done).path("students")).hasSize(1);
        expect(201, submit(student, open, 0, "Nộp sau khi quay lại"));
    }

    @Test
    void twoDevicesAtTheSameMomentHandInOnce() throws Exception {
        Account owner = owner("Nộp cùng lúc");
        UUID classId = createClass(owner, "Toán 9A", 10);
        Learner student = learner(owner, classId, "Nguyễn Minh An");
        UUID id = published(owner, classId, "Bài 1");
        List<Result> results = together(4, i -> submit(student, id, 0, "Từ máy " + i));
        assertThat(results.stream().filter(r -> r.status() == 201)).hasSize(1);
        assertThat(results.stream().filter(r -> r.code().equals("SUBMISSION_CHANGED"))).hasSize(3);
        assertThat(count("submissions", "assignment_id = ?", id)).isEqualTo(1);

        UUID page = file(student.account(), "trang-1.png");
        UUID other = published(owner, classId, "Bài 2");
        List<Result> reused = together(2, i -> submit(student, i == 0 ? id : other, i == 0 ? 1 : 0, null, page));
        assertThat(reused.stream().map(Result::status)).containsExactlyInAnyOrder(201, 400);
    }
}
