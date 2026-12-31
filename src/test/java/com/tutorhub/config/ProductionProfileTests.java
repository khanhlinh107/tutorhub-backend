package com.tutorhub.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.common.time.BusinessTime;
import com.tutorhub.demo.DemoData;
import com.tutorhub.support.PostgresTest;
import com.tutorhub.support.TestSupportConfig;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Runs the prod profile as it runs behind an HTTPS proxy: a real port, PostgreSQL, the website and sample data. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "APP_FRONTEND_URL=https://tutorhub.example", "APP_MAIL_MODE=log", "DB_USERNAME=set-by-the-initializer",
        "DB_PASSWORD=set-by-the-initializer", "APP_DEMO_PASSWORD=" + ProductionProfileTests.PASSWORD})
@ActiveProfiles("prod")
@ContextConfiguration(initializers = PostgresTest.Server.class)
@Import(TestSupportConfig.class)
class ProductionProfileTests {

    static final String PASSWORD = "mat-khau-mau-123";
    private static final String INDEX = "<!doctype html><title>TutorHub</title>" + " ".repeat(3000);

    @TempDir
    private static Path website;
    @TempDir
    private static Path uploads;

    @LocalServerPort
    private int port;
    @Autowired
    private JsonMapper mapper;
    @Autowired
    private DemoData demoData;

    private final HttpClient http = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void website(DynamicPropertyRegistry registry) throws IOException {
        Files.writeString(website.resolve("index.html"), INDEX);
        Files.createDirectory(website.resolve("assets"));
        Files.writeString(website.resolve("assets/app-1a2b.js"), "console.log('TutorHub')");
        registry.add("app.web-dir", website::toString);
        registry.add("app.files.dir", uploads::toString);
    }

    @Test
    void everyPageAddressOpensTheWebsite() throws Exception {
        for (String path : new String[] {"/", "/index.html", "/classes/123/attendance", "/enroll/trung-tam"}) {
            HttpResponse<String> page = send(get(path));
            assertThat(page.statusCode()).as(path).isEqualTo(200);
            assertThat(page.body()).isEqualTo(INDEX);
            assertThat(page.headers().firstValue("Content-Type")).hasValueSatisfying(t -> assertThat(t).startsWith("text/html"));
            assertThat(page.headers().firstValue("Cache-Control")).hasValue("no-cache");
            assertThat(page.headers().firstValue("Content-Security-Policy"))
                    .hasValueSatisfying(policy -> assertThat(policy).contains("default-src 'self'"));
        }
        HttpResponse<String> script = send(get("/assets/app-1a2b.js"));
        assertThat(script.headers().firstValue("Cache-Control"))
                .hasValueSatisfying(cache -> assertThat(cache).contains("immutable"));
        // An old file name must not be answered with a page
        assertThat(send(get("/assets/app-old.js")).statusCode()).isEqualTo(404);
        assertThat(send(get("/").header("Accept-Encoding", "gzip")).headers().firstValue("Content-Encoding"))
                .hasValue("gzip");
    }

    @Test
    void developmentToolsAndUnknownEndpointsAreClosed() throws Exception {
        assertThat(send(get("/v3/api-docs")).body()).isEqualTo(INDEX);
        assertThat(send(get("/swagger-ui.html")).body()).isEqualTo(INDEX);
        assertThat(send(get("/h2-console")).body()).isEqualTo(INDEX);
        assertThat(send(get("/api/does-not-exist")).statusCode()).isEqualTo(401);
        assertThat(send(get("/actuator/env")).statusCode()).isEqualTo(401);
        assertThat(send(request("/classes").POST(HttpRequest.BodyPublishers.noBody())).statusCode()).isEqualTo(401);
        assertThat(send(get("/actuator/health")).body()).contains("\"UP\"").doesNotContain("PostgreSQL");
        assertThat(send(get("/actuator/health/readiness")).statusCode()).isEqualTo(200);
    }

    @Test
    void theProxyTellsTheSchemeAndTheClientAddress() throws Exception {
        HttpResponse<String> secure = send(get("/api/health").header("X-Forwarded-Proto", "https"));
        assertThat(secure.headers().firstValue("Strict-Transport-Security")).isPresent();

        // One visitor using up the limit does not lock out the others behind the same proxy
        Map<String, String> unknown = Map.of("email", "nobody@example.com");
        int last = 0;
        for (int i = 0; i < 100 && last != 429; i++) {
            last = send(post("/api/auth/forgot-password", unknown).header("X-Forwarded-For", "203.0.113.1")).statusCode();
        }
        assertThat(last).isEqualTo(429);
        assertThat(send(post("/api/auth/forgot-password", unknown).header("X-Forwarded-For", "203.0.113.2")).statusCode())
                .isEqualTo(202);
    }

