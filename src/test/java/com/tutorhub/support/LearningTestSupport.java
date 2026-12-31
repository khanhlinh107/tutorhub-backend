package com.tutorhub.support;

import com.tutorhub.common.time.BusinessTime;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/** Homework, files and students with an account, created through the API like people would. */
public abstract class LearningTestSupport extends LessonTestSupport {

    protected static final byte[] PDF = "%PDF-1.7 de bai".getBytes(StandardCharsets.US_ASCII);
    protected static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};

    /** A student profile with its account and its enrollment in one class. */
    protected record Learner(UUID id, UUID enrollmentId, Account account) {
    }

    protected Learner learner(Account owner, UUID classId, String fullName) {
        UUID student = createStudent(owner, fullName);
        UUID enrollment = uuid(expect(201, enroll(owner, classId, student)).body().path("id"));
        String email = newEmail("student");
        expect(204, post("/api/students/" + student + "/invitation", owner.token(), Map.of("email", email)));
        return new Learner(student, enrollment, accept(email));
    }

    /** A parent account with a confirmed link to the student. */
    protected Account parentOf(Account owner, UUID student) {
        String email = newEmail("parent");
        String guardian = expect(201, post("/api/students/" + student + "/guardians", owner.token(),
                Map.of("relationship", "MOTHER", "profile", Map.of("fullName", "Phạm Thị Mẹ", "email", email))))
                .body().path("guardian").path("id").asString();
        expect(204, post("/api/guardians/" + guardian + "/invitation", owner.token(), null));
        return accept(email);
    }

    private Account accept(String email) {
        expect(204, post("/api/auth/invitations/accept", null, Map.of("token", inbox.token(email, 1),
                "fullName", "Người nhận", "password", PASSWORD)));
        return login(email, PASSWORD);
    }

    protected void withdraw(Account owner, UUID classId, Learner student) {
        expect(200, patch("/api/classes/" + classId + "/enrollments/" + student.enrollmentId(), owner.token(),
                Map.of("status", "WITHDRAWN")));
    }

    protected Result uploadFile(Account user, String name, byte[] content) {
        return perform(MockMvcRequestBuilders.multipart("/api/files")
                .file(new MockMultipartFile("file", name, "application/x-anything", content)), user.token());
    }

    protected UUID file(Account user, String name) {
        return uuid(expect(201, uploadFile(user, name, name.endsWith(".png") ? PNG : PDF)).body().path("id"));
    }

    protected MockHttpServletResponse download(Account user, UUID file) {
        try {
            return mvc.perform(MockMvcRequestBuilders.get("/api/files/" + file + "/download")
                    .header("Authorization", "Bearer " + user.token())).andReturn().getResponse();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    protected int downloadStatus(Account user, UUID file) {
        return download(user, file).getStatus();
    }

    protected static LocalDateTime inDays(int days) {
        return LocalDateTime.now(BusinessTime.ZONE).plusDays(days).truncatedTo(ChronoUnit.MINUTES);
    }

    protected static Map<String, Object> homework(String title, LocalDateTime dueAt, boolean allowResubmit,
            UUID... files) {
        return new HashMap<>(Map.of("title", title, "description", "Làm bài 1 đến bài 4.", "dueAt", dueAt,
                "maxScore", 10, "allowResubmit", allowResubmit, "fileIds", Arrays.asList(files)));
    }

    protected Result assign(Account user, UUID classId, String status, Map<String, Object> details) {
        return post("/api/classes/" + classId + "/assignments", user.token(),
                Map.of("status", status, "details", details));
    }

    /** A published assignment due in a week that can be handed in again. */
    protected UUID published(Account user, UUID classId, String title, UUID... files) {
        return uuid(expect(201, assign(user, classId, "PUBLISHED", homework(title, inDays(7), true, files)))
                .body().path("id"));
    }

    /** Moves the deadline into the past, which the API refuses. */
    protected void dueMinutesAgo(UUID assignment, int minutes) {
        jdbc.update("UPDATE assignments SET due_at = ? WHERE id = ?",
                OffsetDateTime.ofInstant(Instant.now().minus(minutes, ChronoUnit.MINUTES), ZoneOffset.UTC), assignment);
    }

    protected Result submit(Learner student, UUID assignment, int previousAttempt, String content, UUID... files) {
        Map<String, Object> body = new HashMap<>(Map.of("previousAttempt", previousAttempt,
                "fileIds", Arrays.asList(files)));
        body.put("content", content);
        return post("/api/assignments/" + assignment + "/submissions", student.account().token(), body);
    }

    protected Result grade(Account user, String submission, int attempt, Object score, String feedback) {
        Map<String, Object> body = new HashMap<>(Map.of("attemptNo", attempt, "score", score));
        body.put("feedback", feedback);
        return patch("/api/submissions/" + submission + "/grade", user.token(), body);
    }

    protected JsonNode assignment(Account user, UUID id) {
        return expect(200, get("/api/assignments/" + id, user.token())).body();
    }

    /** What the student, or somebody who may see the student, gets of one assignment. */
    protected Result ownAssignment(Account user, Learner student, UUID assignment) {
        return get("/api/students/" + student.id() + "/assignments/" + assignment, user.token());
    }

    /** The id of what this student handed in. */
    protected String workOf(Account user, UUID assignment, Learner student) {
        return row(user, assignment, student).path("work").path("id").asString();
    }

    /** The line of a student in the teacher's view of an assignment. */
    protected JsonNode row(Account user, UUID assignment, Learner student) {
        return assignment(user, assignment).path("students").valueStream()
                .filter(s -> student.id().equals(uuid(s.path("studentId")))).findFirst().orElseThrow();
    }

    protected static byte[] docx() {
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.createParagraph().createRun().setText("Bài làm");
            document.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    protected Result delete(String path, Account user) {
        return call(HttpMethod.DELETE, path, user.token(), null);
    }

    protected int count(String table, String where, Object... args) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE " + where, Integer.class, args);
    }
}
