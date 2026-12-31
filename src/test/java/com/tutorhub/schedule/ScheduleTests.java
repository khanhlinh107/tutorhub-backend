package com.tutorhub.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.support.ApiTestSupport;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** FR07: weekly schedules, overlaps, moving, cancelling and make-up lessons. */
public class ScheduleTests extends ApiTestSupport {

    /** Always in the future, so the whole week can still be changed. */
    private static final LocalDate MONDAY = BusinessTime.today().with(TemporalAdjusters.next(DayOfWeek.MONDAY));

    @Test
    void weeklyScheduleCreatesOneLessonPerChosenDay() {
        Account owner = owner("Lớp thầy Nam");
        UUID classId = createClass(owner, "Toán 9A", 20);

        JsonNode result = expect(201, createSchedule(owner, classId, weekly("18:00", "19:30", 4, "TUESDAY", "THURSDAY")))
                .body();
        assertThat(result.path("created").asInt()).isEqualTo(8);
        assertThat(result.path("schedules")).hasSize(2);
        // A small class has one teacher, its owner, and no rooms
        assertThat(result.at("/schedules/0/teacher/id").asString()).isEqualTo(owner.membershipId().toString());
        assertThat(result.at("/schedules/0/room").isNull()).isTrue();

        List<JsonNode> week = lessons(owner, MONDAY, MONDAY.plusDays(6), classId);
        assertThat(week).extracting(s -> s.path("date").asString())
                .containsExactly(MONDAY.plusDays(1).toString(), MONDAY.plusDays(3).toString());
        assertThat(week.getFirst().path("startTime").asString()).isEqualTo("18:00");
        assertThat(week.getFirst().path("endTime").asString()).isEqualTo("19:30");
        assertThat(week.getFirst().path("status").asString()).isEqualTo("SCHEDULED");
        assertThat(week.getFirst().path("originalDate")).isEqualTo(week.getFirst().path("date"));
        assertThat(get("/api/classes/" + classId + "/schedules", owner.token()).body()).hasSize(2);
    }

    @Test
    void invalidSchedulesAreRejected() {
        Account owner = owner("Lớp kiểm tra");
        UUID classId = createClass(owner, "Toán", 20);

        expectCode(400, "INVALID_SESSION_TIME", createSchedule(owner, classId, weekly("19:30", "18:00", 4, "MONDAY")));
        expectCode(400, "INVALID_SCHEDULE_PERIOD",
                createSchedule(owner, classId, weekly("18:00", "19:30", 60, "MONDAY")));
        expectCode(400, "SCHEDULE_HAS_NO_SESSION", createSchedule(owner, classId, Map.of("daysOfWeek",
                List.of("SUNDAY"), "startTime", "18:00", "endTime", "19:30", "from", MONDAY, "to", MONDAY.plusDays(2))));
        expectCode(400, "VALIDATION_ERROR", createSchedule(owner, classId, weekly("18:00", "19:30", 4)));
        expectCode(400, "INVALID_DATE_RANGE", get("/api/sessions?from=%s&to=%s".formatted(MONDAY,
                MONDAY.plusDays(62)), owner.token()));
        expectCode(400, "MALFORMED_REQUEST", get("/api/sessions?from=" + MONDAY, owner.token()));
        assertThat(count("schedules", classId) + count("class_sessions", classId)).isZero();

        expect(200, patch("/api/classes/" + classId, owner.token(), Map.of("status", "CLOSED")));
        expectCode(409, "CLASS_CLOSED", createSchedule(owner, classId, weekly("18:00", "19:30", 4, "MONDAY")));
        expectCode(409, "CLASS_CLOSED", post("/api/classes/" + classId + "/sessions", owner.token(),
                slot(MONDAY, "18:00", "19:30")));
    }

