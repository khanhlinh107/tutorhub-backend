package com.tutorhub.tuition.service;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Money received on the bank account, the same for every gateway.
 *
 * @param id the gateway's number of the transfer, always the same for the same money
 * @param amount whole VND
 * @param content what the sender wrote; banks may change its case and spaces
 */
public record BankTransfer(String id, BigDecimal amount, String content, Instant occurredAt) {

    private static final int MAX_ID = 100;
    private static final int MAX_CONTENT = 500;
    private static final int MAX_DIGITS = 12;

    /** @throws IllegalArgumentException when a value cannot be a transfer */
    public BankTransfer {
        if (id == null || id.isBlank() || id.length() > MAX_ID || occurredAt == null || amount == null
                || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 0
                || amount.precision() - amount.scale() > MAX_DIGITS) {
            throw new IllegalArgumentException("Not a valid transfer");
        }
        amount = amount.setScale(0);
        content = content == null ? "" : content.strip();
        content = content.length() > MAX_CONTENT ? content.substring(0, MAX_CONTENT) : content;
    }
}
