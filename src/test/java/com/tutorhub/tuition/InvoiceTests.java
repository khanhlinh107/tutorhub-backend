package com.tutorhub.tuition;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.TuitionTestSupport;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** FR09 and FR10: prices, monthly invoices, corrections and debts. The examples are in docs/design/tuition.md. */
public class InvoiceTests extends TuitionTestSupport {

    @Test
    void example1JoiningDuringTheMonth() {
        Account owner = owner("Ví dụ 1");
        UUID classId = classWithFee(owner, "Toán 9A", "MONTHLY", 800_000, LAST);
        enrollFrom(owner, classId, "Lê An", LAST.atDay(14));
        enrollFrom(owner, classId, "Lê Bình", LAST.atDay(1));
        attendDays(owner, classId, LAST, 5, 7, 12, 14, 19, 21, 26, 28);

        JsonNode preview = preview(owner, classId, LAST);
        assertThat(preview.at("/summary/lessons").asInt()).isEqualTo(8);
        assertThat(preview.at("/students/0/chargedCount").asInt()).isEqualTo(5);
        assertThat(totals(preview)).containsExactly(500_000, 800_000);
        issue(owner, LAST, 1_300_000, classId);
        assertThat(totals(invoices(owner, LAST))).containsExactly(500_000, 800_000);
    }

    @Test
    void example2AbsencesWithAndWithoutPermission() {
        Account owner = owner("Ví dụ 2");
        UUID classId = classWithFee(owner, "Anh 8", "MONTHLY", 1_000_000, LAST);
        enrollFrom(owner, classId, "Lê Bình", LAST.atDay(1));
        attendDays(owner, classId, LAST, 2, 5, 7, 9, 14, 16, 21, 23, 26, 28, 27);
        attend(owner, addLesson(owner, classId, LAST.atDay(12)), "ABSENT_EXCUSED");
        attend(owner, addLesson(owner, classId, LAST.atDay(19)), "ABSENT_UNEXCUSED");

        JsonNode preview = preview(owner, classId, LAST);
        assertThat(preview.at("/summary/lessons").asInt()).isEqualTo(13);
        assertThat(preview.at("/students/0/chargedCount").asInt()).isEqualTo(12);
        assertThat(totals(preview)).containsExactly(923_000);

        // The class may also charge for absences with permission
        expect(200, setFee(owner, classId, LAST, "MONTHLY", 1_000_000, "CHARGE"));
        assertThat(totals(preview(owner, classId, LAST))).containsExactly(1_000_000);
    }

    @Test
    void example3AMakeupLessonIsNotChargedTwice() {
        Account owner = owner("Ví dụ 3");
        UUID classId = classWithFee(owner, "Văn 7", "PER_SESSION", 120_000, LAST);
        enrollFrom(owner, classId, "Lê Chi", LAST.atDay(1));
        attendDays(owner, classId, LAST, 4, 6, 13, 18, 20, 25, 27);
        UUID missed = addLesson(owner, classId, LAST.atDay(11));
        attend(owner, missed, "ABSENT_EXCUSED");
        assertThat(totals(preview(owner, classId, LAST))).containsExactly(840_000);

        attend(owner, uuid(expect(201, makeup(owner, missed, LAST.atDay(16))).body().path("id")), "LATE");
        JsonNode preview = preview(owner, classId, LAST);
        assertThat(preview.at("/summary/lessons").asInt()).isEqualTo(8);
        assertThat(totals(preview)).containsExactly(960_000);
        JsonNode lesson = preview.at("/students/0/lessons/2");
        assertThat(lesson.path("date").asString()).isEqualTo(LAST.atDay(11).toString());
        assertThat(lesson.path("outcome").asString()).isEqualTo("ABSENT_EXCUSED");
        assertThat(lesson.path("madeUpOn").asString()).isEqualTo(LAST.atDay(16).toString());
        assertThat(lesson.path("charged").asBoolean()).isTrue();
    }

