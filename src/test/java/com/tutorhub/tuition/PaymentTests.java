package com.tutorhub.tuition;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.support.TuitionTestSupport;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** FR11: paying in parts, receipts, mistakes and the VietQR code. */
public class PaymentTests extends TuitionTestSupport {

    @Test
    void anInvoiceIsPaidInParts() {
        Account owner = owner("Đóng nhiều lần");
        String invoice = issuedInvoice(owner, "Toán 9A", "Trần Quốc Bảo", 800_000);
        JsonNode first = expect(201, pay(owner, invoice, "CASH", 400_000, 800_000)).body();
        assertThat(first.path("receiptNo").asString()).isEqualTo("BL0001");
        assertThat(first.path("organizationName").asString()).isEqualTo("Đóng nhiều lần");
        assertThat(first.path("studentName").asString()).isEqualTo("Trần Quốc Bảo");
        assertThat(first.path("className").asString()).isEqualTo("Toán 9A");
        assertThat(first.path("month").asString()).isEqualTo(LAST.toString());
        assertThat(first.path("remainingAfter").asInt()).isEqualTo(400_000);
        assertThat(first.path("recordedBy").asString()).isEqualTo("Nguyễn Văn Thử");
        assertOwed(owner, invoice, "PARTIAL", 400_000);

        expectCode(400, "PAYMENT_TOO_HIGH", pay(owner, invoice, "CASH", 400_001, 400_000));
        JsonNode second = expect(201, pay(owner, invoice, "TRANSFER", 400_000, 400_000)).body();
        assertThat(second.path("receiptNo").asString()).isEqualTo("BL0002");
        assertThat(second.path("remainingAfter").asInt()).isZero();
        assertOwed(owner, invoice, "PAID", 0);
        expectCode(400, "PAYMENT_TOO_HIGH", pay(owner, invoice, "CASH", 1, 0));

        // A receipt can be opened again at any time and never changes
        assertThat(expect(200, get("/api/payments/" + first.path("id").asString() + "/receipt", owner.token())).body())
                .isEqualTo(first);
        assertThat(detail(owner, invoice).path("payments")).extracting(p -> p.path("receiptNo").asString())
                .containsExactly("BL0001", "BL0002");
        JsonNode summary = invoices(owner, LAST).path("summary");
        assertThat(summary.path("paidAmount").asInt()).isEqualTo(800_000);
        assertThat(summary.path("remainingAmount").asInt()).isZero();
        assertThat(summary.path("owing").asInt()).isZero();
        assertThat(get("/api/invoices", owner.token()).body().path("items")).isEmpty();
    }

