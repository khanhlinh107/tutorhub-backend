package com.tutorhub.tuition.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InvoiceCodeTests {

    @Test
    void codesNameTheMonthAndCount() {
        assertThat(InvoiceCode.of(YearMonth.of(2027, 1), 2)).isEqualTo("HP01270002");
        assertThat(InvoiceCode.of(YearMonth.of(2026, 12), 12_345)).isEqualTo("HP122612345");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "HP01270002",
            "hp01270002 diep",
            "HP 01270002",
            "MBVCB.4821.HP01270002.PHAM VAN HAI chuyen tien.CT tu 0123",
            "CKHP01270002NGOC DIEP",
            "HP01270002, HP01270002",
            "hoc phi HP-01270002"
    })
    void aCodeIsFoundHoweverTheBankWritesIt(String content) {
        assertThat(InvoiceCode.findIn(content)).containsExactly("HP01270002");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "chuyen tien hoc cho con", "HP 0127", "01270002", "HP012700"})
    void otherTextsHaveNoCode(String content) {
        assertThat(InvoiceCode.findIn(content)).isEmpty();
    }

    @Test
    void everyDifferentCodeCounts() {
        assertThat(InvoiceCode.findIn("HP01270002 va hp01270004")).containsExactly("HP01270002", "HP01270004");
    }
}