    @Test
    void example4ACancelledLessonAndADiscount() {
        Account owner = owner("Ví dụ 4");
        UUID classId = classWithFee(owner, "Văn 7", "PER_SESSION", 120_000, LAST);
        UUID dung = enrollFrom(owner, classId, "Lê Dũng", LAST.atDay(1));
        attendDays(owner, classId, LAST, 4, 6, 11, 13, 18, 27);
        attend(owner, addLesson(owner, classId, LAST.atDay(25)), "ABSENT_UNEXCUSED");
        UUID cancelled = addLesson(owner, classId, LAST.atDay(20));
        expect(200, patch("/api/sessions/" + cancelled, owner.token(), Map.of("status", "CANCELLED")));
        expect(200, discount(owner, classId, dung, "PERCENT", 10));

        JsonNode student = preview(owner, classId, LAST).at("/students/0");
        assertThat(student.path("chargedCount").asInt()).isEqualTo(7);
        assertThat(student.path("tuition").asInt()).isEqualTo(840_000);
        assertThat(student.path("discountAmount").asInt()).isEqualTo(84_000);
        assertThat(student.path("total").asInt()).isEqualTo(756_000);

        // Invoices keep the discount they were issued with
        issue(owner, LAST, 756_000, classId);
        expect(200, discount(owner, classId, dung, "NONE", null));
        JsonNode detail = detail(owner, invoices(owner, LAST).at("/items/0/id").asString());
        assertThat(detail.at("/discount/type").asString()).isEqualTo("PERCENT");
        assertThat(detail.at("/discount/value").asInt()).isEqualTo(10);
        assertThat(detail.path("total").asInt()).isEqualTo(756_000);
        assertThat(detail.path("lessons")).hasSize(8);
    }

    @Test
    void example5MadeUpInTheNextMonthAfterThePriceWentUp() {
        Account owner = owner("Ví dụ 5");
        UUID classId = classWithFee(owner, "Lý 9", "MONTHLY", 900_000, EARLIER);
        enrollFrom(owner, classId, "Lê Em", EARLIER.atDay(1));
        attendDays(owner, classId, EARLIER, 2, 4, 9, 11, 16, 18, 23, 25);
        UUID missed = addLesson(owner, classId, EARLIER.atDay(28));
        attend(owner, missed, "ABSENT_EXCUSED");
        issue(owner, EARLIER, 800_000, classId);
        String first = invoices(owner, EARLIER).at("/items/0/id").asString();

        expect(200, setFee(owner, classId, LAST, "MONTHLY", 990_000, "DEDUCT"));
        attendDays(owner, classId, LAST, 1, 6, 8, 13, 15, 20, 22, 27, 28);
        assertThat(totals(preview(owner, classId, LAST))).containsExactly(990_000);
        attend(owner, uuid(expect(201, makeup(owner, missed, LAST.atDay(3))).body().path("id")));

        JsonNode student = preview(owner, classId, LAST).at("/students/0");
        assertThat(student.path("tuition").asInt()).isEqualTo(990_000);
        assertThat(student.at("/adjustments/0/amount").asInt()).isEqualTo(100_000);
        assertThat(student.at("/adjustments/0/month").asString()).isEqualTo(EARLIER.toString());
        assertThat(student.path("total").asInt()).isEqualTo(1_090_000);
        issue(owner, LAST, 1_090_000, classId);

        JsonNode old = detail(owner, first);
        assertThat(old.path("total").asInt()).isEqualTo(800_000);
        assertThat(old.at("/fee/unitPrice").asInt()).isEqualTo(900_000);
        assertThat(old.at("/adjustedLater/0/amount").asInt()).isEqualTo(100_000);
        String second = old.at("/adjustedLater/0/invoiceId").asString();
        JsonNode current = detail(owner, second);
        assertThat(current.path("total").asInt()).isEqualTo(1_090_000);
        assertThat(current.at("/adjustments/0/invoiceId").asString()).isEqualTo(first);

        // The corrected month can only be cancelled after the invoice that corrects it
        expectCode(409, "INVOICE_ADJUSTED_LATER", cancel(owner, first, "Tính nhầm"));
        expect(200, cancel(owner, second, "Tính nhầm"));
        assertThat(totals(preview(owner, classId, LAST))).containsExactly(1_090_000);
        expect(200, cancel(owner, first, "Tính nhầm"));
        assertThat(totals(preview(owner, classId, EARLIER))).containsExactly(900_000);
    }

