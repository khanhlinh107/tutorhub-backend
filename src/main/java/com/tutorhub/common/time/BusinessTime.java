package com.tutorhub.common.time;

import java.time.LocalDate;
import java.time.ZoneId;

/** Class dates and billing periods follow Vietnam time, whatever the server's time zone is. */
public final class BusinessTime {

    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private BusinessTime() {
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }
}
