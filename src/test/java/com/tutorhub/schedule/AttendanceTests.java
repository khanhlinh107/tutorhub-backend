package com.tutorhub.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.support.ApiTestSupport;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** FR08: attendance of whole lessons, corrections with a log, make-up lessons and the monthly table. */
public class AttendanceTests extends ApiTestSupport {

    private static final LocalDate TODAY = BusinessTime.today();
    private static final LocalDate LAST_WEEK = TODAY.minusDays(7);

    @Test
    void aClassOfThirtyIsSavedInOneRequest() {
        Account owner = owner("Lớp 30 em");
        UUID classId = createClass(owner, "Toán 9A", 30);
        for (int i = 0; i < 30; i++) {
            enrollFrom(owner, classId, "Nguyễn Văn " + (char) ('A' + i % 26) + i, LAST_WEEK);
        }
        UUID lesson = addLesson(owner, classId, TODAY);

        JsonNode sheet = sheet(owner, lesson);
        assertThat(sheet.path("students")).hasSize(30)
                .allSatisfy(s -> assertThat(s.path("status").isNull()).isTrue());
        List<Map<String, Object>> records = everyone(sheet, "PRESENT");
        records.set(3, item(sheet, 3, "ABSENT_EXCUSED", null, "Mẹ báo ốm"));
        records.set(7, item(sheet, 7, "LATE", 10, null));
        records.set(14, item(sheet, 14, "ABSENT_UNEXCUSED", 25, null));

        JsonNode saved = expect(200, save(owner, lesson, 0, records, null)).body();
        assertThat(saved.path("version").asInt()).isEqualTo(1);
        assertThat(saved.at("/session/status").asString()).isEqualTo("HELD");
        assertThat(saved.at("/students/3/status").asString()).isEqualTo("ABSENT_EXCUSED");
        assertThat(saved.at("/students/3/note").asString()).isEqualTo("Mẹ báo ốm");
        assertThat(saved.at("/students/7/lateMinutes").asInt()).isEqualTo(10);
        assertThat(saved.at("/students/14/lateMinutes").isNull()).isTrue(); // minutes only belong to LATE
        assertThat(saved.path("history")).isEmpty();
        assertThat(rows(lesson)).isEqualTo(30);

        // The saved lesson is history: it can no longer be cancelled or moved
        expectCode(409, "SESSION_HELD", patch("/api/sessions/" + lesson, owner.token(), Map.of("status", "CANCELLED")));
        // The next lesson shows how each student did in this one
        JsonNode next = sheet(owner, addLesson(owner, classId, TODAY, "20:00", "21:00"));
        assertThat(next.at("/students/3/previous").asString()).isEqualTo("ABSENT_EXCUSED");
        assertThat(next.at("/students/0/previous").asString()).isEqualTo("PRESENT");
    }

    @Test
    void studentsAreSortedByGivenName() {
        Account owner = owner("Lớp xếp tên");
        UUID classId = createClass(owner, "Văn", 10);
        for (String name : List.of("Vũ Thu Giang", "Đỗ Tiến Dũng", "Nguyễn Minh An", "Trần Quốc Bảo", "Lê Đức",
                "Phạm Ngọc Ánh")) {
            enrollFrom(owner, classId, name, LAST_WEEK);
        }
        assertThat(sheet(owner, addLesson(owner, classId, TODAY)).path("students"))
                .extracting(s -> s.path("fullName").asString()).containsExactly("Nguyễn Minh An", "Phạm Ngọc Ánh",
                        "Trần Quốc Bảo", "Đỗ Tiến Dũng", "Lê Đức", "Vũ Thu Giang");
    }