    @Test
    void aNewPriceNeverChangesIssuedInvoices() {
        Account owner = owner("Đổi đơn giá");
        YearMonth before = EARLIER.minusMonths(1);
        UUID classId = classWithFee(owner, "Toán", "PER_SESSION", 100_000, before);
        enrollFrom(owner, classId, "Lê An", EARLIER.atDay(1));
        attendDays(owner, classId, EARLIER, 3, 10);
        attendDays(owner, classId, LAST, 3, 10);
        issue(owner, EARLIER, 200_000, classId);

        expectCode(409, "PERIOD_ALREADY_ISSUED", setFee(owner, classId, EARLIER, "PER_SESSION", 150_000, "DEDUCT"));
        // Replacing the price of the month before would reach the issued month as well
        expectCode(409, "PERIOD_ALREADY_ISSUED", setFee(owner, classId, before, "PER_SESSION", 150_000, "DEDUCT"));
        JsonNode fees = expect(200, setFee(owner, classId, LAST, "PER_SESSION", 150_000, "DEDUCT")).body();
        assertThat(fees.path("openFrom").asString()).isEqualTo(LAST.toString());
        assertThat(fees.at("/current/unitPrice").asInt()).isEqualTo(150_000);
        assertThat(fees.path("policies")).hasSize(2);

        JsonNode invoice = detail(owner, invoices(owner, EARLIER).at("/items/0/id").asString());
        assertThat(invoice.at("/fee/unitPrice").asInt()).isEqualTo(100_000);
        assertThat(invoice.path("total").asInt()).isEqualTo(200_000);
        JsonNode next = preview(owner, classId, LAST).at("/students/0");
        assertThat(next.path("total").asInt()).isEqualTo(300_000);
        assertThat(next.path("adjustments")).isEmpty();
    }

    @Test
    void manyClassesAreIssuedInOneRequestAndNeverTwice() throws Exception {
        Account owner = owner("Phát hành hàng loạt");
        UUID math = classWithFee(owner, "Toán", "PER_SESSION", 100_000, LAST);
        UUID english = classWithFee(owner, "Anh", "PER_SESSION", 50_000, LAST);
        for (int i = 0; i < 6; i++) {
            enrollFrom(owner, math, "Học Sinh " + (char) ('A' + i), LAST.atDay(1));
            enrollFrom(owner, english, "Học Viên " + (char) ('A' + i), LAST.atDay(1));
        }
        attendDays(owner, math, LAST, 3, 10);
        attendDays(owner, english, LAST, 4, 11);

        List<Result> results = together(4, i -> batch(owner, LAST, true, 1_800_000, math, english));
        assertThat(results).allSatisfy(r -> assertThat(r.status()).isEqualTo(200));
        assertThat(results).extracting(r -> r.body().path("invoices").asInt()).containsExactlyInAnyOrder(12, 0, 0, 0);

        JsonNode list = invoices(owner, LAST);
        String prefix = "HP%02d%02d".formatted(LAST.getMonthValue(), LAST.getYear() % 100);
        assertThat(texts(list, "code")).isEqualTo(IntStream.rangeClosed(1, 12)
                .mapToObj(i -> prefix + "%04d".formatted(i)).toList());
        assertThat(texts(list, "studentName").subList(0, 2)).containsExactly("Học Viên A", "Học Viên B");
        assertThat(list.at("/summary/issued").asInt()).isEqualTo(12);
        assertThat(list.at("/summary/issuedAmount").asInt()).isEqualTo(1_800_000);
        assertThat(list.at("/summary/remainingAmount").asInt()).isEqualTo(1_800_000);
        assertThat(audits(owner, "INVOICES_ISSUED")).isEqualTo(2);

        // Somebody who was added to the month later still gets an invoice, and only they do
        enrollFrom(owner, math, "Học Sinh Z", LAST.atDay(5));
        assertThat(state(owner, math)).isEqualTo("ATTENDANCE_MISSING");
        UUID lesson = lessonOn(owner, math, LAST.atDay(10));
        expect(200, save(owner, lesson, 1, List.of(item(sheet(owner, lesson), 6, "PRESENT", null, null)),
                "Vào lớp từ ngày 5"));
        issue(owner, LAST, 100_000, math, english);
        assertThat(invoices(owner, LAST).at("/summary/issued").asInt()).isEqualTo(13);
    }

