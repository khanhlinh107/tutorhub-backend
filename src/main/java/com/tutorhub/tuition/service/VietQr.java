package com.tutorhub.tuition.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * The text inside a VietQR code (NAPAS QRIBFTTA, based on EMVCo): a bank app that scans it fills in the account, the
 * amount and the message. Building it here keeps account numbers away from picture services on the internet.
 */
final class VietQr {

    private static final String NAPAS = "A000000727";
    private static final String TRANSFER_TO_ACCOUNT = "QRIBFTTA";
    private static final String VND = "704";
    private static final int CRC_START = 0xFFFF;
    private static final int CRC_POLYNOMIAL = 0x1021;

    private VietQr() {
    }

    /** {@code content} must be plain letters and digits, because banks drop or change everything else. */
    static String of(String bankBin, String accountNo, BigDecimal amount, String content) {
        String account = field("00", bankBin) + field("01", accountNo);
        String text = field("00", "01") // version
                + field("01", "12") // for one payment
                + field("38", field("00", NAPAS) + field("01", account) + field("02", TRANSFER_TO_ACCOUNT))
                + field("53", VND)
                + field("54", amount.toBigIntegerExact().toString())
                + field("58", "VN")
                + field("62", field("08", content))
                + "6304";
        return text + "%04X".formatted(crc(text));
    }

    private static String field(String id, String value) {
        return id + "%02d".formatted(value.length()) + value;
    }

    /** CRC-16/CCITT-FALSE. */
    static int crc(String text) {
        int crc = CRC_START;
        for (byte b : text.getBytes(StandardCharsets.US_ASCII)) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                crc = (crc & 0x8000) == 0 ? crc << 1 : crc << 1 ^ CRC_POLYNOMIAL;
            }
            crc &= 0xFFFF;
        }
        return crc;
    }
}
