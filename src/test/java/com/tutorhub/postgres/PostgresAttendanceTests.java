package com.tutorhub.postgres;

import com.tutorhub.schedule.AttendanceTests;
import com.tutorhub.support.PostgresTest;

/** Competing saves rely on row locks, so they are checked on the production database too. */
@PostgresTest
class PostgresAttendanceTests extends AttendanceTests {
}