    /** Acceptance of task 942: a busy teacher or room is reported, with what is free instead. */
    @Test
    void busyTeacherOrRoomIsReported() {
        Account owner = centerOwner("Trung tâm trùng lịch", superAdmin());
        Account physicist = teacherOf(owner);
        Account colleague = teacherOf(owner);
        UUID physics = createClass(owner, "Lý 9", 20);
        UUID chemistry = createClass(owner, "Hóa 9", 20);
        for (UUID classId : List.of(physics, chemistry)) {
            assign(owner, classId, physicist);
        }
        assign(owner, chemistry, colleague);
        UUID room102 = createRoom(owner, "Phòng 102");
        UUID room103 = createRoom(owner, "Phòng 103");
        expect(201, createSchedule(owner, physics,
                with(weekly("17:30", "19:00", 4, "TUESDAY", "THURSDAY"), physicist.membershipId(), room102)));

        Map<String, Object> wanted = weekly("18:30", "20:00", 4, "TUESDAY", "THURSDAY");
        JsonNode both = expectCode(409, "SCHEDULE_CONFLICT",
                createSchedule(owner, chemistry, with(wanted, physicist.membershipId(), room102))).body().path("details");
        assertThat(both.path("conflicts")).hasSize(4); // teacher and room, each on two weekdays
        JsonNode first = both.at("/conflicts/0");
        assertThat(first.path("kind").asString()).isEqualTo("TEACHER");
        assertThat(first.path("className").asString()).isEqualTo("Lý 9");
        assertThat(first.path("dayOfWeek").asString()).isEqualTo("TUESDAY");
        assertThat(first.path("startTime").asString()).isEqualTo("17:30");
        assertThat(first.path("count").asInt()).isEqualTo(4);
        assertThat(both.at("/conflicts/1/kind").asString()).isEqualTo("ROOM");
        assertThat(both.at("/conflicts/1/name").asString()).isEqualTo("Phòng 102");
        assertThat(both.path("freeRooms")).extracting(r -> r.path("name").asString()).containsExactly("Phòng 103");
        assertThat(both.path("freeTeachers")).extracting(t -> t.path("id").asString())
                .containsExactly(colleague.membershipId().toString(), owner.membershipId().toString());

        JsonNode roomOnly = expectCode(409, "SCHEDULE_CONFLICT",
                createSchedule(owner, chemistry, with(wanted, colleague.membershipId(), room102))).body().path("details");
        assertThat(roomOnly.path("conflicts")).extracting(c -> c.path("kind").asString()).containsOnly("ROOM");
        assertThat(roomOnly.path("freeTeachers")).isEmpty();
        assertThat(count("class_sessions", chemistry)).isZero(); // nothing is saved when anything overlaps

        expect(201, createSchedule(owner, chemistry, with(wanted, colleague.membershipId(), room103)));
        // A lesson may start the minute another one ends
        expect(201, post("/api/classes/" + physics + "/sessions", owner.token(),
                with(slot(MONDAY.plusDays(1), "20:00", "21:00"), physicist.membershipId(), room103)));
        // The same class cannot be in two places either
        JsonNode sameClass = expectCode(409, "SCHEDULE_CONFLICT", post("/api/classes/" + physics + "/sessions",
                owner.token(), with(slot(MONDAY.plusDays(1), "18:00", "18:30"), owner.membershipId(), null)))
                .body().path("details");
        assertThat(sameClass.path("conflicts")).extracting(c -> c.path("kind").asString()).containsExactly("CLASS");
    }

