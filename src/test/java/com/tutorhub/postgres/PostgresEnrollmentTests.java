package com.tutorhub.postgres;

import com.tutorhub.studyclass.EnrollmentTests;
import com.tutorhub.support.PostgresTest;

/** Row locks and constraints behave differently per database, so capacity and history are checked here too. */
@PostgresTest
class PostgresEnrollmentTests extends EnrollmentTests {
}
