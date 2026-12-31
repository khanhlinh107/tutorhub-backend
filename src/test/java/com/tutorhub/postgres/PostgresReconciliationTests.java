package com.tutorhub.postgres;

import com.tutorhub.support.PostgresTest;
import com.tutorhub.tuition.ReconciliationTests;

/** Repeated notifications at the same moment rely on row locks, so they are checked on the production database too. */
@PostgresTest
class PostgresReconciliationTests extends ReconciliationTests {
}