    @Test
    void simultaneousRequestsCannotTakeTheSameRoom() throws Exception {
        Account owner = centerOwner("Trung tâm tranh phòng", superAdmin());
        UUID room = createRoom(owner, "Phòng 1");
        List<UUID> classIds = List.of(createClass(owner, "A", 5), createClass(owner, "B", 5), createClass(owner, "C", 5),
                createClass(owner, "D", 5));
        List<Account> teachers = classIds.stream().map(id -> {
            Account teacher = teacherOf(owner);
            assign(owner, id, teacher);
            return teacher;
        }).toList();

        List<Result> results = together(4, i -> createSchedule(owner, classIds.get(i),
                with(weekly("18:00", "19:30", 3, "MONDAY"), teachers.get(i).membershipId(), room)));
        assertThat(results).extracting(Result::status).containsExactlyInAnyOrder(201, 409, 409, 409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM class_sessions WHERE room_id = ?", Integer.class, room))
                .isEqualTo(3);
    }

    @Test
    void lessonsCanMoveAndKeepTheirOriginalDate() {
        Account owner = owner("Lớp dời buổi");
        UUID classId = createClass(owner, "Văn 7", 20);
        UUID other = createClass(owner, "Văn 8", 20);
        expect(201, createSchedule(owner, classId, weekly("18:00", "19:30", 2, "MONDAY")));
        expect(201, createSchedule(owner, other, weekly("18:00", "19:30", 2, "WEDNESDAY")));
        UUID lesson = id(lessons(owner, MONDAY, MONDAY, classId).getFirst());

        // The owner teaches both classes
        expectCode(409, "SCHEDULE_CONFLICT", move(owner, lesson, slot(MONDAY.plusDays(2), "19:00", "20:00")));
        JsonNode moved = expect(200, move(owner, lesson, slot(MONDAY.plusDays(2), "19:30", "21:00"))).body();
        assertThat(moved.path("date").asString()).isEqualTo(MONDAY.plusDays(2).toString());
        assertThat(moved.path("originalDate").asString()).isEqualTo(MONDAY.toString());
        // Moving within its own hour does not collide with itself
        expect(200, move(owner, lesson, slot(MONDAY.plusDays(2), "19:45", "21:15")));
        assertThat(lessons(owner, MONDAY, MONDAY, classId)).isEmpty();

        expectCode(400, "INVALID_SESSION_CHANGE", patch("/api/sessions/" + lesson, owner.token(), Map.of()));
        expectCode(400, "INVALID_SESSION_CHANGE",
                patch("/api/sessions/" + lesson, owner.token(), Map.of("status", "HELD")));
        expectCode(400, "INVALID_SESSION_DATE", move(owner, lesson, slot(MONDAY.plusYears(2), "19:45", "21:15")));
        assertThat(audits(owner, "SESSION_MOVED")).isEqualTo(2);
    }

    @Test
    void cancelledLessonGetsOneMakeup() {
        Account owner = owner("Lớp học bù");
        UUID classId = createClass(owner, "Anh 8", 20);
        expect(201, createSchedule(owner, classId, weekly("19:45", "21:15", 2, "SATURDAY")));
        LocalDate saturday = MONDAY.plusDays(5);
        UUID lesson = id(lessons(owner, saturday, saturday, classId).getFirst());

        expectCode(409, "MAKEUP_NOT_NEEDED", makeup(owner, lesson, slot(MONDAY, "14:00", "15:30")));
        JsonNode cancelled = expect(200, patch("/api/sessions/" + lesson, owner.token(),
                Map.of("status", "CANCELLED", "reason", " Nghỉ Tết "))).body();
        assertThat(cancelled.path("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("cancelReason").asString()).isEqualTo("Nghỉ Tết");
        expectCode(409, "SESSION_CANCELLED", cancel(owner, lesson));
        expectCode(409, "SESSION_CANCELLED", move(owner, lesson, slot(MONDAY, "14:00", "15:30")));

        JsonNode makeup = expect(201, makeup(owner, lesson, slot(MONDAY, "14:00", "15:30"))).body();
        assertThat(makeup.at("/makeupOf/id").asString()).isEqualTo(lesson.toString());
        assertThat(makeup.path("scheduleId").isNull()).isTrue();
        JsonNode original = expect(200, get("/api/sessions/" + lesson, owner.token())).body();
        assertThat(original.at("/makeups/0/id")).isEqualTo(makeup.path("id"));
        assertThat(original.at("/makeups/0/date").asString()).isEqualTo(MONDAY.toString());

        expectCode(409, "MAKEUP_EXISTS", makeup(owner, lesson, slot(MONDAY, "16:00", "17:30")));
        expectCode(409, "MAKEUP_EXISTS", patch("/api/sessions/" + lesson, owner.token(),
                Map.of("status", "SCHEDULED")));
        expectCode(409, "MAKEUP_OF_MAKEUP", makeup(owner, id(makeup), slot(MONDAY, "16:00", "17:30")));

        // After the make-up lesson is cancelled, another one or the original lesson is possible again
        expect(200, cancel(owner, id(makeup)));
        expect(201, makeup(owner, lesson, slot(MONDAY, "14:00", "15:30")));
        expect(200, cancel(owner, id(lessons(owner, MONDAY, MONDAY, classId).stream()
                .filter(s -> s.path("status").asString().equals("SCHEDULED")).findFirst().orElseThrow())));
        assertThat(expect(200, patch("/api/sessions/" + lesson, owner.token(), Map.of("status", "SCHEDULED"))).body()
                .path("status").asString()).isEqualTo("SCHEDULED");
        expectCode(409, "SESSION_NOT_CANCELLED", patch("/api/sessions/" + lesson, owner.token(),
                Map.of("status", "SCHEDULED")));
    }

    @Test
    void restoringChecksThatTheHourIsStillFree() {
        Account owner = owner("Lớp khôi phục");
        UUID classId = createClass(owner, "Toán 1", 20);
        UUID other = createClass(owner, "Toán 2", 20);
        UUID lesson = id(expect(201, post("/api/classes/" + classId + "/sessions", owner.token(),
                slot(MONDAY, "18:00", "19:30"))).body());
        expect(200, cancel(owner, lesson));
        expect(201, post("/api/classes/" + other + "/sessions", owner.token(), slot(MONDAY, "19:00", "20:00")));
        expectCode(409, "SCHEDULE_CONFLICT", patch("/api/sessions/" + lesson, owner.token(),
                Map.of("status", "SCHEDULED")));
    }

    @Test
    void changingAScheduleKeepsHistoryAndExceptions() {
        Account owner = owner("Lớp đổi lịch");
        UUID classId = createClass(owner, "Toán 6", 20);
        UUID schedule = UUID.fromString(expect(201, createSchedule(owner, classId,
                weekly("18:00", "19:30", 6, "MONDAY"))).body().at("/schedules/0/id").asString());
        List<UUID> ids = lessons(owner, MONDAY, MONDAY.plusWeeks(6), classId).stream().map(ScheduleTests::id).toList();
        assertThat(ids).hasSize(6);
        expect(200, cancel(owner, ids.get(2))); // a holiday in the third week
        expect(200, cancel(owner, ids.get(5)));
        expect(201, makeup(owner, ids.get(5), slot(MONDAY.plusWeeks(5).plusDays(2), "08:00", "09:30")));
        jdbc.update("UPDATE class_sessions SET status = 'HELD' WHERE id = ?", ids.getFirst());

        // Half an hour later from the first week on: the held and the cancelled lessons stay as they are
        JsonNode later = expect(200, patch("/api/schedules/" + schedule, owner.token(), Map.of("from", MONDAY,
                "change", Map.of("dayOfWeek", "MONDAY", "startTime", "18:30", "endTime", "20:00")))).body();
        assertThat(later.path("removed").asInt()).isEqualTo(3);
        assertThat(later.path("created").asInt()).isEqualTo(3);
        assertThat(later.path("kept").asInt()).isEqualTo(3);
        List<JsonNode> now = mondays(owner, classId);
        assertThat(now).extracting(s -> s.path("startTime").asString())
                .containsExactly("18:00", "18:30", "18:00", "18:30", "18:30", "18:00");
        assertThat(now).extracting(s -> s.path("status").asString()).containsExactly("HELD", "SCHEDULED", "CANCELLED",
                "SCHEDULED", "SCHEDULED", "CANCELLED");

        // To Tuesdays from the fourth week on: only the lesson with a make-up lesson stays
        UUID current = UUID.fromString(later.at("/schedules/0/id").asString());
        JsonNode tuesdays = expect(200, patch("/api/schedules/" + current, owner.token(), Map.of("from",
                MONDAY.plusWeeks(3), "change", Map.of("dayOfWeek", "TUESDAY", "startTime", "18:00", "endTime",
                        "19:30")))).body();
        assertThat(tuesdays.path("removed").asInt()).isEqualTo(2);
        assertThat(tuesdays.path("created").asInt()).isEqualTo(3);
        assertThat(mondays(owner, classId)).hasSize(4);

        // Stopping removes what has not been held and ends the schedule
        UUID last = UUID.fromString(tuesdays.at("/schedules/0/id").asString());
        expect(200, patch("/api/schedules/" + last, owner.token(), Map.of("from", MONDAY.plusWeeks(4))));
        assertThat(lessons(owner, MONDAY.plusWeeks(4), MONDAY.plusWeeks(6), classId))
                .extracting(s -> s.path("status").asString()).containsExactly("CANCELLED", "SCHEDULED");
        expectCode(409, "SCHEDULE_ENDED", patch("/api/schedules/" + last, owner.token(),
                Map.of("from", MONDAY.plusWeeks(5))));
    }

    @Test
    void scheduleThatNeverRanDisappears() {
        Account owner = owner("Lớp nhập nhầm");
        UUID classId = createClass(owner, "Toán", 20);
        UUID schedule = UUID.fromString(expect(201, createSchedule(owner, classId,
                weekly("18:00", "19:30", 6, "MONDAY"))).body().at("/schedules/0/id").asString());
        assertThat(expect(200, patch("/api/schedules/" + schedule, owner.token(), Map.of("from", MONDAY))).body()
                .path("removed").asInt()).isEqualTo(6);
        assertThat(count("schedules", classId) + count("class_sessions", classId)).isZero();
        assertThat(audits(owner, "SCHEDULE_ENDED")).isEqualTo(1);
    }

    @Test
    void closingAClassCancelsLaterLessons() {
        Account owner = owner("Lớp sắp đóng");
        UUID classId = createClass(owner, "Toán", 20);
        expect(201, createSchedule(owner, classId, weekly("18:00", "19:30", 3, "MONDAY")));
        expect(200, patch("/api/classes/" + classId, owner.token(), Map.of("status", "CLOSED")));
        assertThat(mondays(owner, classId)).hasSize(3)
                .allSatisfy(s -> assertThat(s.path("status").asString()).isEqualTo("CANCELLED"));
        // The hour is free again
        expect(201, createSchedule(owner, createClass(owner, "Toán mới", 20), weekly("18:00", "19:30", 3, "MONDAY")));
    }

    @Test
    void teacherSchedulesOnlyAssignedClasses() {
        Account owner = centerOwner("Trung tâm phân công", superAdmin());
        Account teacher = teacherOf(owner);
        Account colleague = teacherOf(owner);
        UUID mine = createClass(owner, "Lớp của tôi", 20);
        UUID theirs = createClass(owner, "Lớp người khác", 20);
        assign(owner, mine, teacher);
        assign(owner, theirs, colleague);
        UUID room = createRoom(owner, "Phòng 1");
        JsonNode theirSchedule = expect(201, createSchedule(owner, theirs,
                with(weekly("18:00", "19:30", 2, "MONDAY"), null, room))).body();
        // The only assigned teacher is chosen when the owner names none
        assertThat(theirSchedule.at("/schedules/0/teacher/id").asString())
                .isEqualTo(colleague.membershipId().toString());
        UUID theirLesson = id(lessons(owner, MONDAY, MONDAY, theirs).getFirst());

        JsonNode options = expect(200, get("/api/classes/" + mine + "/schedule-options", teacher.token())).body();
        assertThat(options.path("teachers")).hasSize(2);
        assertThat(options.path("rooms")).hasSize(1);
        // The room is busy, but a teacher does not learn which class of a colleague uses it
        JsonNode conflict = expectCode(409, "SCHEDULE_CONFLICT", createSchedule(teacher, mine,
                with(weekly("18:00", "19:30", 2, "MONDAY"), null, room))).body().at("/details/conflicts/0");
        assertThat(conflict.path("kind").asString()).isEqualTo("ROOM");
        assertThat(conflict.path("className").isNull()).isTrue();
        assertThat(expect(201, createSchedule(teacher, mine, weekly("18:00", "19:30", 2, "MONDAY"))).body()
                .at("/schedules/0/teacher/id").asString()).isEqualTo(teacher.membershipId().toString());

        assertThat(lessons(teacher, MONDAY, MONDAY, null)).extracting(s -> s.path("className").asString())
                .containsExactly("Lớp của tôi");
        assertThat(lessons(owner, MONDAY, MONDAY, null)).hasSize(2);
        expect(404, get("/api/sessions?from=%s&to=%s&classId=%s".formatted(MONDAY, MONDAY, theirs), teacher.token()));
        expect(404, createSchedule(teacher, theirs, weekly("08:00", "09:00", 2, "MONDAY")));
        expect(404, get("/api/sessions/" + theirLesson, teacher.token()));
        expect(404, cancel(teacher, theirLesson));
        expect(404, patch("/api/schedules/" + theirSchedule.at("/schedules/0/id").asString(), teacher.token(),
                Map.of("from", MONDAY)));

        // A teacher who does not teach the class, is locked, or an archived room cannot be chosen
        expectCode(409, "TEACHER_NOT_ASSIGNED", createSchedule(owner, mine,
                with(weekly("08:00", "09:00", 2, "MONDAY"), colleague.membershipId(), null)));
        expect(200, patch("/api/teachers/" + colleague.membershipId() + "/status", owner.token(),
                Map.of("status", "LOCKED")));
        expectCode(409, "TEACHER_LOCKED", createSchedule(owner, theirs,
                with(weekly("08:00", "09:00", 2, "MONDAY"), colleague.membershipId(), null)));
        expect(200, patch("/api/rooms/" + room, owner.token(), Map.of("status", "ARCHIVED")));
        expectCode(409, "ROOM_ARCHIVED", createSchedule(owner, mine,
                with(weekly("08:00", "09:00", 2, "MONDAY"), null, room)));
    }

    @Test
    void anotherOrganizationSeesAndChangesNothing() {
        Account a = owner("Đơn vị A");
        Account b = centerOwner("Đơn vị B", superAdmin());
        UUID classB = createClass(b, "Lớp B", 20);
        UUID roomB = createRoom(b, "Phòng B");
        UUID scheduleB = UUID.fromString(expect(201, createSchedule(b, classB,
                with(weekly("18:00", "19:30", 2, "MONDAY"), null, roomB))).body().at("/schedules/0/id").asString());
        UUID lessonB = id(lessons(b, MONDAY, MONDAY, classB).getFirst());

        assertThat(lessons(a, MONDAY, MONDAY.plusDays(13), null)).isEmpty();
        expect(404, get("/api/classes/" + classB + "/schedules", a.token()));
        expect(404, get("/api/classes/" + classB + "/schedule-options", a.token()));
        expect(404, createSchedule(a, classB, weekly("08:00", "09:00", 2, "MONDAY")));
        expect(404, patch("/api/schedules/" + scheduleB, a.token(), Map.of("from", MONDAY)));
        expect(404, get("/api/sessions/" + lessonB, a.token()));
        expect(404, cancel(a, lessonB));
        expect(404, makeup(a, lessonB, slot(MONDAY, "08:00", "09:00")));

        UUID classA = createClass(a, "Lớp A", 20);
        expect(404, createSchedule(a, classA, with(weekly("08:00", "09:00", 2, "MONDAY"), b.membershipId(), null)));
        expectCode(403, "PLAN_UPGRADE_REQUIRED",
                createSchedule(a, classA, with(weekly("08:00", "09:00", 2, "MONDAY"), null, roomB)));
        Account c = centerOwner("Đơn vị C", superAdmin());
        expect(404, createSchedule(c, createClass(c, "Lớp C", 20),
                with(weekly("08:00", "09:00", 2, "MONDAY"), null, roomB)));
        assertThat(get("/api/sessions/" + lessonB, b.token()).body().path("status").asString()).isEqualTo("SCHEDULED");
        expect(401, get("/api/sessions?from=%s&to=%s".formatted(MONDAY, MONDAY), null));
    }

    private Result createSchedule(Account user, UUID classId, Map<String, Object> body) {
        return post("/api/classes/" + classId + "/schedules", user.token(), body);
    }

    private Result move(Account user, UUID lesson, Map<String, Object> slot) {
        return patch("/api/sessions/" + lesson, user.token(), Map.of("slot", slot));
    }

    private Result cancel(Account user, UUID lesson) {
        return patch("/api/sessions/" + lesson, user.token(), Map.of("status", "CANCELLED"));
    }

    private Result makeup(Account user, UUID lesson, Map<String, Object> slot) {
        return post("/api/sessions/" + lesson + "/makeup", user.token(), slot);
    }

    private void assign(Account owner, UUID classId, Account teacher) {
        expect(201, post("/api/classes/" + classId + "/teachers", owner.token(),
                Map.of("teacherId", teacher.membershipId())));
    }

    private UUID createRoom(Account owner, String name) {
        return id(expect(201, post("/api/rooms", owner.token(), Map.of("name", name, "capacity", 20))).body());
    }

    private List<JsonNode> lessons(Account user, LocalDate from, LocalDate to, UUID classId) {
        JsonNode found = expect(200, call(HttpMethod.GET, "/api/sessions?from=%s&to=%s%s".formatted(from, to,
                classId == null ? "" : "&classId=" + classId), user.token(), null)).body();
        return StreamSupport.stream(found.spliterator(), false).toList();
    }

    private List<JsonNode> mondays(Account user, UUID classId) {
        return lessons(user, MONDAY, MONDAY.plusWeeks(6), classId).stream()
                .filter(s -> LocalDate.parse(s.path("date").asString()).getDayOfWeek() == DayOfWeek.MONDAY).toList();
    }

    private int count(String table, UUID classId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE class_id = ?", Integer.class, classId);
    }

    private int audits(Account owner, String action) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit_events WHERE org_id = ? AND action = ?", Integer.class,
                owner.orgId(), action);
    }

    private static UUID id(JsonNode node) {
        return uuid(node.path("id"));
    }

    private static Map<String, Object> weekly(String start, String end, int weeks, String... days) {
        return Map.of("daysOfWeek", List.of(days), "startTime", start, "endTime", end, "from", MONDAY, "to",
                MONDAY.plusWeeks(weeks).minusDays(1));
    }

    private static Map<String, Object> slot(LocalDate date, String start, String end) {
        return Map.of("date", date, "startTime", start, "endTime", end);
    }

    private static Map<String, Object> with(Map<String, Object> body, UUID teacherId, UUID roomId) {
        Map<String, Object> copy = new HashMap<>(body);
        copy.put("teacherId", teacherId);
        copy.put("roomId", roomId);
        return copy;
    }
}
