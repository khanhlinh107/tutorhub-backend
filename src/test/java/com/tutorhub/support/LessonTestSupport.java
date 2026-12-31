package com.tutorhub.support;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** Classes with lessons and attendance, created through the API like a teacher would. */
public abstract class LessonTestSupport extends ApiTestSupport {

    protected UUID enrollFrom(Account owner, UUID classId, String name, LocalDate start) {
        return uuid(expect(201, post("/api/classes/" + classId + "/enrollments", owner.token(),
                Map.of("studentId", createStudent(owner, name), "startDate", start))).body().path("id"));
    }

    protected UUID addLesson(Account owner, UUID classId, LocalDate date) {
        return addLesson(owner, classId, date, "18:00", "19:30");
    }

    protected UUID addLesson(Account owner, UUID classId, LocalDate date, String start, String end) {
        return uuid(expect(201, post("/api/classes/" + classId + "/sessions", owner.token(),
                Map.of("date", date, "startTime", start, "endTime", end))).body().path("id"));
    }

    protected Result makeup(Account owner, UUID lesson, LocalDate date) {
        return post("/api/sessions/" + lesson + "/makeup", owner.token(),
                Map.of("date", date, "startTime", "14:00", "endTime", "15:30"));
    }

    /** The attendance sheet; students are sorted by given name. */
    protected JsonNode sheet(Account user, UUID lesson) {
        return expect(200, get("/api/sessions/" + lesson + "/attendance", user.token())).body();
    }

    protected Result save(Account user, UUID lesson, int version, List<Map<String, Object>> records, String reason) {
        Map<String, Object> body = new HashMap<>(Map.of("version", version, "records", records));
        body.put("reason", reason);
        return call(HttpMethod.PUT, "/api/sessions/" + lesson + "/attendance", user.token(), body);
    }

    protected static List<Map<String, Object>> everyone(JsonNode sheet, String status) {
        return new ArrayList<>(IntStream.range(0, sheet.path("students").size())
                .mapToObj(i -> item(sheet, i, status, null, null)).toList());
    }

    protected static Map<String, Object> item(JsonNode sheet, int index, String status, Integer minutes, String note) {
        Map<String, Object> record = new HashMap<>();
        record.put("enrollmentId", sheet.at("/students/" + index + "/enrollmentId").asString());
        record.put("status", status);
        record.put("lateMinutes", minutes);
        record.put("note", note);
        return record;
    }

    /** Saves attendance for the first time: one status per student in name order, PRESENT for the rest. */
    protected void attend(Account user, UUID lesson, String... statuses) {
        JsonNode sheet = sheet(user, lesson);
        List<Map<String, Object>> records = everyone(sheet, "PRESENT");
        for (int i = 0; i < statuses.length; i++) {
            records.set(i, item(sheet, i, statuses[i], null, null));
        }
        expect(200, save(user, lesson, 0, records, null));
    }
}
