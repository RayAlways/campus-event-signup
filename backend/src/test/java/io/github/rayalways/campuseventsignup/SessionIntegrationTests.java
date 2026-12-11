package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.web.Responses;
import jakarta.servlet.http.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.system.*;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "server.servlet.session.timeout=2s")
@Import(SessionIntegrationTests.SessionFixture.class)
@ExtendWith(OutputCaptureExtension.class)
class SessionIntegrationTests {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired ProtectedWrite writes;
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        RegistrationIntegrationTests.database(properties);
    }

    @Test void realRegistrationLoginRotatesSessionAndRestoresOnlyTheSessionIdentity() throws Exception {
        Browser browser = new Browser();
        browser.csrf();
        String beforeCookie = browser.cookie(), beforeToken = browser.token;
        String username = name(), password = "  原密码🌱 untouched  ";
        var registered = browser.register(username, password);
        assertEquals(201, registered.statusCode());
        error(browser.get("/api/auth/me"), 401, "UNAUTHENTICATED");
        var loggedIn = browser.login(" 　" + username.toUpperCase(Locale.ROOT) + "  ", password);
        assertEquals(200, loggedIn.statusCode());
        JsonNode expected = data(registered);
        assertEquals(expected, data(loggedIn));
        assertEquals(Set.of("userId", "username", "nickname"), expected.propertyNames());
        assertTrue(expected.get("userId").isTextual());
        assertNotEquals(beforeCookie, browser.cookie());
        assertEquals(expected, data(browser.get("/api/auth/me?userId=999&role=ADMIN")));
        error(new Browser(beforeCookie).get("/api/auth/me"), 401, "UNAUTHENTICATED");
        int before = writes.count.get();
        browser.token = beforeToken;
        error(browser.post("/api/_test/protected-write", "", "application/x-www-form-urlencoded"), 403, "CSRF_INVALID");
        assertEquals(before, writes.count.get());
        browser.csrf();
        assertNotEquals(beforeToken, browser.token);
        assertEquals(200, browser.post("/api/_test/protected-write", "", "application/x-www-form-urlencoded").statusCode());
        assertEquals(before + 1, writes.count.get());
    }

    @Test void invalidCredentialsHaveIdenticalErrorsAndShortWrongPasswordsAreNotRegistrationValidation() throws Exception {
        Browser browser = registered("valid-password_123");
        String username = browser.username;
        var missing = browser.login(name(), "x");
        var wrong = browser.login(username, "x");
        error(missing, 401, "INVALID_CREDENTIALS"); error(wrong, 401, "INVALID_CREDENTIALS");
        assertEquals(json.readTree(missing.body()).get("error"), json.readTree(wrong.body()).get("error"));
        error(browser.get("/api/auth/me"), 401, "UNAUTHENTICATED");
        assertEquals(200, browser.login(username, "valid-password_123").statusCode());
    }

    @Test void inputBoundariesAreFieldErrorsAndCredentialsMustBeInFormBody() throws Exception {
        Browser browser = registered("a".repeat(72));
        for (String username : List.of("", "  ", "ab", "a".repeat(33), "invalid-name", "用户")) {
            field(browser.login(username, "x"), "username");
        }
        for (String password : List.of("", " 　  ", "a".repeat(73), "中".repeat(25), "🌱".repeat(19))) {
            field(browser.login(browser.username, password), "password");
        }
        field(browser.post("/api/auth/login", "username=" + browser.username, "application/x-www-form-urlencoded"), "password");
        field(browser.post("/api/auth/login?username=" + browser.username + "&password=" + "a".repeat(72), "", "application/x-www-form-urlencoded"), "username");
        assertEquals(200, browser.login(browser.username, "a".repeat(72)).statusCode());
    }

    @Test void loginAndLogoutRequireCurrentCsrfAndGetNeverLogsOut() throws Exception {
        Browser browser = registered("password_123");
        String token = browser.token;
        for (String invalid : Arrays.asList(null, "forged-token")) {
            browser.token = invalid;
            error(browser.login(browser.username, "password_123"), 403, "CSRF_INVALID");
            error(browser.get("/api/auth/me"), 401, "UNAUTHENTICATED");
        }
        Browser other = new Browser(); other.csrf(); other.token = token;
        error(other.login(browser.username, "password_123"), 403, "CSRF_INVALID");
        browser.token = token;
        assertEquals(200, browser.login(browser.username, "password_123").statusCode());
        browser.csrf(); token = browser.token;
        for (String invalid : Arrays.asList(null, "forged-token")) {
            browser.token = invalid;
            error(browser.post("/api/auth/logout", "", "application/x-www-form-urlencoded"), 403, "CSRF_INVALID");
            assertEquals(200, browser.get("/api/auth/me").statusCode());
        }
        error(browser.get("/api/auth/logout"), 405, "METHOD_NOT_ALLOWED");
        assertEquals(200, browser.get("/api/auth/me").statusCode());
        browser.token = token;
        assertEquals(200, browser.post("/api/auth/logout", "", "application/x-www-form-urlencoded").statusCode());
    }

    @Test void logoutInvalidatesOldCookieAndProtectedWriteRejectsAnonymousIdentitySeparately() throws Exception {
        Browser browser = registered("password_123");
        assertEquals(200, browser.login(browser.username, "password_123").statusCode()); browser.csrf();
        String cookie = browser.cookie(), token = browser.token;
        int before = writes.count.get();
        var logout = browser.post("/api/auth/logout", "", "application/x-www-form-urlencoded");
        assertEquals(200, logout.statusCode()); assertFalse(data(logout).get("authenticated").asBoolean());
        Browser replay = new Browser(cookie); replay.token = token;
        error(replay.get("/api/auth/me"), 401, "UNAUTHENTICATED");
        error(replay.post("/api/_test/protected-write", "", "application/x-www-form-urlencoded"), 403, "CSRF_INVALID");
        browser.csrf();
        browser.token = token;
        error(browser.login(browser.username, "password_123"), 403, "CSRF_INVALID");
        browser.csrf();
        error(browser.post("/api/_test/protected-write", "", "application/x-www-form-urlencoded"), 401, "UNAUTHENTICATED");
        assertEquals(before, writes.count.get());
        assertEquals(200, browser.login(browser.username, "password_123").statusCode());
    }

    @Test void realIdleExpiryRejectsSavedCredentialsWithoutChangingTheAccount() throws Exception {
        Browser browser = registered("original-password_123");
        List<Map<String,Object>> original = account(browser.username);
        assertEquals(200, browser.login(browser.username, "original-password_123").statusCode()); browser.csrf();
        String cookie = browser.cookie(), token = browser.token;
        int before = writes.count.get();
        Thread.sleep(2300);
        error(browser.get("/api/auth/me"), 401, "UNAUTHENTICATED");
        Browser replay = new Browser(cookie); replay.token = token;
        error(replay.post("/api/_test/protected-write", "", "application/x-www-form-urlencoded"), 403, "CSRF_INVALID");
        assertEquals(before, writes.count.get());
        assertEquals(original, account(browser.username));
        browser.csrf();
        assertEquals(200, browser.login(browser.username, "original-password_123").statusCode());
        assertEquals(original, account(browser.username));
    }

    @Test void responsesLogsAndAccountRowsPreserveBoundaries(CapturedOutput output) throws Exception {
        String secret = "Unique_session_secret_123";
        String failedSecret = "Unique_failed_login_secret_456";
        Browser browser = registered(secret);
        List<Map<String,Object>> original = account(browser.username);
        String hash = (String)original.getFirst().get("password_hash");
        List<HttpResponse<String>> responses = new ArrayList<>();
        responses.add(browser.login(browser.username, failedSecret));
        responses.add(browser.login(browser.username, secret));
        browser.csrf(); String token = browser.token, cookie = browser.cookie();
        responses.add(browser.get("/api/auth/me"));
        browser.token = "forged"; responses.add(browser.post("/api/auth/logout", "", "application/x-www-form-urlencoded"));
        browser.token = token; responses.add(browser.post("/api/auth/logout", "", "application/x-www-form-urlencoded"));
        String sessionId = HttpCookie.parse(cookie).getFirst().getValue();
        List<String> hiddenValues = List.of(secret, failedSecret, hash, token, sessionId);
        for (var response : responses) {
            for (String hidden : hiddenValues)
                assertFalse(response.body().contains(hidden), "Response disclosed authentication material");
            assertNotNull(json.readTree(response.body()).get("requestId"));
            assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
        }
        for (String hidden : hiddenValues)
            assertFalse(output.getAll().contains(hidden), "Application log disclosed authentication material");
        assertEquals(original, account(browser.username));
        assertEquals(Set.of("users", "activities", "command_receipts", "participation_slots", "registration_attempts",
            "flyway_schema_history", "exit_requests", "activity_changes", "notifications"), new HashSet<>(jdbc.queryForList("SHOW TABLES", String.class)));
        error(browser.get("/api/not-a-session-endpoint"), 404, "NOT_FOUND");
        assertEquals(200, browser.get("/login").statusCode());
    }

    Browser registered(String password) throws Exception {
        Browser browser = new Browser(); browser.csrf(); browser.username = name();
        assertEquals(201, browser.register(browser.username, password).statusCode()); return browser;
    }
    String name() { return "s_" + UUID.randomUUID().toString().replace("-", "").substring(0,20); }
    List<Map<String,Object>> account(String username) { return jdbc.queryForList("SELECT user_id,username,nickname,password_hash FROM users WHERE username=?", username); }
    JsonNode data(HttpResponse<String> response) { assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow()); return json.readTree(response.body()).get("data"); }
    void error(HttpResponse<String> response, int status, String code) {
        assertEquals(status, response.statusCode(), response.body());
        assertEquals(code, json.readTree(response.body()).get("error").get("code").asText());
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
    }
    void field(HttpResponse<String> response, String field) { error(response,400,"VALIDATION_ERROR"); assertNotNull(json.readTree(response.body()).get("error").get("details").get("fields").get(field)); }
    String encoded(String text) { return URLEncoder.encode(text, StandardCharsets.UTF_8); }
    class Browser {
        String token, username;
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(5)).build();
        Browser() {}
        Browser(String cookie) { var saved = HttpCookie.parse(cookie).getFirst(); saved.setPath("/"); cookies.getCookieStore().add(URI.create("http://127.0.0.1:" + port),saved); }
        String cookie() { return cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("JSESSIONID")).findFirst().orElseThrow().toString(); }
        HttpResponse<String> get(String path) throws Exception { return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofString()); }
        void csrf() throws Exception { var response=get("/api/auth/csrf"); assertEquals(200,response.statusCode()); token=data(response).get("token").asText(); }
        HttpResponse<String> register(String username,String password) throws Exception { return post("/api/auth/register",json.writeValueAsString(Map.of("username",username,"nickname","会话同学🌱","password",password)),"application/json"); }
        HttpResponse<String> login(String username,String password) throws Exception { return post("/api/auth/login","username="+encoded(username)+"&password="+encoded(password),"application/x-www-form-urlencoded"); }
        HttpResponse<String> post(String path,String body,String type) throws Exception {
            var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10)).header("Content-Type",type);
            if(token!=null)request.header("X-CSRF-TOKEN",token);
            return client.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        }
    }
    @TestConfiguration static class SessionFixture {
        @Bean ProtectedWrite protectedWrite() { return new ProtectedWrite(); }
        // Tomcat's server timeout configuration is minute-based; a test-only listener gives deterministic seconds.
        @Bean ServletListenerRegistrationBean<HttpSessionListener> shortIdleSessions() {
            return new ServletListenerRegistrationBean<>(new HttpSessionListener() {
                @Override public void sessionCreated(HttpSessionEvent event) { event.getSession().setMaxInactiveInterval(2); }
            });
        }
    }
    @RestController static class ProtectedWrite {
        final AtomicInteger count = new AtomicInteger();
        @PostMapping("/api/_test/protected-write") Map<String,Object> write(HttpServletRequest request) {
            return Responses.success(Map.of("executions",count.incrementAndGet()),request);
        }
    }
}
