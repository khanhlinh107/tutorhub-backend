package com.tutorhub.postgres;

import com.tutorhub.organization.TenantIsolationTests;
import com.tutorhub.support.PostgresTest;

/** Same tests on a real PostgreSQL: checks the migrations, entity mapping and constraints used in production. */
@PostgresTest
class PostgresTenantIsolationTests extends TenantIsolationTests {
}
