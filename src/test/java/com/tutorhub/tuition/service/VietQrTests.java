package com.tutorhub.tuition.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class VietQrTests {

    @Test
    void theChecksumMatchesPublishedValues() {
        assertThat(VietQr.crc("123456789")).as("the usual check value of CRC-16/CCITT-FALSE").isEqualTo(0x29B1);
        // Examples in the NAPAS QRIBFT specification: without and with an amount
        assertThat(VietQr.crc("00020101021138570010A00000072701270006970403011300110123456780208QRIBFTTA"
                + "53037045802VN6304")).isEqualTo(0x9E6F);
        assertThat(VietQr.crc("00020101021238570010A00000072701270006970403011300110123456780208QRIBFTTA"
                + "530370454061800005802VN62340107NPS68690819thanh toan don hang6304")).isEqualTo(0x2E2E);
    }

    @Test
    void aPaymentCodeHasTheAccountTheAmountAndTheInvoice() {
        String text = VietQr.of("970403", "0011012345678", BigDecimal.valueOf(180_000), "HP01270002");
        assertThat(text).startsWith("00020101021238570010A00000072701270006970403011300110123456780208QRIBFTTA"
                + "530370454061800005802VN62140810HP012700026304");
        assertThat(text.substring(text.length() - 4)).isEqualTo("%04X".formatted(
                VietQr.crc(text.substring(0, text.length() - 4))));
        assertThat(StandardCharsets.US_ASCII.newEncoder().canEncode(text)).isTrue();
    }
}