    @Test
    void aBatchNeedsPricesAttendanceAndTheTotalThatWasChecked() {
        Account owner = owner("Chưa sẵn sàng");
        UUID classId = createClass(owner, "Toán", 10);
        enrollFrom(owner, classId, "Lê An", LAST.atDay(1));
        enrollFrom(owner, classId, "Lê Bình", LAST.atDay(1));
        assertThat(state(owner, classId)).isEqualTo("NOTHING_TO_ISSUE"); // no lesson in the month
        attendDays(owner, classId, LAST, 3);
        assertThat(state(owner, classId)).isEqualTo("NO_FEE");
        assertThat(expectCode(409, "BATCH_NOT_READY", batch(owner, LAST, true, 0, classId)).body()
                .at("/details/0/state").asString()).isEqualTo("NO_FEE");

        expect(200, setFee(owner, classId, LAST, "PER_SESSION", 100_000, "DEDUCT"));
        assertThat(state(owner, classId)).isEqualTo("READY");
        UUID open = addLesson(owner, classId, LAST.atDay(10));
        JsonNode summary = preview(owner, classId, LAST).path("summary");
        assertThat(summary.path("state").asString()).isEqualTo("ATTENDANCE_MISSING");
        assertThat(summary.path("total").isNull()).isTrue();
        assertThat(summary.at("/missing/0/sessionId").asString()).isEqualTo(open.toString());
        assertThat(summary.at("/missing/0/students").asInt()).isEqualTo(2);
        expectCode(409, "BATCH_NOT_READY", batch(owner, LAST, true, 400_000, classId));

        attend(owner, open, "ABSENT_EXCUSED");
        expectCode(409, "INVOICES_CHANGED", batch(owner, LAST, true, 400_000, classId));
        assertThat(invoices(owner, LAST).path("items")).isEmpty();
        issue(owner, LAST, 300_000, classId);

        YearMonth thisMonth = YearMonth.from(TODAY);
        if (TODAY.isBefore(thisMonth.atEndOfMonth().plusDays(1))) {
            expectCode(409, "PERIOD_NOT_FINISHED", batch(owner, thisMonth, true, 0, classId));
            expectCode(409, "PERIOD_NOT_FINISHED", get("/api/invoices/preview?month=" + thisMonth, owner.token()));
        }
        Map<String, Object> late = new HashMap<>(batchBody(LAST, true, 0, classId));
        late.put("dueDate", TODAY.minusDays(1));
        expectCode(400, "INVALID_DUE_DATE", post("/api/invoices/batch", owner.token(), late));
        expectCode(400, "VALIDATION_ERROR", batch(owner, LAST, true, 0));
        expect(404, batch(owner, LAST, true, 0, UUID.randomUUID()));
    }

