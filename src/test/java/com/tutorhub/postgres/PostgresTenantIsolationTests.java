package com.tutorhub.postgres;

import com.tutorhub.organization.TenantIsolationTests;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import org.junit.jupiter.api.AfterAll;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Same tests on a real PostgreSQL: checks the migrations, entity mapping and constraints used in production. */
@ActiveProfiles("postgres")
@DirtiesContext
class PostgresTenantIsolationTests extends TenantIsolationTests {

    private static EmbeddedPostgres postgres;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        postgres = EmbeddedPostgres.start();
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("app.security.jwt-secret", () -> "test-only-secret-that-is-longer-than-32-bytes");
    }

    @AfterAll
    static void stop() throws IOException {
        postgres.close();
    }
}
