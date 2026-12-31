package com.tutorhub.tuition;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.integration.entity.Integration;
import com.tutorhub.integration.entity.IntegrationType;
import com.tutorhub.integration.repository.IntegrationRepository;
import com.tutorhub.support.TuitionTestSupport;
import com.tutorhub.tuition.service.SandboxGateway;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/** FR12: notifications of a payment gateway, matching them with invoices, and what does not match. */
public class ReconciliationTests extends TuitionTestSupport {

    private static final String RECONCILIATION = "/api/payments/reconciliation";
    private static final String GATEWAY = "/api/payment-integration";

    @Autowired
    private SandboxGateway sandbox;
    @Autowired
    private IntegrationRepository integrations;

    @Test
    void theExactAmountIsRecordedWithoutAsking() {
        Account owner = connected("Tự động khớp");
        String invoice = issuedInvoice(owner, "Toán 9A", "Trần Quốc Bảo", 800_000);
        expect(201, pay(owner, invoice, "CASH", 300_000, 800_000));
        // 02:30 on the 6th in Vietnam is still the 5th in UTC
        Instant night = BusinessTime.at(LAST.atDay(6), LocalTime.of(2, 30));

        Result result = expect(200, notify(owner, body("t1", 500_000, "MBVCB.123 " + code(owner, invoice) + " BAO",
                night)));
        assertThat(result.body().path("result").asString()).isEqualTo("MATCHED");
        JsonNode detail = detail(owner, invoice);
        assertThat(detail.path("state").asString()).isEqualTo("PAID");
        JsonNode payment = detail.at("/payments/1");
        assertThat(payment.path("amount").asInt()).isEqualTo(500_000);
        assertThat(payment.path("method").asString()).isEqualTo("TRANSFER");
        assertThat(payment.path("receiptNo").asString()).isEqualTo("BL0002");
        assertThat(payment.path("paidOn").asString()).isEqualTo(LAST.atDay(6).toString());
        assertThat(payment.path("recordedBy").isNull()).as("nobody recorded it").isTrue();
        JsonNode receipt = expect(200, get("/api/payments/" + payment.path("id").asString() + "/receipt",
                owner.token())).body();
        assertThat(receipt.path("recordedBy").isNull()).isTrue();
        assertThat(receipt.path("remainingAfter").asInt()).isZero();

        // The list of payments goes by the day the money arrived
        JsonNode lastMonth = expect(200, get("/api/payments?month=" + LAST, owner.token())).body();
        assertThat(lastMonth.path("total").asInt()).isEqualTo(1);
        assertThat(lastMonth.path("amount").asInt()).isEqualTo(500_000);
        assertThat(lastMonth.at("/items/0/studentName").asString()).isEqualTo("Trần Quốc Bảo");
        JsonNode thisMonth = expect(200, get("/api/payments?month=" + LAST.plusMonths(1), owner.token())).body();
        assertThat(thisMonth.path("amount").asInt()).isEqualTo(300_000);
        assertThat(thisMonth.at("/items/0/recordedBy").asString()).isEqualTo("Nguyễn Văn Thử");

        assertThat(list(owner, "PENDING").path("items")).isEmpty();
        assertThat(list(owner, "MATCHED").at("/items/0/payments/0/invoiceId").asString()).isEqualTo(invoice);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_events WHERE org_id = ? AND actor_user_id IS NULL "
                + "AND action = 'PAYMENT_RECORDED'", Integer.class, owner.orgId())).isEqualTo(1);
    }

    /** IOC 947 acceptance. */
    @Test
    void aWrongSignatureIsRefused() {
        Account owner = connected("Chữ ký");
        Account other = connected("Đơn vị khác");
        Account unconnected = owner("Chưa kết nối");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        byte[] body = body("t1", 500_000, code(owner, invoice), Instant.now());
        String signature = sign(owner, body);
        String changed = new String(body, StandardCharsets.UTF_8).replace("500000", "900000");

        Stream.of(
                send(owner.orgId(), body, null),
                send(owner.orgId(), body, ""),
                send(owner.orgId(), body, "0".repeat(64)),
                send(owner.orgId(), body, sign(other, body)),
                send(owner.orgId(), changed.getBytes(StandardCharsets.UTF_8), signature),
                send(unconnected.orgId(), body, signature),
                send(UUID.randomUUID(), body, signature))
                .forEach(result -> expectCode(401, "INVALID_SIGNATURE", result));
        assertThat(count(owner, "payment_events")).isZero();
        assertThat(detail(owner, invoice).path("state").asString()).isEqualTo("UNPAID");

        // A new connection has a new key
        connect(owner, false);
        expectCode(401, "INVALID_SIGNATURE", send(owner.orgId(), body, signature));
        connect(owner, true);
        expectCode(401, "INVALID_SIGNATURE", send(owner.orgId(), body, signature));
        expect(200, notify(owner, body));
        assertThat(detail(owner, invoice).path("state").asString()).isEqualTo("PAID");
    }

    /** IOC 947 acceptance. */
    @Test
    void aRepeatedTransferIsRecordedOnce() throws Exception {
        Account owner = connected("Gửi lặp");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        byte[] body = body("same", 500_000, code(owner, invoice), Instant.now());
        List<Result> results = together(6, i -> notify(owner, body));
        assertThat(results).allSatisfy(r -> assertThat(r.status()).isEqualTo(200))
                .extracting(r -> r.body().path("result").asString())
                .containsExactlyInAnyOrder("MATCHED", "DUPLICATE", "DUPLICATE", "DUPLICATE", "DUPLICATE", "DUPLICATE");
        assertThat(expect(200, notify(owner, body)).body().path("result").asString()).isEqualTo("DUPLICATE");
        assertThat(count(owner, "payment_events")).isEqualTo(1);
        assertThat(count(owner, "payments")).isEqualTo(1);
        assertThat(detail(owner, invoice).path("paid").asInt()).isEqualTo(500_000);

        // The number of a transfer belongs to one organization only
        Account other = connected("Cùng mã giao dịch");
        assertThat(expect(200, notify(other, body)).body().path("result").asString()).isEqualTo("PENDING");
    }

    @Test
    void aDifferentAmountWaitsForTheOwner() {
        Account owner = connected("Lệch tiền");
        String invoice = issuedInvoice(owner, "Toán", "Phạm Ngọc Diệp", 800_000);
        assertThat(expect(200, notify(owner, body("t1", 500_000, code(owner, invoice) + " DIEP", Instant.now())))
                .body().path("result").asString()).isEqualTo("PENDING");
        assertThat(detail(owner, invoice).path("state").asString()).isEqualTo("UNPAID");

        JsonNode pending = list(owner, "PENDING");
        assertThat(pending.at("/counts/PENDING").asInt()).isEqualTo(1);
        JsonNode transfer = pending.at("/items/0");
        assertThat(transfer.path("unmatched").asInt()).isEqualTo(500_000);
        assertThat(transfer.path("maybeRecorded").asBoolean()).isFalse();
        assertThat(transfer.at("/invoice/studentName").asString()).isEqualTo("Phạm Ngọc Diệp");
        assertThat(transfer.at("/invoice/remaining").asInt()).isEqualTo(800_000);

        String id = transfer.path("id").asString();
        expectCode(400, "INVOICE_REQUIRED", resolve(owner, id, Map.of("status", "MATCHED")));
        expectCode(409, "REMAINING_CHANGED", match(owner, id, invoice, 800_000));
        assertThat(expect(200, match(owner, id, invoice, 500_000)).body().path("status").asString())
                .isEqualTo("MATCHED");
        JsonNode detail = detail(owner, invoice);
        assertThat(detail.path("remaining").asInt()).isEqualTo(300_000);
        assertThat(detail.at("/payments/0/recordedBy").asString()).as("the owner decided").isEqualTo("Nguyễn Văn Thử");
        expectCode(409, "TRANSFER_ALREADY_HANDLED", match(owner, id, invoice, 300_000));
        assertThat(list(owner, "PENDING").path("items")).isEmpty();
    }

    @Test
    void oneTransferCanPayForTwoChildren() {
        Account owner = connected("Hai con");
        String first = issuedInvoice(owner, "Toán", "Phạm Gia Huy", 500_000);
        String second = issuedInvoice(owner, "Văn", "Phạm Ngọc Diệp", 300_000);
        expect(200, notify(owner, body("t1", 800_000, code(owner, first) + " va " + code(owner, second),
                Instant.now())));
        JsonNode transfer = list(owner, "PENDING").at("/items/0");
        assertThat(transfer.path("invoice").isNull()).as("two codes are not one invoice").isTrue();
        String id = transfer.path("id").asString();

        JsonNode rest = expect(200, match(owner, id, first, 500_000)).body();
        assertThat(rest.path("status").asString()).isEqualTo("PENDING");
        assertThat(rest.path("unmatched").asInt()).isEqualTo(300_000);
        assertThat(rest.at("/payments/0/invoiceId").asString()).isEqualTo(first);
        assertThat(choices(owner, id, "")).extracting(c -> c.at("/invoice/id").asString()).containsExactly(second);
        assertThat(expect(200, match(owner, id, second, 300_000)).body().path("status").asString())
                .isEqualTo("MATCHED");
        assertThat(detail(owner, first).path("state").asString()).isEqualTo("PAID");
        assertThat(detail(owner, second).at("/payments/0/fromGateway").asBoolean()).isTrue();
        String payment = detail(owner, second).at("/payments/0/id").asString();

        // A cancelled payment gives the money back to the transfer
        expect(200, patch("/api/payments/" + payment, owner.token(),
                Map.of("status", "CANCELLED", "reason", "Nhầm phiếu")));
        JsonNode again = list(owner, "PENDING").at("/items/0");
        assertThat(again.path("id").asString()).isEqualTo(id);
        assertThat(again.path("unmatched").asInt()).isEqualTo(300_000);
        expect(200, reject(owner, id, "Đã trả lại phụ huynh"));
        assertThat(list(owner, "REJECTED").at("/items/0/unmatched").asInt()).isEqualTo(300_000);
        assertThat(detail(owner, second).path("remaining").asInt()).isEqualTo(300_000);
    }

    @Test
    void aTransferWithoutACodeIsMatchedByHand() {
        Account owner = connected("Không có mã");
        String exact = issuedInvoice(owner, "Toán", "Cao Minh Quân", 800_000);
        String other = issuedInvoice(owner, "Anh", "Đặng Yến Nhi", 1_000_000);
        UUID nhi = uuid(detail(owner, other).path("studentId"));
        expect(201, post("/api/students/" + nhi + "/guardians", owner.token(), Map.of("relationship", "MOTHER",
                "profile", Map.of("fullName", "Lưu Thị Yến", "email", newEmail("me")))));
        expect(200, notify(owner, body("t1", 800_000, "chuyen tien hoc cho con", Instant.now())));
        String id = list(owner, "PENDING").at("/items/0/id").asString();

        assertThat(choices(owner, id, "")).extracting(c -> c.at("/invoice/id").asString()).containsExactly(exact);
        for (String text : List.of("yen nhi", "luu thi", code(owner, other))) {
            assertThat(choices(owner, id, text)).as(text).extracting(c -> c.at("/invoice/id").asString())
                    .containsExactly(other);
        }
        JsonNode mother = choices(owner, id, "luu thi").get(0).at("/guardians/0");
        assertThat(mother.path("fullName").asString()).isEqualTo("Lưu Thị Yến");
        assertThat(mother.path("relationship").asString()).isEqualTo("MOTHER");
        expect(200, match(owner, id, exact, 800_000));
        assertThat(detail(owner, exact).path("state").asString()).isEqualTo("PAID");
    }

    /** The owner sees the money on the phone, records it, and the notification comes later. */
    @Test
    void moneyRecordedByHandIsNotCountedAgain() {
        Account owner = connected("Đã ghi tay");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        expect(201, pay(owner, invoice, "TRANSFER", 250_000, 500_000));
        assertThat(expect(200, notify(owner, body("t1", 250_000, code(owner, invoice), Instant.now()))).body()
                .path("result").asString()).as("250.000đ is what is left, but it may be the same money")
                .isEqualTo("PENDING");
        JsonNode transfer = list(owner, "PENDING").at("/items/0");
        assertThat(transfer.path("maybeRecorded").asBoolean()).isTrue();
        String id = transfer.path("id").asString();

        expectCode(400, "REASON_REQUIRED", reject(owner, id, "  "));
        JsonNode rejected = expect(200, reject(owner, id, "Đã ghi tay trước đó")).body();
        assertThat(rejected.path("rejectReason").asString()).isEqualTo("Đã ghi tay trước đó");
        assertThat(rejected.path("rejectedBy").asString()).isEqualTo("Nguyễn Văn Thử");
        assertThat(detail(owner, invoice).path("remaining").asInt()).isEqualTo(250_000);
        assertThat(detail(owner, invoice).at("/payments/0/fromGateway").asBoolean()).isFalse();

        // Taking the rejection back asks again
        expectCode(409, "TRANSFER_ALREADY_HANDLED", match(owner, id, invoice, 250_000));
        assertThat(expect(200, resolve(owner, id, Map.of("status", "PENDING"))).body().path("rejectReason").isNull())
                .isTrue();
        expectCode(409, "TRANSFER_ALREADY_HANDLED", resolve(owner, id, Map.of("status", "PENDING")));
        expect(200, match(owner, id, invoice, 250_000));
        assertThat(detail(owner, invoice).path("state").asString()).isEqualTo("PAID");
        assertThat(jdbc.queryForList("SELECT action FROM audit_events WHERE org_id = ? AND entity_type = "
                + "'payment_event' ORDER BY created_at", String.class, owner.orgId()))
                .containsExactly("TRANSFER_REJECTED", "TRANSFER_REOPENED");
    }

    @Test
    void paidAndCancelledInvoicesTakeNoMoreMoney() {
        Account owner = connected("Đã đóng");
        String paid = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        expect(201, pay(owner, paid, "CASH", 500_000, 500_000));
        String cancelled = issuedInvoice(owner, "Văn", "Lê Bình", 400_000);
        String code = code(owner, cancelled);
        expect(200, cancel(owner, cancelled, "Nhầm lớp"));
        expect(200, notify(owner, body("t1", 500_000, code(owner, paid), Instant.now())));
        expect(200, notify(owner, body("t2", 400_000, code, Instant.now())));

        JsonNode pending = list(owner, "PENDING");
        assertThat(pending.path("items")).extracting(t -> t.at("/invoice/state").asString())
                .containsExactly("PAID", "CANCELLED");
        expectCode(409, "REMAINING_CHANGED", match(owner, pending.at("/items/0/id").asString(), paid, 500_000));
        expectCode(409, "INVOICE_NOT_ISSUED", match(owner, pending.at("/items/1/id").asString(), cancelled, 400_000));
    }

    @Test
    void theTestGatewayBehavesLikeABank() {
        Account owner = connected("Cổng mẫu");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        String code = code(owner, invoice);
        assertThat(testTransfer(owner, 500_000, code, "WRONG_SIGNATURE")).containsExactly("REFUSED");
        assertThat(sync(owner)).as("a forged notification is not money").containsExactly(0, 0);
        assertThat(testTransfer(owner, 500_000, code, "LOST")).isEmpty();
        assertThat(detail(owner, invoice).path("state").asString()).isEqualTo("UNPAID");
        assertThat(sync(owner)).containsExactly(1, 1);
        assertThat(sync(owner)).containsExactly(0, 0);
        assertThat(detail(owner, invoice).path("state").asString()).isEqualTo("PAID");
        assertThat(testTransfer(owner, 100_000, "tien hoc", "TWICE")).containsExactly("PENDING", "DUPLICATE");
        assertThat(testTransfer(owner, 100_000, "", "ONCE")).containsExactly("PENDING");

        JsonNode status = expect(200, get(GATEWAY, owner.token())).body();
        assertThat(status.path("provider").asString()).isEqualTo("SANDBOX");
        assertThat(status.path("webhookPath").asString()).isEqualTo("/api/webhooks/payments/" + owner.orgId());
        assertThat(status.path("lastTransferAt").isNull()).isFalse();
        connect(owner, false);
        assertThat(expect(200, get(GATEWAY, owner.token())).body().path("provider").isNull()).isTrue();
        expectCode(409, "GATEWAY_NOT_CONNECTED", post(RECONCILIATION + "/sync", owner.token(), null));
        expectCode(409, "GATEWAY_NOT_CONNECTED", post(GATEWAY + "/test-transfers", owner.token(),
                Map.of("amount", 1000, "content", "", "delivery", "ONCE")));
        assertThat(list(owner, "PENDING").path("items")).as("what arrived stays").hasSize(2);
    }

    @Test
    void invalidNotificationsAreRefused() {
        Account owner = connected("Thông báo sai");
        for (String text : List.of("", "[]", "{", "{\"id\":\"1\"}",
                "{\"id\":\"1\",\"amount\":-5,\"content\":\"\",\"occurredAt\":\"2027-01-01T00:00:00Z\"}",
                "{\"id\":\"1\",\"amount\":0.5,\"content\":\"\",\"occurredAt\":\"2027-01-01T00:00:00Z\"}",
                "{\"id\":\" \",\"amount\":5,\"content\":\"\",\"occurredAt\":\"2027-01-01T00:00:00Z\"}",
                "{\"id\":\"1\",\"amount\":5,\"content\":\"\",\"occurredAt\":\"hôm qua\"}")) {
            expectCode(400, "MALFORMED_REQUEST", notify(owner, text.getBytes(StandardCharsets.UTF_8)));
        }
        expectCode(413, "BODY_TOO_LARGE", notify(owner, body("t1", 1000, "x".repeat(20_000), Instant.now())));
        expect(200, notify(owner, body("t2", 1000, "x".repeat(5_000), Instant.now())));
        assertThat(list(owner, "PENDING").at("/items/0/content").asString()).hasSize(500);
    }

    @Test
    void onlyTheOwnerSeesTransfers() {
        Account owner = centerOwner("Trung tâm đối soát", superAdmin());
        connect(owner, true);
        Account teacher = teacherOf(owner);
        Account other = connected("Đơn vị khác");
        String invoice = issuedInvoice(owner, "Toán", "Lê An", 500_000);
        expect(200, notify(owner, body("t1", 100_000, code(owner, invoice), Instant.now())));
        String id = list(owner, "PENDING").at("/items/0/id").asString();
        Stream.of(teacher, superAdmin()).forEach(user -> {
            expect(403, get(RECONCILIATION, user.token()));
            expect(403, get("/api/payments?month=" + LAST, user.token()));
            expect(403, match(user, id, invoice, 100_000));
            expect(403, post(RECONCILIATION + "/sync", user.token(), null));
            expect(403, get(GATEWAY, user.token()));
            expect(403, patch(GATEWAY, user.token(), Map.of("connected", false)));
        });
        expect(401, get(RECONCILIATION, null));
        assertThat(list(other, "PENDING").path("items")).isEmpty();
        expect(404, match(other, id, invoice, 100_000));
        expect(404, get(RECONCILIATION + "/" + id + "/invoices", other.token()));
        // Nor can a transfer of one organization pay the invoice of another one
        expect(200, notify(other, body("t1", 500_000, code(owner, invoice), Instant.now())));
        String foreign = list(other, "PENDING").at("/items/0/id").asString();
        expect(404, match(other, foreign, invoice, 500_000));
        assertThat(detail(owner, invoice).path("state").asString()).isEqualTo("UNPAID");
    }

    private Account connected(String name) {
        Account owner = owner(name);
        connect(owner, true);
        return owner;
    }

    private void connect(Account owner, boolean connected) {
        expect(200, patch(GATEWAY, owner.token(), Map.of("connected", connected)));
    }

    /** A notification as the gateway sends it, signed for the current connection. */
    private Result notify(Account owner, byte[] body) {
        return send(owner.orgId(), body, sign(owner, body));
    }

    private Result send(UUID orgId, byte[] body, String signature) {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post("/api/webhooks/payments/" + orgId)
                .contentType("application/json").content(body);
        if (signature != null) {
            request.header(SandboxGateway.SIGNATURE_HEADER, signature);
        }
        return perform(request, null);
    }

    private String sign(Account owner, byte[] body) {
        Integration connection = integrations.findByOrgIdAndType(owner.orgId(), IntegrationType.PAYMENT).orElseThrow();
        return sandbox.sign(connection, body);
    }

    private byte[] body(String id, int amount, String content, Instant at) {
        return mapper.writeValueAsBytes(Map.of("id", id, "amount", amount, "content", content, "occurredAt",
                at.toString()));
    }

    private String code(Account owner, String invoice) {
        return detail(owner, invoice).path("code").asString();
    }

    private JsonNode list(Account owner, String status) {
        return expect(200, get(RECONCILIATION + "?status=" + status, owner.token())).body();
    }

    private JsonNode choices(Account owner, String id, String text) {
        return expect(200, get(RECONCILIATION + "/" + id + "/invoices?q=" + text, owner.token())).body();
    }

    private Result match(Account user, String id, String invoice, int amount) {
        return resolve(user, id, Map.of("status", "MATCHED", "invoiceId", invoice, "amount", amount));
    }

    private Result reject(Account user, String id, String reason) {
        return resolve(user, id, Map.of("status", "REJECTED", "reason", reason));
    }

    private Result resolve(Account user, String id, Map<String, Object> body) {
        return patch(RECONCILIATION + "/" + id, user.token(), body);
    }

    private List<String> testTransfer(Account owner, int amount, String content, String delivery) {
        JsonNode results = expect(200, post(GATEWAY + "/test-transfers", owner.token(), Map.of("amount", amount,
                "content", content, "delivery", delivery))).body().path("results");
        return results.valueStream().map(JsonNode::asString).toList();
    }

    private List<Integer> sync(Account owner) {
        JsonNode result = expect(200, post(RECONCILIATION + "/sync", owner.token(), null)).body();
        return List.of(result.path("received").asInt(), result.path("matched").asInt());
    }

    private Result pay(Account user, String invoice, String method, int amount, int expectedRemaining) {
        return post("/api/invoices/" + invoice + "/payments", user.token(), new HashMap<>(Map.of("method", method,
                "amount", amount, "paidOn", TODAY, "expectedRemaining", expectedRemaining)));
    }

    private int count(Account owner, String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE org_id = ?", Integer.class,
                owner.orgId());
    }
}