    @Test
    void draftsAreNotOwedAndAreCalculatedAgain() {
        Account owner = owner("Bản nháp");
        UUID classId = classWithFee(owner, "Toán", "PER_SESSION", 100_000, LAST);
        enrollFrom(owner, classId, "Lê An", LAST.atDay(1));
        attendDays(owner, classId, LAST, 3, 10);
        expect(200, batch(owner, LAST, false, 200_000, classId));
        JsonNode list = invoices(owner, LAST);
        assertThat(texts(list, "state")).containsExactly("DRAFT");
        assertThat(list.at("/summary/issued").asInt()).isZero();
        assertThat(list.at("/summary/remainingAmount").asInt()).isZero();
        assertThat(preview(owner, classId, LAST).at("/summary/drafts").asInt()).isEqualTo(1);
        String draft = list.at("/items/0/id").asString();
        expectCode(409, "INVOICE_NOT_ISSUED", cancel(owner, draft, "Bỏ"));

        // A draft does not lock the month
        expect(200, setFee(owner, classId, LAST, "PER_SESSION", 120_000, "DEDUCT"));
        attendDays(owner, classId, LAST, 17);
        issue(owner, LAST, 360_000, classId);
        assertThat(totals(invoices(owner, LAST))).containsExactly(360_000);
        expect(404, get("/api/invoices/" + draft, owner.token()));
    }

    @Test
    void issuedMonthsKeepTheirLessonsUntilTheInvoicesAreCancelled() {
        Account owner = owner("Tháng đã chốt");
        UUID classId = classWithFee(owner, "Toán", "MONTHLY", 800_000, LAST);
        enrollFrom(owner, classId, "Lê An", LAST.atDay(1));
        attendDays(owner, classId, LAST, 3, 10);
        issue(owner, LAST, 800_000, classId);
        Map<String, Object> slot = Map.of("date", LAST.atDay(20), "startTime", "18:00", "endTime", "19:30");
        String sessions = "/api/classes/" + classId + "/sessions";
        expectCode(409, "PERIOD_ALREADY_ISSUED", post(sessions, owner.token(), slot));
        Map<String, Object> weekly = Map.of("daysOfWeek", List.of("MONDAY"), "startTime", "18:00", "endTime", "19:30",
                "from", LAST.atDay(1), "to", TODAY.plusDays(14));
        expectCode(409, "PERIOD_ALREADY_ISSUED",
                post("/api/classes/" + classId + "/schedules", owner.token(), weekly));
        expect(201, post(sessions, owner.token(), Map.of("date", TODAY, "startTime", "18:00", "endTime", "19:30")));

        String id = invoices(owner, LAST).at("/items/0/id").asString();
        expectCode(400, "REASON_REQUIRED", cancel(owner, id, " "));
        JsonNode cancelled = expect(200, cancel(owner, id, "Quên một buổi")).body();
        assertThat(cancelled.path("state").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("cancelReason").asString()).isEqualTo("Quên một buổi");
        assertThat(cancelled.path("cancelledBy").asString()).isEqualTo("Nguyễn Văn Thử");
        assertThat(cancelled.path("remaining").asInt()).isZero();
        expectCode(409, "INVOICE_NOT_ISSUED", cancel(owner, id, "Hai lần"));

        expect(201, post(sessions, owner.token(), slot));
        attend(owner, lessonOn(owner, classId, LAST.atDay(20)), "ABSENT_EXCUSED");
        issue(owner, LAST, 533_000, classId);
        assertThat(texts(invoices(owner, LAST), "state")).containsExactly("CANCELLED", "UNPAID");
        assertThat(invoices(owner, LAST).at("/counts/CANCELLED").asInt()).isEqualTo(1);
    }