    @Test
    void invalidAttendanceIsRejected() {
        Account owner = owner("Lớp dữ liệu sai");
        UUID classId = createClass(owner, "Toán", 10);
        enrollFrom(owner, classId, "Trần An", LAST_WEEK);
        enrollFrom(owner, classId, "Trần Bình", LAST_WEEK);
        UUID outsider = enrollFrom(owner, createClass(owner, "Lớp khác", 10), "Trần Cường", LAST_WEEK);
        UUID lesson = addLesson(owner, classId, TODAY);
        JsonNode sheet = sheet(owner, lesson);
        List<Map<String, Object>> all = everyone(sheet, "PRESENT");

        expectCode(400, "ATTENDANCE_INCOMPLETE", save(owner, lesson, 0, all.subList(0, 1), null));
        expectCode(400, "DUPLICATE_STUDENT", save(owner, lesson, 0, List.of(all.get(0), all.get(0)), null));
        expectCode(400, "STUDENT_NOT_IN_SESSION", save(owner, lesson, 0,
                List.of(all.get(0), Map.of("enrollmentId", outsider, "status", "PRESENT")), null));
        expectCode(400, "VALIDATION_ERROR", save(owner, lesson, 0,
                List.of(all.get(0), item(sheet, 1, "LATE", 0, null)), null));
        expectCode(400, "MALFORMED_REQUEST", save(owner, lesson, 0,
                List.of(all.get(0), item(sheet, 1, "SLEEPING", null, null)), null));
        assertThat(rows(lesson)).isZero();

        UUID tomorrow = addLesson(owner, classId, TODAY.plusDays(1));
        expectCode(409, "SESSION_NOT_STARTED",
                save(owner, tomorrow, 0, everyone(sheet(owner, tomorrow), "PRESENT"), null));
        expect(200, patch("/api/sessions/" + lesson, owner.token(), Map.of("status", "CANCELLED")));
        expectCode(409, "SESSION_CANCELLED", save(owner, lesson, 0, all, null));
    }

    @Test
    void laterChangesNeedAReasonAndStayInTheLog() {
        Account owner = owner("Lớp sửa điểm danh");
        UUID classId = createClass(owner, "Toán", 10);
        enrollFrom(owner, classId, "Cao Minh Quân", LAST_WEEK);
        enrollFrom(owner, classId, "Lê An", LAST_WEEK);
        UUID today = addLesson(owner, classId, TODAY);
        UUID earlier = addLesson(owner, classId, LAST_WEEK);
        for (UUID lesson : List.of(today, earlier)) {
            expect(200, save(owner, lesson, 0, everyone(sheet(owner, lesson), "ABSENT_UNEXCUSED"), null));
        }

        JsonNode sheet = sheet(owner, earlier);
        List<Map<String, Object>> change = List.of(item(sheet, 1, "ABSENT_EXCUSED", null, null));
        expectCode(400, "REASON_REQUIRED", save(owner, earlier, 1, change, "  "));
        // An unchanged row is not a change
        expect(200, save(owner, earlier, 1, List.of(item(sheet, 0, "ABSENT_UNEXCUSED", null, null)), null));
        JsonNode changed = expect(200, save(owner, earlier, 2, change, "Có đơn xin phép")).body();
        assertThat(changed.at("/students/1/status").asString()).isEqualTo("ABSENT_EXCUSED");
        assertThat(changed.at("/students/0/status").asString()).isEqualTo("ABSENT_UNEXCUSED");
        assertThat(changed.path("history")).hasSize(1);
        JsonNode edit = changed.at("/history/0");
        assertThat(edit.path("studentName").asString()).isEqualTo("Cao Minh Quân");
        assertThat(edit.path("from").asString()).isEqualTo("ABSENT_UNEXCUSED");
        assertThat(edit.path("to").asString()).isEqualTo("ABSENT_EXCUSED");
        assertThat(edit.path("reason").asString()).isEqualTo("Có đơn xin phép");
        assertThat(edit.path("by").asString()).isEqualTo("Nguyễn Văn Thử");

        // On the day itself a slip is corrected without a reason, but it is logged as well
        JsonNode sameDay = expect(200, save(owner, today, 1,
                List.of(item(sheet(owner, today), 0, "LATE", 5, null)), null)).body();
        assertThat(sameDay.path("history")).hasSize(1);
        assertThat(sameDay.at("/history/0/reason").isNull()).isTrue();
    }

    @Test
    void simultaneousSavesDoNotOverwriteEachOther() throws Exception {
        Account owner = owner("Lớp lưu cùng lúc");
        UUID classId = createClass(owner, "Toán", 10);
        enrollFrom(owner, classId, "Lê An", LAST_WEEK);
        UUID lesson = addLesson(owner, classId, TODAY);
        JsonNode sheet = sheet(owner, lesson);
        List<String> statuses = List.of("PRESENT", "LATE", "ABSENT_EXCUSED", "ABSENT_UNEXCUSED");
        List<Result> results = together(4, i -> save(owner, lesson, 0, everyone(sheet, statuses.get(i)), null));
        assertThat(results).extracting(Result::status).containsExactlyInAnyOrder(200, 409, 409, 409);
        assertThat(results).filteredOn(r -> r.status() == 409)
                .allSatisfy(r -> assertThat(r.code()).isEqualTo("ATTENDANCE_CHANGED"));
        assertThat(rows(lesson)).isEqualTo(1);
    }

