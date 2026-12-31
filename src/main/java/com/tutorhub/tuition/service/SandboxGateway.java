package com.tutorhub.tuition.service;

import com.tutorhub.common.exception.ApiException;
import com.tutorhub.common.security.ServerKeys;
import com.tutorhub.integration.entity.Integration;
import com.tutorhub.tuition.repository.SandboxTransferRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * The test gateway. It works like a real one, but its transfers are made up and no money moves.
 * A notification is a {@link BankTransfer} as JSON. Its signature is the HMAC-SHA256 of the body in hexadecimal, with a
 * key that is derived for each connection, so it is neither stored nor shown. The transfer id makes a repeated
 * notification harmless, so the signature needs no time.
 */
@Component
public class SandboxGateway implements PaymentGateway {

    public static final String CODE = "SANDBOX";
    public static final String SIGNATURE_HEADER = "X-Signature";

    private final SandboxTransferRepository transfers;
    private final ServerKeys keys;
    private final JsonMapper mapper;

    public SandboxGateway(SandboxTransferRepository transfers, ServerKeys keys, JsonMapper mapper) {
        this.transfers = transfers;
        this.keys = keys;
        this.mapper = mapper;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public BankTransfer read(Integration connection, HttpHeaders headers, byte[] body) {
        String signature = headers.getFirst(SIGNATURE_HEADER);
        if (signature == null || !MessageDigest.isEqual(signature.getBytes(StandardCharsets.UTF_8),
                sign(connection, body).getBytes(StandardCharsets.UTF_8))) {
            throw PaymentGateway.wrongSignature();
        }
        try {
            return mapper.readValue(body, BankTransfer.class);
        } catch (JacksonException ex) {
            throw ApiException.badRequest("MALFORMED_REQUEST", "The notification is not a valid transfer");
        }
    }

    @Override
    public List<BankTransfer> transfersSince(Integration connection, Instant from) {
        return transfers.findByOrgIdAndCreatedAtGreaterThanEqualOrderByCreatedAt(connection.getOrgId(), from).stream()
                .map(t -> new BankTransfer(t.getId().toString(), t.getAmount(), t.getContent(), t.getCreatedAt()))
                .toList();
    }

    public String sign(Integration connection, byte[] body) {
        return HexFormat.of().formatHex(ServerKeys.sign(keys.forPurpose("sandbox-gateway:" + connection.getId()), body));
    }
}
