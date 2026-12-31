package com.tutorhub.tuition.service;

import com.tutorhub.audit.service.AuditService;
import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.integration.entity.Integration;
import com.tutorhub.integration.entity.IntegrationType;
import com.tutorhub.integration.repository.IntegrationRepository;
import com.tutorhub.organization.repository.OrganizationRepository;
import com.tutorhub.tuition.dto.ReconciliationDtos.Delivery;
import com.tutorhub.tuition.dto.ReconciliationDtos.GatewayStatus;
import com.tutorhub.tuition.dto.ReconciliationDtos.NotificationResult;
import com.tutorhub.tuition.dto.ReconciliationDtos.SyncResult;
import com.tutorhub.tuition.dto.ReconciliationDtos.TestTransferRequest;
import com.tutorhub.tuition.dto.ReconciliationDtos.TestTransferResult;
import com.tutorhub.tuition.entity.SandboxTransfer;
import com.tutorhub.tuition.repository.PaymentEventRepository;
import com.tutorhub.tuition.repository.SandboxTransferRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Connects an organization to a payment gateway and passes on what the gateway reports. */
@Service
public class GatewayService {

    /** How far back lost notifications are looked for. */
    private static final Duration SYNC_PERIOD = Duration.ofDays(30);

    private final IntegrationRepository integrations;
    private final Map<String, PaymentGateway> gateways;
    private final SandboxGateway sandbox;
    private final SandboxTransferRepository sandboxTransfers;
    private final ReconciliationService reconciliation;
    private final PaymentEventRepository events;
    private final OrganizationRepository organizations;
    private final AuditService audit;
    private final JsonMapper mapper;

    public GatewayService(IntegrationRepository integrations, List<PaymentGateway> gateways, SandboxGateway sandbox,
            SandboxTransferRepository sandboxTransfers, ReconciliationService reconciliation,
            PaymentEventRepository events, OrganizationRepository organizations, AuditService audit,
            JsonMapper mapper) {
        this.integrations = integrations;
        this.gateways = gateways.stream().collect(Collectors.toMap(PaymentGateway::code, Function.identity()));
        this.sandbox = sandbox;
        this.sandboxTransfers = sandboxTransfers;
        this.reconciliation = reconciliation;
        this.events = events;
        this.organizations = organizations;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public GatewayStatus status(CurrentUser user) {
        Optional<Integration> connection = find(user.orgId());
        return new GatewayStatus(connection.map(Integration::getProvider).orElse(null),
                "/api/webhooks/payments/" + user.orgId(), connection.map(Integration::getCreatedAt).orElse(null),
                events.findLastOccurredAt(user.orgId()).orElse(null));
    }

    /** A new connection has a new key, so notifications signed for an old one are refused. */
    @Transactional
    public GatewayStatus setConnected(CurrentUser user, boolean connected) {
        organizations.findForUpdateById(user.orgId()).orElseThrow();
        Optional<Integration> current = find(user.orgId());
        if (connected && current.isEmpty()) {
            Integration added = integrations.save(
                    new Integration(user.orgId(), IntegrationType.PAYMENT, SandboxGateway.CODE));
            record(user, "PAYMENT_GATEWAY_CONNECTED", added);
        } else if (!connected && current.isPresent()) {
            integrations.delete(current.get());
            integrations.flush();
            record(user, "PAYMENT_GATEWAY_DISCONNECTED", current.get());
        }
        return status(user);
    }

    private void record(CurrentUser user, String action, Integration connection) {
        audit.record(user, user.orgId(), action, "integration", connection.getId(), null,
                Map.of("provider", connection.getProvider()));
    }

    /** The organization comes from the address, but counts only when the signature fits its connection. */
    public NotificationResult receive(UUID orgId, HttpHeaders headers, byte[] body) {
        Integration connection = find(orgId).orElseThrow(PaymentGateway::wrongSignature);
        return reconciliation.receive(connection, gateway(connection).read(connection, headers, body));
    }

    /** Fetches transfers whose notification got lost. Known ones are skipped. */
    public SyncResult sync(CurrentUser user) {
        Integration connection = requireConnected(user);
        List<NotificationResult> results = gateway(connection)
                .transfersSince(connection, Instant.now().minus(SYNC_PERIOD)).stream()
                .map(transfer -> reconciliation.receive(connection, transfer))
                .filter(result -> result != NotificationResult.DUPLICATE).toList();
        return new SyncResult(results.size(),
                (int) results.stream().filter(result -> result == NotificationResult.MATCHED).count());
    }

    /**
     * Makes up a transfer at the test gateway and sends its notification the way a real gateway would: signed, and
     * through the same checks as one from outside.
     */
    public TestTransferResult transfer(CurrentUser user, TestTransferRequest request) {
        Integration connection = requireConnected(user);
        if (request.delivery() == Delivery.WRONG_SIGNATURE) {
            byte[] body = mapper.writeValueAsBytes(new BankTransfer(UUID.randomUUID().toString(), request.amount(),
                    request.content(), Instant.now()));
            return new TestTransferResult(List.of(refused(connection, body)));
        }
        SandboxTransfer saved = sandboxTransfers.save(new SandboxTransfer(user.orgId(), request.amount().setScale(0),
                request.content().strip()));
        byte[] body = mapper.writeValueAsBytes(new BankTransfer(saved.getId().toString(), saved.getAmount(),
                saved.getContent(), saved.getCreatedAt()));
        String signature = sandbox.sign(connection, body);
        return new TestTransferResult(switch (request.delivery()) {
            case TWICE -> List.of(notify(connection, signature, body), notify(connection, signature, body));
            case LOST -> List.of();
            default -> List.of(notify(connection, signature, body));
        });
    }

    private NotificationResult notify(Integration connection, String signature, byte[] body) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(SandboxGateway.SIGNATURE_HEADER, signature);
        return receive(connection.getOrgId(), headers, body);
    }

    private NotificationResult refused(Integration connection, byte[] body) {
        try {
            return notify(connection, "0".repeat(64), body);
        } catch (ApiException ex) {
            return NotificationResult.REFUSED;
        }
    }

    private Integration requireConnected(CurrentUser user) {
        return find(user.orgId()).orElseThrow(
                () -> ApiException.conflict("GATEWAY_NOT_CONNECTED", "Connect a payment gateway first"));
    }

    private Optional<Integration> find(UUID orgId) {
        return integrations.findByOrgIdAndType(orgId, IntegrationType.PAYMENT);
    }

    private PaymentGateway gateway(Integration connection) {
        return gateways.get(connection.getProvider());
    }
}