    @Test
    void whatIsGivenBackNeverMakesAnInvoiceNegative() {
        Account owner = owner("Trừ dần");
        YearMonth first = EARLIER.minusMonths(1);
        UUID classId = classWithFee(owner, "Toán", "PER_SESSION", 100_000, first);
        enrollFrom(owner, classId, "Lê An", first.atDay(1));
        List<UUID> lessons = attendDays(owner, classId, first, 3, 10, 17);
        issue(owner, first, 300_000, classId);
        for (UUID lesson : lessons) {
            expect(200, save(owner, lesson, 1, List.of(item(sheet(owner, lesson), 0, "ABSENT_EXCUSED", null, null)),
                    "Có đơn xin phép"));
        }
        attendDays(owner, classId, EARLIER, 5);
        JsonNode second = preview(owner, classId, EARLIER).at("/students/0");
        assertThat(second.at("/adjustments/0/amount").asInt()).isEqualTo(-100_000);
        assertThat(second.path("total").asInt()).isZero();
        issue(owner, EARLIER, 0, classId);
        JsonNode free = invoices(owner, EARLIER).at("/items/0");
        assertThat(free.path("state").asString()).isEqualTo("PAID"); // nothing to pay
        assertThat(free.path("remaining").asInt()).isZero();

        attendDays(owner, classId, LAST, 5, 12, 19);
        JsonNode third = preview(owner, classId, LAST).at("/students/0");
        assertThat(third.at("/adjustments/0/amount").asInt()).isEqualTo(-200_000);
        assertThat(third.path("total").asInt()).isEqualTo(100_000);
    }

    @Test
    void aStudentWhoLeftStillPaysForTheirLastLessons() {
        Account owner = owner("Rút giữa tháng");
        UUID classId = classWithFee(owner, "Toán", "PER_SESSION", 100_000, LAST);
        UUID an = enrollFrom(owner, classId, "Lê An", LAST.atDay(1));
        enrollFrom(owner, classId, "Lê Bình", LAST.atDay(1));
        attendDays(owner, classId, LAST, 3, 10);
        expect(200, patch("/api/classes/" + classId + "/enrollments/" + an, owner.token(),
                Map.of("status", "WITHDRAWN", "endDate", LAST.atDay(12))));
        attendDays(owner, classId, LAST, 17, 24);
        assertThat(totals(preview(owner, classId, LAST))).containsExactly(200_000, 400_000);
        // Even a closed class can be invoiced
        expect(200, patch("/api/classes/" + classId, owner.token(), Map.of("status", "CLOSED")));
        issue(owner, LAST, 600_000, classId);
        assertThat(state(owner, classId)).isEqualTo("NOTHING_TO_ISSUE");
    }

    @Test
    void debtsAreFoundAcrossMonths() {
        Account owner = owner("Công nợ");
        UUID math = classWithFee(owner, "Toán", "PER_SESSION", 100_000, EARLIER);
        UUID english = classWithFee(owner, "Anh", "PER_SESSION", 50_000, EARLIER);
        for (UUID classId : List.of(math, english)) {
            enrollFrom(owner, classId, "Trần Đức", EARLIER.atDay(1));
            enrollFrom(owner, classId, "Lê An", EARLIER.atDay(1));
        }
        for (YearMonth month : List.of(EARLIER, LAST)) {
            attendDays(owner, math, month, 3);
            attend(owner, addLesson(owner, english, month.atDay(3), "08:00", "09:00"));
            issue(owner, month, 300_000, math, english);
        }
        jdbc.update("UPDATE invoices SET due_date = ? WHERE org_id = ? AND period_start = ?", TODAY.minusDays(1),
                owner.orgId(), EARLIER.atDay(1));

        JsonNode last = invoices(owner, LAST);
        assertThat(last.at("/summary/owing").asInt()).isEqualTo(4);
        assertThat(last.at("/summary/earlierOverdue").asInt()).isEqualTo(4);
        assertThat(last.at("/summary/earlierOverdueAmount").asInt()).isEqualTo(300_000);
        assertThat(last.at("/items/0/overdue").asBoolean()).isFalse();
        JsonNode all = expect(200, get("/api/invoices?size=3", owner.token())).body();
        assertThat(all.path("total").asInt()).isEqualTo(8);
        assertThat(all.path("items")).hasSize(3).allSatisfy(i -> assertThat(i.path("overdue").asBoolean()).isTrue());
        assertThat(all.at("/summary/remainingAmount").asInt()).isEqualTo(600_000);

        JsonNode found = expect(200, get("/api/invoices?month=" + LAST + "&classId=" + math + "&q=duc",
                owner.token())).body();
        assertThat(texts(found, "studentName")).containsExactly("Trần Đức");
        assertThat(found.at("/summary/issuedAmount").asInt()).isEqualTo(200_000); // the class, not the search text
        assertThat(found.at("/counts/UNPAID").asInt()).isEqualTo(1);
        assertThat(get("/api/invoices?month=" + LAST + "&state=PAID", owner.token()).body().path("items")).isEmpty();

        String student = found.at("/items/0/studentId").asString();
        JsonNode history = expect(200, get("/api/students/" + student + "/invoices", owner.token())).body();
        assertThat(history).extracting(i -> i.path("month").asString())
                .containsExactly(LAST.toString(), EARLIER.toString());
        expect(404, get("/api/students/" + student + "/invoices", owner("Đơn vị khác").token()));

        // A new due date is the only thing that can change
        String id = found.at("/items/0/id").asString();
        assertThat(expect(200, patch("/api/invoices/" + id, owner.token(), Map.of("dueDate", TODAY.plusDays(30))))
                .body().path("dueDate").asString()).isEqualTo(TODAY.plusDays(30).toString());
        expectCode(400, "INVALID_DUE_DATE",
                patch("/api/invoices/" + id, owner.token(), Map.of("dueDate", TODAY.minusDays(1))));
        expectCode(400, "INVALID_INVOICE_CHANGE", patch("/api/invoices/" + id, owner.token(), Map.of()));
        expectCode(400, "INVALID_INVOICE_CHANGE",
                patch("/api/invoices/" + id, owner.token(), Map.of("status", "ISSUED")));
    }

