package com.tutorhub.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.common.time.BusinessTime;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/** Prices and issued invoices of finished months, created through the API. */
public abstract class TuitionTestSupport extends LessonTestSupport {

    protected static final LocalDate TODAY = BusinessTime.today();
    /** Finished months, whatever day the tests run on. */
    protected static final YearMonth LAST = YearMonth.from(TODAY).minusMonths(1);
    protected static final YearMonth EARLIER = LAST.minusMonths(1);
    protected static final LocalDate DUE = TODAY.plusDays(7);

    protected UUID classWithFee(Account owner, String name, String type, int price, YearMonth from) {
        UUID classId = createClass(owner, name, 30);
        expect(200, setFee(owner, classId, from, type, price, "DEDUCT"));
        return classId;
    }

    protected Result setFee(Account user, UUID classId, YearMonth from, String type, int price, String rule) {
        return patch("/api/classes/" + classId + "/fee-policy", user.token(), Map.of("from", from.toString(),
                "feeType", type, "unitPrice", price, "excusedAbsenceRule", rule));
    }

    /** Adds a lesson on each day of the month, attended by everybody. */
    protected List<UUID> attendDays(Account owner, UUID classId, YearMonth month, int... days) {
        List<UUID> lessons = new ArrayList<>();
        for (int day : days) {
            UUID lesson = addLesson(owner, classId, month.atDay(day));
            if (!sheet(owner, lesson).path("students").isEmpty()) {
                attend(owner, lesson);
            }
            lessons.add(lesson);
        }
        return lessons;
    }

    protected Result batch(Account user, YearMonth month, boolean publish, int total, UUID... classIds) {
        return post("/api/invoices/batch", user.token(), batchBody(month, publish, total, classIds));
    }

    protected static Map<String, Object> batchBody(YearMonth month, boolean publish, int total, UUID... classIds) {
        return Map.of("month", month.toString(), "classIds", List.of(classIds), "dueDate", DUE, "publish", publish,
                "expectedTotal", total);
    }

    protected void issue(Account owner, YearMonth month, int total, UUID... classIds) {
        assertThat(expect(200, batch(owner, month, true, total, classIds)).body().path("invoices").asInt())
                .isPositive();
    }

    protected Result cancel(Account user, String invoice, String reason) {
        return patch("/api/invoices/" + invoice, user.token(), Map.of("status", "CANCELLED", "reason", reason));
    }

    protected JsonNode invoices(Account owner, YearMonth month) {
        return expect(200, get("/api/invoices?month=" + month, owner.token())).body();
    }

    protected JsonNode detail(Account owner, String id) {
        return expect(200, get("/api/invoices/" + id, owner.token())).body();
    }

    /** An unpaid invoice of last month for one student who had one lesson at this price; returns its id. */
    protected String issuedInvoice(Account owner, String className, String studentName, int price) {
        UUID classId = classWithFee(owner, className, "PER_SESSION", price, LAST);
        enrollFrom(owner, classId, studentName, LAST.atDay(1));
        attend(owner, addLesson(owner, classId, LAST.atDay(nextDay())));
        issue(owner, LAST, price, classId);
        return expect(200, get("/api/invoices?month=" + LAST + "&classId=" + classId, owner.token())).body()
                .at("/items/0/id").asString();
    }

    private int lastDay;

    /** Another day for every class, because the owner teaches all of them at the same hour. */
    private int nextDay() {
        return lastDay = lastDay % 28 + 1;
    }
}
