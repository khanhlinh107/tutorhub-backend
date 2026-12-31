package com.tutorhub.tuition.service;

import java.time.YearMonth;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Codes look like HP01270002: month, year and a running number. Families write them into the bank transfer. */
final class InvoiceCode {

    /** Banks and people change the case and add a space or a sign after the letters. */
    private static final Pattern IN_TEXT = Pattern.compile("HP[\\s.:_-]?(\\d{8,})", Pattern.CASE_INSENSITIVE);

    private InvoiceCode() {
    }

    static String of(YearMonth month, int number) {
        return "HP%02d%02d%04d".formatted(month.getMonthValue(), month.getYear() % 100, number);
    }

    /** Every different code in the text, in order. */
    static Set<String> findIn(String text) {
        Set<String> codes = new LinkedHashSet<>();
        for (Matcher m = IN_TEXT.matcher(text); m.find();) {
            codes.add("HP" + m.group(1));
        }
        return codes;
    }
}