    @Test
    void onlyTheOwnerSeesMoney() {
        Account owner = centerOwner("Trung tâm học phí", superAdmin());
        Account teacher = teacherOf(owner);
        UUID classId = classWithFee(owner, "Lý 9", "PER_SESSION", 100_000, LAST);
        expect(201, post("/api/classes/" + classId + "/teachers", owner.token(),
                Map.of("teacherId", teacher.membershipId())));
        UUID enrollment = enrollFrom(owner, classId, "Lê An", LAST.atDay(1));
        attendDays(owner, classId, LAST, 3);
        expect(200, discount(owner, classId, enrollment, "AMOUNT", 20_000));
        issue(owner, LAST, 80_000, classId);
        String id = invoices(owner, LAST).at("/items/0/id").asString();

        List<String> paths = List.of("/api/invoices?month=" + LAST, "/api/invoices/preview?month=" + LAST,
                "/api/invoices/preview/" + classId + "?month=" + LAST, "/api/invoices/" + id, "/api/fee-policies",
                "/api/classes/" + classId + "/fee-policy");
        for (String path : paths) {
            expect(200, get(path, owner.token()));
            expect(403, get(path, teacher.token()));
            expect(403, get(path, superAdmin().token()));
            expect(401, get(path, null));
        }
        expect(403, batch(teacher, LAST, true, 0, classId));
        expect(403, cancel(teacher, id, "Không được"));
        expect(403, setFee(teacher, classId, LAST, "PER_SESSION", 1_000, "DEDUCT"));
        String enrollments = "/api/classes/" + classId + "/enrollments";
        assertThat(get(enrollments, owner.token()).body().at("/0/discount/value").asInt()).isEqualTo(20_000);
        assertThat(get(enrollments, teacher.token()).body().at("/0/discount").isNull()).isTrue();

        Account other = owner("Đơn vị khác");
        expect(404, get("/api/invoices/" + id, other.token()));
        expect(404, get("/api/invoices/preview/" + classId + "?month=" + LAST, other.token()));
        expect(404, get("/api/classes/" + classId + "/fee-policy", other.token()));
        expect(404, cancel(other, id, "Của người khác"));
        expect(404, setFee(other, classId, LAST, "PER_SESSION", 1_000, "DEDUCT"));
        expect(404, batch(other, LAST, true, 0, classId));
        assertThat(invoices(other, LAST).path("items")).isEmpty();
        assertThat(get("/api/fee-policies", other.token()).body()).isEmpty();
    }

