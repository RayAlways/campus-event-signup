package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.identity.User;
import io.github.rayalways.campuseventsignup.identity.UserRepository;
import io.github.rayalways.campuseventsignup.infrastructure.JdbcUserRepository;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(RegistrationIntegrationTests.FailureFixture.class)
@ExtendWith(OutputCaptureExtension.class)
class RegistrationIntegrationTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        String url = Objects.requireNonNull(System.getenv("CAMPUS_TEST_DB_URL"), "Use scripts/app.ps1 -Action Test");
        if (!url.matches("jdbc:mysql://127\\.0\\.0\\.1:3307/campus_event_test(?:\\?.*)?")) {
            throw new IllegalStateException("Integration tests require the isolated local campus_event_test database");
        }
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.username", () -> System.getenv("CAMPUS_TEST_DB_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("CAMPUS_TEST_DB_PASSWORD"));
        // 缓存的测试上下文按需连接，避免所有连接池同时预占独立 MySQL 的连接额度。
        properties.add("spring.datasource.hikari.minimum-idle", () -> 0);
    }

    @Test
    void successPersistsNormalizedUserWithUnmodifiedBcryptPasswordAndNoAuthentication() throws Exception {
        Browser browser = new Browser();
        browser.csrf();
        String name = name();
        String password = "  untouched secret  ";
        HttpResponse<String> response = browser.register(Map.of("username", " " + name.toUpperCase(Locale.ROOT) + " ",
            "nickname", "  同学🌱  ", "password", password, "role", "ADMIN", "admin", true));
        assertEquals(201, response.statusCode());
        JsonNode body = json.readTree(response.body());
        assertTrue(body.get("data").get("userId").isTextual());
        assertEquals(name, body.get("data").get("username").asText());
        assertEquals("同学🌱", body.get("data").get("nickname").asText());
        assertEquals(Set.of("userId", "username", "nickname"), body.get("data").propertyNames());
        assertNotNull(body.get("requestId"));
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
        String hash = hash(name);
        assertTrue(hash.startsWith("$2"));
        assertTrue(encoder.matches(password, hash));
        assertFalse(encoder.matches(password.strip(), hash));
        assertFalse(encoder.matches("wrong-password", hash));
        assertFalse(response.body().contains(password));
        assertFalse(response.body().contains(hash));
        assertEquals("false", browser.get("/api/_test/authenticated").body());
    }

    @Test
    void everyFieldBoundaryUsesCodePointsAndUtf8BytesWithoutPartialWrites() throws Exception {
        Browser browser = new Browser(); browser.csrf();
        List<Map<String, Object>> invalid = new ArrayList<>();
        invalid.add(Map.of());
        for (Object username : List.of("", "   ", "ab", "a".repeat(33), "用户账号", "abc-xyz", 123))
            invalid.add(Map.of("username", username, "nickname", "同学", "password", "password_123"));
        for (Object nickname : List.of("", " \u3000\u00a0 ", "🌱".repeat(33), 123))
            invalid.add(Map.of("username", name(), "nickname", nickname, "password", "password_123"));
        for (Object password : List.of("", "        ", "\u3000".repeat(8), "1234567", "a".repeat(73), "中".repeat(25), "🌱".repeat(19), 123))
            invalid.add(Map.of("username", name(), "nickname", "同学", "password", password));
        invalid.add(Map.of("username", name(), "password", "password_123"));
        invalid.add(Map.of("username", name(), "nickname", "同学"));
        long before = count();
        for (Map<String, Object> input : invalid) {
            HttpResponse<String> response = browser.register(input);
            assertEquals(400, response.statusCode());
            JsonNode body = json.readTree(response.body());
            assertEquals("VALIDATION_ERROR", body.get("error").get("code").asText());
            assertTrue(body.get("error").get("details").get("fields").size() > 0);
        }
        assertEquals(before, count());
        for (String password : List.of("a".repeat(72), "中".repeat(24), "🌱".repeat(18), "🌱".repeat(8))) {
            String username = name();
            HttpResponse<String> response = browser.register(Map.of("username", username, "nickname", "🌱".repeat(32), "password", password));
            assertEquals(201, response.statusCode());
            assertTrue(encoder.matches(password, hash(username)));
        }
        assertEquals(201, browser.register(Map.of("username", "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 31),
            "nickname", "x", "password", "12345678")).statusCode());
        assertEquals(201, browser.register(Map.of("username", unusedThreeCharacterName(),
            "nickname", "x", "password", "12345678")).statusCode());
    }

    @Test
    void duplicateAndConcurrentDuplicateNeverOverwriteOriginal() throws Exception {
        Browser first = new Browser(); first.csrf();
        String username = name();
        assertEquals(201, first.register(payload(username)).statusCode());
        String originalHash = hash(username);
        assertError(first.register(Map.of("username", " " + username.toUpperCase(Locale.ROOT) + " ",
            "nickname", "覆盖尝试", "password", "replacement-password")), 409, "USERNAME_TAKEN");
        assertTrue(originalHash.equals(hash(username)), "A duplicate must retain the original hash");
        assertEquals("测试同学", jdbc.queryForObject("SELECT nickname FROM users WHERE username=?", String.class, username));
        String concurrent = name();
        Browser second = new Browser(); second.csrf();
        CountDownLatch ready = new CountDownLatch(2), release = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Callable<HttpResponse<String>> one = () -> { ready.countDown(); release.await(); return first.register(payload(concurrent)); };
            Callable<HttpResponse<String>> two = () -> { ready.countDown(); release.await(); return second.register(payload(" " + concurrent.toUpperCase(Locale.ROOT) + " ")); };
            Future<HttpResponse<String>> a = pool.submit(one), b = pool.submit(two);
            try {
                assertTrue(ready.await(10, TimeUnit.SECONDS));
            } finally {
                release.countDown();
            }
            List<HttpResponse<String>> responses = List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
            assertEquals(List.of(201, 409), responses.stream().map(HttpResponse::statusCode).sorted().toList());
            assertError(responses.stream().filter(response -> response.statusCode() == 409).findFirst().orElseThrow(), 409, "USERNAME_TAKEN");
        }
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE username=?", Integer.class, concurrent));
    }

    @Test
    void csrfIsSessionBoundCookieIsRestrictedAndApi404RemainsJson() throws Exception {
        Browser browser = new Browser();
        HttpResponse<String> csrf = browser.csrf();
        String cookie = csrf.headers().firstValue("Set-Cookie").orElseThrow();
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("SameSite=Lax"));
        assertFalse(cookie.contains("Secure"));
        assertEquals("no-store", csrf.headers().firstValue("Cache-Control").orElseThrow());
        long before = count();
        String valid = browser.token;
        browser.token = null;
        assertError(browser.register(payload(name())), 403, "CSRF_INVALID");
        browser.token = "forged-token";
        assertError(browser.register(payload(name())), 403, "CSRF_INVALID");
        Browser otherSession = new Browser(); otherSession.csrf(); otherSession.token = valid;
        assertError(otherSession.register(payload(name())), 403, "CSRF_INVALID");
        assertEquals(before, count());
        assertError(browser.get("/api/not-an-endpoint"), 404, "NOT_FOUND");
        assertEquals(200, browser.get("/register").statusCode());
        assertTrue(browser.get("/register").body().contains("id=\"app\""));
    }

    @Test
    void realDatabaseFailureRollsBackAndAllPathsKeepSecretsOutOfResponsesAndLogs(CapturedOutput output) throws Exception {
        Browser browser = new Browser(); browser.csrf();
        String secret = "UNIQUE_TEST_SECRET_1_1";
        String username = name();
        List<HttpResponse<String>> responses = new ArrayList<>();
        responses.add(browser.register(Map.of("username", username, "nickname", "测试", "password", secret)));
        responses.add(browser.register(Map.of("username", "!", "nickname", "测试", "password", secret)));
        responses.add(browser.register(Map.of("username", username, "nickname", "测试", "password", secret)));
        String failingName = "fail_" + name();
        long before = count();
        HttpResponse<String> failure = browser.register(Map.of("username", failingName, "nickname", "测试", "password", secret));
        responses.add(failure);
        assertError(failure, 503, "RETRYABLE_FAILURE");
        assertEquals(before, count());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE username=?", Integer.class, failingName));
        String hash = hash(username);
        for (HttpResponse<String> response : responses) {
            assertFalse(response.body().contains(secret), "A response disclosed the test password");
            assertFalse(response.body().contains(hash), "A response disclosed a password hash");
            assertFalse(response.body().contains("INSERT"));
            assertNotNull(json.readTree(response.body()).get("requestId"));
        }
        assertFalse(output.getAll().contains(secret), "Application output disclosed the test password");
        assertFalse(output.getAll().contains(hash), "Application output disclosed a password hash");
    }

    @Test
    void onlyExpectedTablesExistAndSchemaIsRealMysql() {
        assertTrue(jdbc.queryForObject("SELECT VERSION()", String.class).startsWith("8.4.13"));
        assertEquals(Set.of("users", "activities", "command_receipts", "participation_slots", "registration_attempts",
            "flyway_schema_history", "exit_requests", "activity_changes", "notifications"), new HashSet<>(jdbc.queryForList("SHOW TABLES", String.class)));
    }

    @Test
    void malformedBodiesAndLoneSurrogatesAreFieldErrorsWithoutWrites() throws Exception {
        Browser browser = new Browser(); browser.csrf();
        long before = count();
        for (String body : List.of("{", "[]", "\"text\"", "42", "null")) {
            assertFieldError(browser.raw(body, "application/json"), "request");
        }
        assertFieldError(browser.raw(json.writeValueAsString(payload(name())), "text/plain"), "request");
        for (String escaped : List.of("\\uD800", "\\uDC00", "\\uD800A")) {
            assertFieldError(browser.raw("{\"username\":\"" + name() + "\",\"nickname\":\"" + escaped +
                "\",\"password\":\"password_123\"}", "application/json"), "nickname");
            assertFieldError(browser.raw("{\"username\":\"" + name() + "\",\"nickname\":\"test\",\"password\":\"12345678" +
                escaped + "\"}", "application/json"), "password");
        }
        assertEquals(before, count());
    }

    @Test
    void methodNotAllowedIncludesSupportedMethods() throws Exception {
        Browser browser = new Browser();
        HttpResponse<String> response = browser.get("/api/auth/register");
        assertError(response, 405, "METHOD_NOT_ALLOWED");
        assertTrue(Arrays.stream(response.headers().firstValue("Allow").orElseThrow().split(","))
            .map(String::trim).anyMatch("POST"::equals));
    }

    private void assertFieldError(HttpResponse<String> response, String field) throws Exception {
        assertError(response, 400, "VALIDATION_ERROR");
        assertNotNull(json.readTree(response.body()).get("error").get("details").get("fields").get(field));
    }

    private String unusedThreeCharacterName() {
        Set<String> occupied = new HashSet<>(jdbc.queryForList(
            "SELECT username FROM users WHERE CHAR_LENGTH(username)=3", String.class));
        String alphabet = "0123456789abcdefghijklmnopqrstuvwxyz_";
        int radix = alphabet.length(), total = radix * radix * radix;
        int start = ThreadLocalRandom.current().nextInt(total);
        for (int offset = 0; offset < total; offset++) {
            int candidate = (start + offset) % total;
            String name = "" + alphabet.charAt(candidate / (radix * radix)) +
                alphabet.charAt(candidate / radix % radix) + alphabet.charAt(candidate % radix);
            if (!occupied.contains(name)) return name;
        }
        throw new AssertionError("No unused three-character username remains in the isolated test database");
    }

    private String name() { return "t_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20); }
    private Map<String, Object> payload(String username) { return Map.of("username", username, "nickname", "测试同学", "password", "test-password_123"); }
    private long count() { return jdbc.queryForObject("SELECT COUNT(*) FROM users", Long.class); }
    private String hash(String username) { return jdbc.queryForObject("SELECT password_hash FROM users WHERE username=?", String.class, username); }
    private void assertError(HttpResponse<String> response, int status, String code) throws Exception {
        assertEquals(status, response.statusCode());
        assertEquals(code, json.readTree(response.body()).get("error").get("code").asText());
    }

    class Browser {
        String token;
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(5)).build();
        HttpResponse<String> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
        }
        HttpResponse<String> csrf() throws Exception {
            HttpResponse<String> response = get("/api/auth/csrf");
            assertEquals(200, response.statusCode());
            token = json.readTree(response.body()).get("data").get("token").asText();
            assertEquals("X-CSRF-TOKEN", json.readTree(response.body()).get("data").get("headerName").asText());
            return response;
        }
        HttpResponse<String> register(Map<String, Object> payload) throws Exception {
            return raw(json.writeValueAsString(payload), "application/json");
        }
        HttpResponse<String> raw(String payload, String contentType) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/auth/register"))
                .header("Content-Type", contentType);
            if (token != null) request.header("X-CSRF-TOKEN", token);
            return client.send(request.POST(HttpRequest.BodyPublishers.ofString(payload)).build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    @TestConfiguration
    static class FailureFixture {
        @Bean @Primary UserRepository failureAwareRepository(JdbcUserRepository actual, JdbcTemplate jdbc) {
            return (username, nickname, hash) -> {
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive(), "User creation must be atomic");
                User user = actual.create(username, nickname, hash);
                // Real MySQL error after the insert proves transaction rollback, without changing schema or mocking JDBC.
                if (username.startsWith("fail_")) jdbc.execute("INSERT INTO story_1_1_nonexistent_table VALUES (1)");
                return user;
            };
        }
        @Bean @Primary PasswordEncoder encodingOutsideTransaction(@Qualifier("passwordEncoder") PasswordEncoder actual) {
            return new PasswordEncoder() {
                @Override public String encode(CharSequence password) {
                    assertFalse(TransactionSynchronizationManager.isActualTransactionActive(), "BCrypt must not hold a transaction connection");
                    return actual.encode(password);
                }
                @Override public boolean matches(CharSequence password, String hash) { return actual.matches(password, hash); }
            };
        }
        @Bean AuthenticationProbe authenticationProbe() { return new AuthenticationProbe(); }
    }
    @RestController
    static class AuthenticationProbe {
        @GetMapping("/api/_test/authenticated")
        String authenticated() {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            return Boolean.toString(auth != null && auth.isAuthenticated() && !auth.getName().equals("anonymousUser"));
        }
    }
}