    /** IOC 946 acceptance, for a random history of payments and mistakes. */
    @Test
    void whatIsOwedIsAlwaysTheTotalMinusTheConfirmedPayments() {
        Account owner = owner("Số còn nợ");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 1_000_000);
        Random random = new Random(946);
        List<String> confirmed = new ArrayList<>();
        for (int step = 0; step < 40; step++) {
            int remaining = detail(owner, invoice).path("remaining").asInt();
            if (remaining > 0 && (confirmed.isEmpty() || random.nextInt(3) > 0)) {
                int amount = 1 + random.nextInt(remaining);
                confirmed.add(expect(201, pay(owner, invoice, random.nextBoolean() ? "CASH" : "TRANSFER", amount,
                        remaining)).body().path("id").asString());
            } else {
                expect(200, cancelPayment(owner, confirmed.remove(random.nextInt(confirmed.size())), "Ghi nhầm"));
            }
            int paid = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(amount), 0) FROM payments WHERE org_id = ? AND status = 'CONFIRMED'""",
                    BigDecimal.class, owner.orgId()).intValueExact();
            assertOwed(owner, invoice, paid == 0 ? "UNPAID" : paid == 1_000_000 ? "PAID" : "PARTIAL", 1_000_000 - paid);
            assertThat(invoices(owner, LAST).at("/summary/remainingAmount").asInt()).isEqualTo(1_000_000 - paid);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payments WHERE org_id = ?", Integer.class, owner.orgId()))
                .as("nothing is deleted").isGreaterThan(confirmed.size());
    }

    @Test
    void theSameMoneyIsNotRecordedTwice() throws Exception {
        Account owner = owner("Bấm hai lần");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        List<Result> results = together(4, i -> pay(owner, invoice, "CASH", 200_000, 500_000));
        assertThat(results).extracting(Result::status).containsExactlyInAnyOrder(201, 409, 409, 409);
        assertThat(results).filteredOn(r -> r.status() == 409)
                .allSatisfy(r -> assertThat(r.code()).isEqualTo("REMAINING_CHANGED"));
        assertOwed(owner, invoice, "PARTIAL", 300_000);

        // Different invoices at the same moment get different receipt numbers
        String other = issuedInvoice(owner, "Văn", "Lê An", 100_000);
        List<Result> both = together(2, i -> i == 0 ? pay(owner, invoice, "CASH", 300_000, 300_000)
                : pay(owner, other, "CASH", 100_000, 100_000));
        assertThat(both).allSatisfy(r -> assertThat(r.status()).isEqualTo(201))
                .extracting(r -> r.body().path("receiptNo").asString()).containsExactlyInAnyOrder("BL0002", "BL0003");
    }

    @Test
    void mistakesAreCancelledWithAReason() {
        Account owner = owner("Ghi nhầm");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        String payment = expect(201, pay(owner, invoice, "CASH", 500_000, 500_000)).body().path("id").asString();
        expectCode(409, "INVOICE_HAS_PAYMENTS", cancel(owner, invoice, "Nhầm lớp"));
        expectCode(400, "VALIDATION_ERROR", cancelPayment(owner, payment, " "));
        expectCode(400, "INVALID_PAYMENT_CHANGE", patch("/api/payments/" + payment, owner.token(),
                Map.of("status", "CONFIRMED", "reason", "Không đổi được")));

        JsonNode cancelled = expect(200, cancelPayment(owner, payment, "Ghi nhầm em khác")).body();
        assertThat(cancelled.path("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("cancelReason").asString()).isEqualTo("Ghi nhầm em khác");
        expectCode(409, "PAYMENT_CANCELLED", cancelPayment(owner, payment, "Lần nữa"));
        assertOwed(owner, invoice, "UNPAID", 500_000);
        assertThat(detail(owner, invoice).at("/payments/0/status").asString()).isEqualTo("CANCELLED");

        expect(200, cancel(owner, invoice, "Nhầm lớp"));
        expectCode(409, "INVOICE_NOT_ISSUED", pay(owner, invoice, "CASH", 500_000, 500_000));
        assertThat(jdbc.queryForList("SELECT action FROM audit_events WHERE org_id = ? AND entity_type = 'payment' "
                + "ORDER BY created_at", String.class, owner.orgId()))
                .containsExactly("PAYMENT_RECORDED", "PAYMENT_CANCELLED");
    }

    @Test
    void invalidPaymentsAreRejected() {
        Account owner = owner("Thu sai");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        for (Object amount : List.of(0, -1, 0.5, 10_000_000_000L)) {
            expectCode(400, "VALIDATION_ERROR", post(payments(invoice), owner.token(),
                    body("CASH", amount, 500_000, TODAY)));
        }
        expectCode(400, "MALFORMED_REQUEST", pay(owner, invoice, "BITCOIN", 1, 500_000));
        for (LocalDate day : List.of(TODAY.plusDays(1), LAST.atDay(1).minusDays(1))) {
            expectCode(400, "INVALID_PAID_ON", post(payments(invoice), owner.token(),
                    body("CASH", 500_000, 500_000, day)));
        }
        assertOwed(owner, invoice, "UNPAID", 500_000);
        expect(201, post(payments(invoice), owner.token(), body("CASH", 500_000, 500_000, LAST.atDay(1))));
    }

    @Test
    void theQrCodeAsksForWhatIsStillOwed() {
        Account owner = owner("Mã QR");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        assertThat(detail(owner, invoice).path("transfer").isNull()).as("no bank account yet").isTrue();
        expect(200, patch("/api/organization", owner.token(), Map.of("bankAccount",
                Map.of("bin", "970436", "accountNo", "0011001234567", "accountName", "NGUYEN THI HOA"))));
        expect(201, pay(owner, invoice, "CASH", 200_000, 500_000));

        JsonNode detail = detail(owner, invoice);
        String code = detail.path("code").asString();
        JsonNode transfer = detail.path("transfer");
        assertThat(transfer.path("amount").asInt()).isEqualTo(300_000);
        assertThat(transfer.path("content").asString()).isEqualTo(code);
        assertThat(transfer.path("accountName").asString()).isEqualTo("NGUYEN THI HOA");
        assertThat(transfer.path("qr").asString()).startsWith("00020101021238")
                .contains("0006970436", "01130011001234567", "5406300000", "0810" + code);
        expect(201, pay(owner, invoice, "CASH", 300_000, 300_000));
        assertThat(detail(owner, invoice).path("transfer").isNull()).as("nothing is owed").isTrue();
    }

    @Test
    void onlyTheOwnerRecordsPayments() {
        Account owner = centerOwner("Trung tâm thu tiền", superAdmin());
        Account teacher = teacherOf(owner);
        Account other = owner("Đơn vị khác");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        String payment = expect(201, pay(owner, invoice, "CASH", 100_000, 500_000)).body().path("id").asString();
        String receipt = "/api/payments/" + payment + "/receipt";
        Stream.of(teacher, superAdmin()).forEach(user -> {
            expect(403, pay(user, invoice, "CASH", 100_000, 400_000));
            expect(403, get(receipt, user.token()));
            expect(403, cancelPayment(user, payment, "Không được"));
        });
        expect(404, pay(other, invoice, "CASH", 100_000, 400_000));
        expect(404, get(receipt, other.token()));
        expect(404, cancelPayment(other, payment, "Của người khác"));
        expect(401, get(receipt, null));
        assertOwed(owner, invoice, "PARTIAL", 400_000);
    }

    private void assertOwed(Account owner, String invoice, String state, int remaining) {
        JsonNode detail = detail(owner, invoice);
        assertThat(detail.path("state").asString()).isEqualTo(state);
        assertThat(detail.path("remaining").asInt()).isEqualTo(remaining);
        assertThat(detail.path("paid").asInt()).isEqualTo(detail.path("total").asInt() - remaining);
    }

    private Result pay(Account user, String invoice, String method, int amount, int expectedRemaining) {
        return post(payments(invoice), user.token(), body(method, amount, expectedRemaining, TODAY));
    }

    private Result cancelPayment(Account user, String payment, String reason) {
        return patch("/api/payments/" + payment, user.token(), Map.of("status", "CANCELLED", "reason", reason));
    }

    private static String payments(String invoice) {
        return "/api/invoices/" + invoice + "/payments";
    }

    private static Map<String, Object> body(String method, Object amount, int expectedRemaining, LocalDate paidOn) {
        return new HashMap<>(Map.of("method", method, "amount", amount, "paidOn", paidOn, "expectedRemaining",
                expectedRemaining));
    }
}