    @Test
    void invalidPricesAndDiscountsAreRejected() {
        Account owner = owner("Giá sai");
        UUID classId = createClass(owner, "Toán", 10);
        UUID enrollment = enrollFrom(owner, classId, "Lê An", LAST.atDay(1));
        for (Object price : List.of(0, -1_000, 1_500, 500, 200_000_000, 1000.5)) {
            expectCode(400, "VALIDATION_ERROR", patch("/api/classes/" + classId + "/fee-policy", owner.token(),
                    Map.of("from", LAST.toString(), "feeType", "MONTHLY", "unitPrice", price, "excusedAbsenceRule",
                            "DEDUCT")));
        }
        expectCode(400, "INVALID_FEE_START",
                setFee(owner, classId, YearMonth.from(TODAY).minusMonths(13), "MONTHLY", 800_000, "DEDUCT"));
        expectCode(400, "INVALID_DISCOUNT", discount(owner, classId, enrollment, "PERCENT", 101));
        expectCode(400, "INVALID_DISCOUNT", discount(owner, classId, enrollment, "PERCENT", 0));
        expectCode(400, "INVALID_DISCOUNT", discount(owner, classId, enrollment, "PERCENT", null));
        expectCode(400, "INVALID_DISCOUNT", discount(owner, classId, enrollment, "AMOUNT", 1_500));
        expectCode(400, "INVALID_DISCOUNT", discount(owner, classId, enrollment, "NONE", 10));
        expect(200, discount(owner, classId, enrollment, "PERCENT", 100));
        expect(200, setFee(owner, classId, LAST.plusMonths(2), "MONTHLY", 800_000, "DEDUCT"));
        // A price that starts later is not the current one
        JsonNode fees = get("/api/classes/" + classId + "/fee-policy", owner.token()).body();
        assertThat(fees.path("current").isNull()).isTrue();
        assertThat(fees.path("policies")).hasSize(1);
        assertThat(get("/api/fee-policies", owner.token()).body()).isEmpty();
    }

    private Result discount(Account owner, UUID classId, UUID enrollment, String type, Integer value) {
        Map<String, Object> discount = new HashMap<>(Map.of("type", type));
        discount.put("value", value);
        return patch("/api/classes/" + classId + "/enrollments/" + enrollment, owner.token(),
                Map.of("discount", discount));
    }

    private UUID lessonOn(Account owner, UUID classId, LocalDate date) {
        return uuid(expect(200, get("/api/sessions?from=" + date + "&to=" + date + "&classId=" + classId,
                owner.token())).body().at("/0/id"));
    }

    private JsonNode preview(Account owner, UUID classId, YearMonth month) {
        return expect(200, get("/api/invoices/preview/" + classId + "?month=" + month, owner.token())).body();
    }

    /** The state of the class for last month, as the batch screen shows it. */
    private String state(Account owner, UUID classId) {
        JsonNode classes = expect(200, get("/api/invoices/preview?month=" + LAST, owner.token())).body()
                .path("classes");
        return StreamSupport.stream(classes.spliterator(), false)
                .filter(c -> c.path("classId").asString().equals(classId.toString())).findFirst()
                .map(c -> c.path("state").asString()).orElseThrow();
    }

    private int audits(Account owner, String action) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit_events WHERE org_id = ? AND action = ?",
                Integer.class, owner.orgId(), action);
    }

    /** Totals of the students of a preview, or of the invoices of a list. */
    private static List<Integer> totals(JsonNode body) {
        return StreamSupport.stream(body.path(body.has("students") ? "students" : "items").spliterator(), false)
                .map(s -> s.path("total").asInt()).toList();
    }

    private static List<String> texts(JsonNode list, String field) {
        return StreamSupport.stream(list.path("items").spliterator(), false).map(i -> i.path(field).asString())
                .toList();
    }
}