    @Test
    void sampleAccountsWorkAndSurviveARestart() throws Exception {
        demoData.run(null);
        String owner = login(DemoData.OWNER);
        JsonNode classes = json(get("/api/classes").header("Authorization", owner));
        assertThat(classes).extracting(c -> c.path("name").asString()).containsExactlyInAnyOrder("Toán 9A", "Anh 8", "Văn 7");
        for (JsonNode studyClass : classes) {
            JsonNode month = json(get("/api/classes/%s/attendance?month=%s".formatted(studyClass.path("id").asString(),
                    YearMonth.now(BusinessTime.ZONE).minusMonths(1))).header("Authorization", owner));
            assertThat(month.path("lessons")).isNotEmpty()
                    .allSatisfy(lesson -> assertThat(lesson.path("status").asString()).isIn("HELD", "CANCELLED"));
        }
        JsonNode invoices = json(get("/api/invoices?month=" + YearMonth.now(BusinessTime.ZONE).minusMonths(1))
                .header("Authorization", owner));
        assertThat(invoices.at("/summary/issued").asInt()).isEqualTo(38); // one per student and class
        for (String state : List.of("PAID", "PARTIAL", "UNPAID")) {
            assertThat(invoices.at("/counts/" + state).asInt()).as(state).isPositive();
        }
        // Transfers for the owner to decide on, and one whose notification got lost
        JsonNode transfers = json(get("/api/payments/reconciliation").header("Authorization", owner));
        assertThat(transfers.at("/counts/PENDING").asInt()).isEqualTo(2);
        assertThat(transfers.at("/counts/MATCHED").asInt()).isGreaterThan(10);
        assertThat(transfers.at("/items/0/invoice/state").asString()).isEqualTo("UNPAID");
        assertThat(transfers.at("/items/0/invoice/remaining").asInt()).isNotEqualTo(transfers.at("/items/0/amount").asInt());
        assertThat(transfers.at("/items/1/invoice").isNull()).isTrue();
        JsonNode found = json(post("/api/payments/reconciliation/sync", Map.of()).header("Authorization", owner));
        assertThat(found.path("received").asInt()).isEqualTo(1);
        assertThat(found.path("matched").asInt()).isEqualTo(1);
        assertThat(json(get("/api/classes").header("Authorization", login(DemoData.TEACHER)))).hasSize(1);
        assertThat(json(get("/api/students").header("Authorization", login(DemoData.PARENT))).path("items")).hasSize(2);
        assertThat(json(get("/api/students").header("Authorization", login(DemoData.STUDENT))).path("items")).hasSize(1);
    }

    @Test
    void sampleHomeworkIsThereInEveryState() throws Exception {
        String teacher = login(DemoData.TEACHER);
        JsonNode open = json(get("/api/assignments?status=PUBLISHED").header("Authorization", teacher));
        assertThat(open.path("drafts").asInt()).isEqualTo(1);
        assertThat(open.path("closed").asInt()).isEqualTo(1);
        assertThat(open.path("items")).extracting(a -> a.path("overdue").asBoolean()).containsExactly(true, false);
        assertThat(open.at("/items/0/submitted").asInt()).isEqualTo(16);
        assertThat(open.at("/items/0/ungraded").asInt()).isEqualTo(9);

        String student = login(DemoData.STUDENT);
        String own = "/api/students/" + json(get("/api/students").header("Authorization", student))
                .at("/items/0/id").asString();
        JsonNode homework = json(get(own + "/assignments").header("Authorization", student));
        assertThat(homework).extracting(a -> a.path("state").asString()).containsExactly("TODO", "SUBMITTED", "GRADED");
        JsonNode handedIn = json(get(own + "/assignments/" + homework.at("/1/id").asString())
                .header("Authorization", student));
        for (JsonNode file : List.of(handedIn.at("/files/0"), handedIn.at("/work/files/1"),
                json(get(own + "/materials").header("Authorization", student)).at("/items/0/file"))) {
            HttpResponse<byte[]> content = http.send(get("/api/files/" + file.path("id").asString() + "/download")
                    .header("Authorization", student).build(), HttpResponse.BodyHandlers.ofByteArray());
            assertThat(content.statusCode()).isEqualTo(200);
            assertThat(content.body()).hasSize(file.path("size").asInt()).hasSizeGreaterThan(10_000);
        }
        // The prod profile keeps files on the disk
        try (Stream<Path> kept = Files.list(uploads)) {
            assertThat(kept.count()).isGreaterThan(10);
        }
    }

    private String login(String email) throws Exception {
        HttpResponse<String> response = send(post("/api/auth/login", Map.of("email", email, "password", PASSWORD)));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.headers().firstValue("Set-Cookie"))
                .hasValueSatisfying(cookie -> assertThat(cookie).contains("Secure", "HttpOnly", "SameSite=Strict"));
        return "Bearer " + mapper.readTree(response.body()).path("accessToken").asString();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private HttpRequest.Builder get(String path) {
        return request(path).GET();
    }

    private HttpRequest.Builder post(String path, Object body) {
        return request(path).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
    }

    private JsonNode json(HttpRequest.Builder request) throws Exception {
        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return mapper.readTree(response.body());
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