    @Test
    void makeupIsForStudentsWhoMissedWithPermission() {
        Account owner = owner("Lớp bù cho vài em");
        UUID classId = createClass(owner, "Anh 8", 10);
        for (String name : List.of("Lê An", "Lê Bình", "Lê Chi")) {
            enrollFrom(owner, classId, name, LAST_WEEK);
        }
        UUID lesson = addLesson(owner, classId, TODAY.minusDays(3));
        JsonNode sheet = sheet(owner, lesson);
        expectCode(409, "MAKEUP_NOT_NEEDED", makeup(owner, lesson, TODAY.minusDays(1)));
        expect(200, save(owner, lesson, 0, List.of(item(sheet, 0, "ABSENT_EXCUSED", null, null),
                item(sheet, 1, "ABSENT_EXCUSED", null, null), item(sheet, 2, "ABSENT_UNEXCUSED", null, null)), null));

        UUID first = uuid(expect(201, makeup(owner, lesson, TODAY.minusDays(1))).body().path("id"));
        expectCode(409, "MAKEUP_EXISTS", makeup(owner, lesson, TODAY));
        JsonNode makeupSheet = sheet(owner, first);
        assertThat(names(makeupSheet)).containsExactly("Lê An", "Lê Bình");
        expect(200, save(owner, first, 0, List.of(item(makeupSheet, 0, "PRESENT", null, null),
                item(makeupSheet, 1, "ABSENT_EXCUSED", null, null)), null));
        assertThat(names(sheet(owner, first))).containsExactly("Lê An", "Lê Bình"); // saved rows stay visible

        // Bình missed the make-up lesson too, so one more is possible, only for them
        UUID second = uuid(expect(201, makeup(owner, lesson, TODAY)).body().path("id"));
        JsonNode secondSheet = sheet(owner, second);
        assertThat(names(secondSheet)).containsExactly("Lê Bình");
        expect(200, save(owner, second, 0, everyone(secondSheet, "PRESENT"), null));
        expectCode(409, "MAKEUP_NOT_NEEDED", makeup(owner, lesson, TODAY.plusDays(1)));

        // Made-up absences restore the percentage; the absence without permission stays
        JsonNode month = month(owner, classId, YearMonth.from(TODAY.minusDays(3)));
        if (YearMonth.from(TODAY).equals(YearMonth.from(TODAY.minusDays(3)))) {
            assertThat(month.path("students")).extracting(s -> s.path("percent").asInt()).containsExactly(100, 100, 0);
            assertThat(month.at("/lessons/1/makeupFor").asString()).isEqualTo(TODAY.minusDays(3).toString());
        }
    }

    @Test
    void makeupOfACancelledLessonIsForTheWholeClass() {
        Account owner = owner("Lớp bù cả lớp");
        UUID classId = createClass(owner, "Anh 8", 10);
        enrollFrom(owner, classId, "Lê An", LAST_WEEK);
        enrollFrom(owner, classId, "Lê Bình", LAST_WEEK);
        UUID lesson = addLesson(owner, classId, TODAY.minusDays(3));
        expect(200, patch("/api/sessions/" + lesson, owner.token(), Map.of("status", "CANCELLED")));
        enrollFrom(owner, classId, "Lê Chi", TODAY.minusDays(1)); // joined after the cancelled lesson
        UUID makeup = uuid(expect(201, makeup(owner, lesson, TODAY)).body().path("id"));
        assertThat(names(sheet(owner, makeup))).containsExactly("Lê An", "Lê Bình");
    }

