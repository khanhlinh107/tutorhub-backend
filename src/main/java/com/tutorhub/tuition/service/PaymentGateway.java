package com.tutorhub.tuition.service;

import com.tutorhub.common.exception.ApiException;
import com.tutorhub.integration.entity.Integration;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpHeaders;

/**
 * A service that reports money arriving in the bank account of an organization. Every gateway has its own signature
 * and message format; the rest of the application only sees {@link BankTransfer}. Money never passes through TutorHub.
 */
public interface PaymentGateway {

    /** Stored in {@link Integration#getProvider()}. */
    String code();

    /**
     * Reads a notification.
     *
     * @throws ApiException {@link #wrongSignature()} when it was not sent by the gateway for this connection
     */
    BankTransfer read(Integration connection, HttpHeaders headers, byte[] body);

    /** Asks the gateway for all transfers since a moment, to find those whose notification got lost. */
    List<BankTransfer> transfersSince(Integration connection, Instant from);

    /** Also the answer for unknown and unconnected organizations, so a stranger cannot tell them apart. */
    static ApiException wrongSignature() {
        return ApiException.unauthorized("INVALID_SIGNATURE", "The signature of the notification is wrong");
    }
}
