package com.tutorhub.postgres;

import com.tutorhub.support.PostgresTest;
import com.tutorhub.tuition.PaymentTests;

/** Competing payments rely on row locks, so they are checked on the production database too. */
@PostgresTest
class PostgresPaymentTests extends PaymentTests {
}
