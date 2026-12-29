package com.tutorhub.support;

import com.tutorhub.auth.controller.AuthController;
import com.tutorhub.auth.entity.User;
import com.tutorhub.auth.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntFunction;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Drives the real HTTP layer, security filters and database. Each request gets its own client IP for rate limits. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestSupportConfig.class)
public abstract class ApiTestSupport {

    protected static final String PASSWORD = "mat-khau-123";

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JsonMapper mapper;
    @Autowired
    protected TestSupportConfig.Inbox inbox;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    private UserRepository users;
    @Autowired
    private PasswordEncoder encoder;

    protected record Result(int status, JsonNode body, Cookie refreshCookie) {

        public String code() {
            return body.path("code").asString();
        }
    }

    protected record Account(String email, String token, Cookie cookie, UUID orgId, UUID membershipId) {
    }

    protected Result call(HttpMethod method, String path, String token, Object body, Cookie... cookies) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String ip = "10.%d.%d.%d".formatted(random.nextInt(256), random.nextInt(256), random.nextInt(256));
        return callFrom(ip, method, path, token, body, cookies);
    }

    protected Result callFrom(String ip, HttpMethod method, String path, String token, Object body, Cookie... cookies) {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, path).with(r -> {
            r.setRemoteAddr(ip);
            return r;
        });
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        }
        return perform(request, token, cookies);
    }

    protected Result upload(String path, String token, byte[] file) {
        return perform(MockMvcRequestBuilders.multipart(path)
                .file(new MockMultipartFile("file", "hoc-sinh.xlsx", null, file)), token);
    }

    protected Result perform(AbstractMockHttpServletRequestBuilder<?> request, String token, Cookie... cookies) {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (cookies.length > 0) {
            request.cookie(cookies);
        }
        try {
            MockHttpServletResponse response = mvc.perform(request).andReturn().getResponse();
            String text = response.getContentAsString();
            return new Result(response.getStatus(),
                    text.isEmpty() ? mapper.createObjectNode() : mapper.readTree(text),
                    response.getCookie(AuthController.REFRESH_COOKIE));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    protected Result get(String path, String token) {
        return call(HttpMethod.GET, path, token, null);
    }

    protected Result post(String path, String token, Object body, Cookie... cookies) {
        return call(HttpMethod.POST, path, token, body, cookies);
    }

    protected Result patch(String path, String token, Object body) {
        return call(HttpMethod.PATCH, path, token, body);
    }

    protected static String newEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    protected Result register(String email, String orgName) {
        return post("/api/auth/register", null, Map.of("fullName", "Nguyễn Văn Thử", "email", email,
                "password", PASSWORD, "organizationName", orgName));
    }

    protected Account login(String email, String password) {
        Result result = post("/api/auth/login", null, Map.of("email", email, "password", password));
        if (result.status() != 200) {
            throw new AssertionError("Login failed: " + result);
        }
        String token = result.body().path("accessToken").asString();
        JsonNode me = get("/api/users/me", token).body();
        return new Account(email, token, result.refreshCookie(), uuid(me.path("organization").path("id")),
                uuid(me.path("membershipId")));
    }

    /** Registered, verified and logged-in owner on the Free plan. */
    protected Account owner(String orgName) {
        String email = newEmail("owner");
        register(email, orgName);
        post("/api/auth/verify-email", null, Map.of("token", inbox.token(email, 1)));
        return login(email, PASSWORD);
    }

    /** Owner of a center on the Business plan. */
    protected Account centerOwner(String orgName, Account admin) {
        Account owner = owner(orgName);
        activate(admin, owner, "BUSINESS");
        expect(200, patch("/api/organization", owner.token(), Map.of("model", "CENTER")));
        return owner;
    }

    protected Account superAdmin() {
        String email = newEmail("admin");
        users.save(User.superAdmin(email, encoder.encode(PASSWORD), "Admin"));
        return login(email, PASSWORD);
    }

    protected Account teacherOf(Account owner) {
        String email = newEmail("teacher");
        expect(201, post("/api/teachers/invitations", owner.token(), Map.of("email", email)));
        expect(204, post("/api/auth/invitations/accept", null, Map.of("token", inbox.token(email, 1),
                "fullName", "Trần Thị Giáo Viên", "password", PASSWORD)));
        return login(email, PASSWORD);
    }

    protected UUID createStudent(Account owner, String fullName) {
        return uuid(expect(201, post("/api/students", owner.token(), Map.of("fullName", fullName))).body().path("id"));
    }

    protected UUID createClass(Account owner, String name, int capacity) {
        return uuid(expect(201, post("/api/classes", owner.token(), Map.of("details", details(name, capacity))))
                .body().path("id"));
    }

    protected static Map<String, Object> details(String name, int capacity) {
        return Map.of("name", name, "subject", "Toán", "capacity", capacity);
    }

    protected Result enroll(Account owner, UUID classId, UUID studentId) {
        return post("/api/classes/" + classId + "/enrollments", owner.token(), Map.of("studentId", studentId));
    }

    protected static Result expectCode(int status, String code, Result result) {
        if (!code.equals(expect(status, result).code())) {
            throw new AssertionError("Expected " + code + " but got " + result);
        }
        return result;
    }

    protected static Result expect(int status, Result result) {
        if (result.status() != status) {
            throw new AssertionError("Expected HTTP " + status + " but got " + result);
        }
        return result;
    }

    protected void activate(Account admin, Account owner, String plan) {
        expect(201, post("/api/admin/organizations/" + owner.orgId() + "/subscriptions", admin.token(),
                Map.of("plan", plan, "months", 1)));
    }

    /** Starts every call at the same moment, so they really compete. */
    protected static List<Result> together(int count, IntFunction<Result> action) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(count)) {
            List<Future<Result>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return action.apply(index);
                }));
            }
            start.countDown();
            List<Result> results = new ArrayList<>();
            for (Future<Result> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }

    protected static UUID uuid(JsonNode node) {
        return node.isMissingNode() || node.isNull() ? null : UUID.fromString(node.asString());
    }
}
