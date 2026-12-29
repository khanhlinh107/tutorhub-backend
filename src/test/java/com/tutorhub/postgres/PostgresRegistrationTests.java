package com.tutorhub.postgres;

import com.tutorhub.registration.RegistrationTests;
import com.tutorhub.support.PostgresTest;

/** The same checks as {@link RegistrationTests} on the database used in production. */
@PostgresTest
class PostgresRegistrationTests extends RegistrationTests {
}