    @Test
    void onlyStudentsEnrolledThatDayAreListed() {
        Account owner = owner("Lớp vào ra");
        UUID classId = createClass(owner, "Toán", 10);
        UUID stays = enrollFrom(owner, classId, "Lê An", LAST_WEEK);
        UUID leaves = enrollFrom(owner, classId, "Lê Bình", LAST_WEEK);
        enrollFrom(owner, classId, "Lê Chi", TODAY); // joins today
        UUID earlier = addLesson(owner, classId, TODAY.minusDays(5));
        UUID today = addLesson(owner, classId, TODAY);
        assertThat(names(sheet(owner, earlier))).containsExactly("Lê An", "Lê Bình");
        assertThat(names(sheet(owner, today))).containsExactly("Lê An", "Lê Bình", "Lê Chi");
        expect(200, save(owner, earlier, 0, everyone(sheet(owner, earlier), "PRESENT"), null));

        // Leaving before a lesson that was attended would make that lesson free of charge
        String path = "/api/classes/" + classId + "/enrollments/";
        expectCode(409, "ATTENDED_OUTSIDE_PERIOD", patch(path + leaves, owner.token(),
                Map.of("status", "WITHDRAWN", "endDate", TODAY.minusDays(6))));
        expectCode(409, "ATTENDED_OUTSIDE_PERIOD", patch(path + stays, owner.token(),
                Map.of("startDate", TODAY.minusDays(4))));
        expect(200, patch(path + leaves, owner.token(), Map.of("status", "WITHDRAWN", "endDate", TODAY.minusDays(2))));
        assertThat(names(sheet(owner, today))).containsExactly("Lê An", "Lê Chi");

        // A lesson moved to a day before somebody joined is not theirs
        UUID movedLesson = addLesson(owner, classId, TODAY, "08:00", "09:00");
        expect(200, patch("/api/sessions/" + movedLesson, owner.token(), Map.of("slot",
                Map.of("date", TODAY.minusDays(1), "startTime", "08:00", "endTime", "09:00"))));
        assertThat(names(sheet(owner, movedLesson))).containsExactly("Lê An");
    }

    @Test
    void monthlyTableShowsEveryLessonAndThePercentage() {
        Account owner = owner("Lớp chuyên cần");
        UUID classId = createClass(owner, "Toán", 10);
        YearMonth month = YearMonth.from(TODAY).minusMonths(1);
        LocalDate first = month.atDay(2);
        UUID an = enrollFrom(owner, classId, "Lê An", month.atDay(1));
        enrollFrom(owner, classId, "Lê Bình", month.atDay(10));
        List<String> statusOfAn = List.of("PRESENT", "LATE", "ABSENT_EXCUSED", "ABSENT_UNEXCUSED");
        for (int i = 0; i < 4; i++) {
            UUID lesson = addLesson(owner, classId, first.plusDays(i * 5L)); // the 2nd, 7th, 12th and 17th
            JsonNode sheet = sheet(owner, lesson);
            String status = statusOfAn.get(i);
            List<Map<String, Object>> records = everyone(sheet, "PRESENT");
            records.set(0, item(sheet, 0, status, null, null));
            expect(200, save(owner, lesson, 0, records, null));
        }
        UUID open = addLesson(owner, classId, first.plusDays(20));
        UUID cancelled = addLesson(owner, classId, first.plusDays(21));
        expect(200, patch("/api/sessions/" + cancelled, owner.token(), Map.of("status", "CANCELLED")));

        JsonNode table = month(owner, classId, month);
        assertThat(table.path("warnBelow").asInt()).isEqualTo(80);
        assertThat(table.path("lessons")).hasSize(5);
        assertThat(table.at("/lessons/4/id").asString()).isEqualTo(open.toString());
        assertThat(table.at("/lessons/4/status").asString()).isEqualTo("SCHEDULED");
        JsonNode rowOfAn = table.at("/students/0");
        assertThat(rowOfAn.path("enrollmentId").asString()).isEqualTo(an.toString());
        assertThat(rowOfAn.path("attended").asInt()).isEqualTo(2);
        assertThat(rowOfAn.path("total").asInt()).isEqualTo(4);
        assertThat(rowOfAn.path("percent").asInt()).isEqualTo(50);
        JsonNode rowOfBinh = table.at("/students/1");
        assertThat(rowOfBinh.path("total").asInt()).isEqualTo(2);
        assertThat(rowOfBinh.path("percent").asInt()).isEqualTo(100);
        assertThat(rowOfBinh.path("statuses")).hasSize(2);
        assertThat(month(owner, classId, month.minusMonths(1)).path("students")).isEmpty();
        expectCode(400, "MALFORMED_REQUEST",
                get("/api/classes/" + classId + "/attendance?month=2027-13", owner.token()));
    }

