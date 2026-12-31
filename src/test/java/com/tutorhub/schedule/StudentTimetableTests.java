package com.tutorhub.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.support.LearningTestSupport;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Lessons and attendance as a student and the parents see them (FR13, FR14). */
public class StudentTimetableTests extends LearningTestSupport {

    private static final LocalDate TODAY = BusinessTime.today();
    /** A finished month, whatever day the tests run on. */
    private static final YearMonth LAST = YearMonth.from(TODAY).minusMonths(1);

    @Test
    void showsOnlyTheLessonsAStudentBelongsIn() {
        Account owner = owner("Lịch của học sinh");
        UUID math = createClass(owner, "Toán 9A", 10);
        UUID other = createClass(owner, "Văn 7", 10);
        Learner an = learner(owner, math, "Nguyễn Minh An");
        Learner bao = learner(owner, math, "Trần Quốc Bảo");
        for (Learner student : List.of(an, bao)) {
            expect(200, patch("/api/classes/" + math + "/enrollments/" + student.enrollmentId(), owner.token(),
                    Map.of("startDate", LAST.atDay(5))));
        }
        addLesson(owner, math, LAST.atDay(2));
        UUID held = addLesson(owner, math, LAST.atDay(6));
        UUID cancelled = addLesson(owner, math, LAST.atDay(8));
        UUID future = addLesson(owner, math, TODAY.plusDays(3));
        addLesson(owner, other, LAST.atDay(7), "08:00", "09:00");
        attend(owner, held, "ABSENT_EXCUSED", "LATE");
        expect(200, patch("/api/sessions/" + cancelled, owner.token(), Map.of("status", "CANCELLED", "reason", "Mất điện")));
        // Only An missed the held lesson, so only An has to make it up
        UUID makeup = uuid(expect(201, makeup(owner, held, LAST.atDay(10))).body().path("id"));

        JsonNode ofAn = lessons(an.account(), an, LAST.atDay(1), LAST.atEndOfMonth());
        assertThat(ofAn.findValuesAsString("id")).containsExactly(held.toString(), cancelled.toString(), makeup.toString());
        assertThat(ofAn.at("/0/attendance").asString()).isEqualTo("ABSENT_EXCUSED");
        assertThat(ofAn.at("/0/makeups/0").asString()).isEqualTo(LAST.atDay(10).toString());
        assertThat(ofAn.at("/0/startTime").asString()).isEqualTo("18:00");
        assertThat(ofAn.at("/0/teacher").asString()).isEqualTo("Nguyễn Văn Thử");
        assertThat(ofAn.at("/1/status").asString()).isEqualTo("CANCELLED");
        assertThat(ofAn.at("/1/cancelReason").asString()).isEqualTo("Mất điện");
        assertThat(ofAn.at("/2/makeupFor").asString()).isEqualTo(LAST.atDay(6).toString());
        JsonNode ofBao = lessons(bao.account(), bao, LAST.atDay(1), LAST.atEndOfMonth());
        assertThat(ofBao.findValuesAsString("id")).containsExactly(held.toString(), cancelled.toString());
        assertThat(ofBao.at("/0/makeups")).isEmpty();
        assertThat(lessons(parentOf(owner, an.id()), an, TODAY, TODAY.plusDays(7)).findValuesAsString("id"))
                .containsExactly(future.toString());

        assertThat(month(an).path("percent").asInt()).isZero();
        attend(owner, makeup);
        assertThat(month(an).path("percent").asInt()).isEqualTo(100);
        assertThat(month(an).path("total").asInt()).isEqualTo(1);
        assertThat(month(bao).path("late").asInt()).isEqualTo(1);
        assertThat(expect(200, get("/api/students/" + an.id() + "/attendance?month=" + LAST.minusMonths(3),
                an.account().token())).body().path("percent").isNull()).isTrue();

        String path = "/api/students/" + an.id() + "/lessons?from=" + TODAY + "&to=" + TODAY;
        expect(404, get(path, bao.account().token()));
        expect(404, get(path, owner("Đơn vị khác").token()));
        expect(404, get("/api/students/" + an.id() + "/attendance?month=" + LAST, bao.account().token()));
        expect(403, get(path, superAdmin().token()));
        expect(401, get(path, null));
        expectCode(400, "INVALID_DATE_RANGE", get("/api/students/" + an.id() + "/lessons?from=" + TODAY + "&to="
                + TODAY.plusDays(62), an.account().token()));

        withdraw(owner, math, an);
        assertThat(lessons(an.account(), an, TODAY, TODAY.plusDays(7))).isEmpty();
        assertThat(lessons(an.account(), an, LAST.atDay(1), LAST.atEndOfMonth())).hasSize(3);
    }

    private JsonNode lessons(Account user, Learner student, LocalDate from, LocalDate to) {
        return expect(200, get("/api/students/" + student.id() + "/lessons?from=" + from + "&to=" + to,
                user.token())).body();
    }

    private JsonNode month(Learner student) {
        return expect(200, get("/api/students/" + student.id() + "/attendance?month=" + LAST,
                student.account().token())).body();
    }
}
