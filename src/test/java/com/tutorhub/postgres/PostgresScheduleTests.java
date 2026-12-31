package com.tutorhub.postgres;

import com.tutorhub.schedule.ScheduleTests;
import com.tutorhub.support.PostgresTest;

/** Row locks decide who gets a room, and deleting lessons before the overlap check depends on the database. */
@PostgresTest
class PostgresScheduleTests extends ScheduleTests {
}