    @Test
    void onlyTheOwnerAndAssignedTeachersMayOpenAttendance() {
        Account owner = centerOwner("Trung tâm điểm danh", superAdmin());
        Account teacher = teacherOf(owner);
        Account colleague = teacherOf(owner);
        UUID classId = createClass(owner, "Lý 9", 10);
        expect(201, post("/api/classes/" + classId + "/teachers", owner.token(),
                Map.of("teacherId", teacher.membershipId())));
        enrollFrom(owner, classId, "Lê An", LAST_WEEK);
        UUID lesson = addLesson(owner, classId, TODAY);
        String path = "/api/sessions/" + lesson + "/attendance";
        String monthPath = "/api/classes/" + classId + "/attendance?month=" + YearMonth.from(TODAY);

        JsonNode sheet = sheet(teacher, lesson);
        for (Account stranger : List.of(colleague, owner("Đơn vị khác"))) {
            expect(404, get(path, stranger.token()));
            expect(404, save(stranger, lesson, 0, everyone(sheet, "PRESENT"), null));
            expect(404, get(monthPath, stranger.token()));
        }
        expect(401, get(path, null));
        expect(403, get(path, superAdmin().token()));
        assertThat(rows(lesson)).isZero();

        expect(200, save(teacher, lesson, 0, everyone(sheet, "PRESENT"), null));
        expect(200, get(monthPath, teacher.token()));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM audit_events WHERE entity_id = ? AND action = 'ATTENDANCE_RECORDED'
                AND actor_user_id = (SELECT user_id FROM memberships WHERE id = ?)""", Integer.class, lesson,
                teacher.membershipId())).isEqualTo(1);
    }

    private UUID enrollFrom(Account owner, UUID classId, String name, LocalDate start) {
        return uuid(expect(201, post("/api/classes/" + classId + "/enrollments", owner.token(),
                Map.of("studentId", createStudent(owner, name), "startDate", start))).body().path("id"));
    }

    private UUID addLesson(Account owner, UUID classId, LocalDate date) {
        return addLesson(owner, classId, date, "18:00", "19:30");
    }

    private UUID addLesson(Account owner, UUID classId, LocalDate date, String start, String end) {
        return uuid(expect(201, post("/api/classes/" + classId + "/sessions", owner.token(),
                Map.of("date", date, "startTime", start, "endTime", end))).body().path("id"));
    }

    private Result makeup(Account owner, UUID lesson, LocalDate date) {
        return post("/api/sessions/" + lesson + "/makeup", owner.token(),
                Map.of("date", date, "startTime", "14:00", "endTime", "15:30"));
    }

    private JsonNode sheet(Account user, UUID lesson) {
        return expect(200, get("/api/sessions/" + lesson + "/attendance", user.token())).body();
    }

    private JsonNode month(Account user, UUID classId, YearMonth month) {
        return expect(200, get("/api/classes/" + classId + "/attendance?month=" + month, user.token())).body();
    }

    private Result save(Account user, UUID lesson, int version, List<Map<String, Object>> records, String reason) {
        Map<String, Object> body = new HashMap<>(Map.of("version", version, "records", records));
        body.put("reason", reason);
        return call(HttpMethod.PUT, "/api/sessions/" + lesson + "/attendance", user.token(), body);
    }

    private int rows(UUID lesson) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM attendance WHERE session_id = ?", Integer.class, lesson);
    }

    private static List<Map<String, Object>> everyone(JsonNode sheet, String status) {
        return new ArrayList<>(IntStream.range(0, sheet.path("students").size())
                .mapToObj(i -> item(sheet, i, status, null, null)).toList());
    }

    private static Map<String, Object> item(JsonNode sheet, int index, String status, Integer minutes, String note) {
        Map<String, Object> record = new HashMap<>();
        record.put("enrollmentId", sheet.at("/students/" + index + "/enrollmentId").asString());
        record.put("status", status);
        record.put("lateMinutes", minutes);
        record.put("note", note);
        return record;
    }

    private static List<String> names(JsonNode sheet) {
        return StreamSupport.stream(sheet.path("students").spliterator(), false)
                .map(s -> s.path("fullName").asString()).toList();
    }
}
