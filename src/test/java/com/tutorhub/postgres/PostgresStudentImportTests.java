package com.tutorhub.postgres;

import com.tutorhub.student.StudentImportTests;
import com.tutorhub.support.PostgresTest;

/** The same checks as {@link StudentImportTests} on the database used in production. */
@PostgresTest
class PostgresStudentImportTests extends StudentImportTests {
}
