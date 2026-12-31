package com.tutorhub.postgres;

import com.tutorhub.support.PostgresTest;
import com.tutorhub.tuition.InvoiceTests;

/** Money: queries with date arithmetic and competing batches are checked on the production database too. */
@PostgresTest
class PostgresInvoiceTests extends InvoiceTests {
}
