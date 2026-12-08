package io.github.rayalways.campuseventsignup;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ParameterizedPreparedStatementSetter;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(ActivityInformationIntegrationTests.FailureFixture.class)
class ActivityInformationIntegrationTests {
    private static final String DIRECT = "FIRST_COME_FIRST_SERVED";
    private static final String REVIEW = "APPROVAL_REQUIRED";
    private static final String INBOX = "/api/my/notifications";
    private static final String PASSWORD = "activity-information-test-password";

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        RegistrationIntegrationTests.database(properties);
    }

    @Test
    void editsAllFieldsOnceAndNotifiesOriginalSuccessfulMembersIncludingAwaitingExitAndOwner() throws Exception {
        Browser owner = account(), exiting = account(), pending = account(), outsider = account();
        String activity = activity(owner, REVIEW, REVIEW);
        approve(owner, activity, join(owner, activity, REVIEW));
        String exitAttempt = join(exiting, activity, REVIEW);
        approve(owner, activity, exitAttempt);
        data(exiting.send("POST", base(activity) + "/registrations/" + exitAttempt + "/exit-requests", key(),
            Map.of("expectedVersion", "2", "reason", "测试专用退出说明")));
        join(pending, activity, REVIEW);
        JsonNode exitBefore = data(exiting.get(base(activity) + "/my-participation"));

        String originalKey = key();
        var body = Map.of("expectedConfigVersion", "2", "title", "  更新标题  ", "location", "  图书馆  ",
            "description", "  第一行\n第二行", "reason", "  <b>地点变更</b>  ");
        JsonNode updated = data(update(owner, activity, originalKey, body));
        String changeId = updated.get("changeId").asText();
        assertTrue(updated.get("changed").asBoolean());
        assertTrue(updated.get("changeId").isTextual());
        assertEquals("3", updated.at("/activity/configVersion").asText());
        assertEquals(2, updated.at("/activity/confirmedCount").asInt());
        assertEquals(3, updated.at("/activity/availableSeats").asInt());
        assertEquals("图书馆", data(outsider.get(base(activity))).get("location").asText());
        var list = data(outsider.get("/api/activities")).get("items");
        boolean found = false;
        for (JsonNode item : list) if (activity.equals(item.get("activityId").asText())) {
            assertEquals("更新标题", item.get("title").asText());
            found = true;
        }
        assertTrue(found);
        assertEquals(exitBefore, data(exiting.get(base(activity) + "/my-participation")));
        JsonNode changes = data(owner.get(base(activity) + "/changes")).get("items");
        assertEquals(1, changes.size());
        JsonNode change = changes.get(0);
        assertEquals(changeId, change.get("changeId").asText());
        assertEquals("INFO_UPDATED", change.get("type").asText());
        assertEquals("测试活动", change.at("/before/title").asText());
        assertEquals("原说明", change.at("/before/description").asText());
        assertEquals("原地点", change.at("/before/location").asText());
        assertEquals("更新标题", change.at("/after/title").asText());
        assertEquals("  第一行\n第二行", change.at("/after/description").asText());
        assertEquals("图书馆", change.at("/after/location").asText());
        assertEquals("<b>地点变更</b>", change.get("reason").asText());
        assertEquals(3, change.get("before").size());
        assertEquals(3, change.get("after").size());
        assertEquals(0, data(pending.get(INBOX)).get("unreadCount").asInt());
        assertEquals(0, data(outsider.get(INBOX)).get("items").size());

        JsonNode ownerInbox = data(owner.get(INBOX));
        JsonNode inbox = data(exiting.get(INBOX));
        assertEquals(1, ownerInbox.get("items").size());
        assertEquals(1, inbox.get("unreadCount").asInt());
        JsonNode notification = inbox.at("/items/0");
        assertTrue(notification.get("notificationId").isTextual());
        assertTrue(notification.get("readAt").isNull());
        assertEquals(changeId, notification.get("changeId").asText());
        assertEquals(change.get("reason"), notification.get("reason"));
        assertEquals(change.get("occurredAt"), notification.get("createdAt"));
        assertEquals("/activities/" + activity, notification.get("activityPath").asText());
        assertEquals(8, notification.size());
        assertEquals(inbox, data(exiting.get(INBOX)));
        String mark = INBOX + "/" + notification.get("notificationId").asText() + "/read";
        error(outsider.send("POST", mark, null, null), 403, "FORBIDDEN");
        error(exiting.send("POST", mark, null, Map.of()), 400, "VALIDATION_ERROR");
        assertEquals(inbox, data(exiting.get(INBOX)));
        JsonNode read = data(exiting.send("POST", mark, null, null));
        assertNotNull(Instant.parse(read.get("readAt").asText()));
        assertEquals(read, data(exiting.send("POST", mark, null, null)));
        assertEquals(0, data(exiting.get(INBOX)).get("unreadCount").asInt());
        assertEquals(ownerInbox, data(owner.get(INBOX)));
        assertEquals(changes, data(owner.get(base(activity) + "/changes")).get("items"));
    }

    @Test
    void validatesPermissionScopeAndCsrfAndAllowsChangesAfterStart() throws Exception {
        Browser owner = account(), other = account(), anonymous = new Browser();
        anonymous.refreshCsrf();
        String activity = activity(owner, DIRECT, "FREE");
        var valid = Map.of("expectedConfigVersion", "2", "title", "新标题", "reason", "更新");
        error(update(anonymous, activity, key(), valid), 401, "UNAUTHENTICATED");
        error(update(other, activity, key(), valid), 403, "FORBIDDEN");
        error(other.get(base(activity) + "/changes"), 403, "FORBIDDEN");
        error(anonymous.get(INBOX), 401, "UNAUTHENTICATED");
        error(other.get(INBOX + "?recipientId=1"), 400, "VALIDATION_ERROR");
        String token = owner.csrf;
        owner.csrf = null;
        error(update(owner, activity, key(), valid), 403, "CSRF_INVALID");
        owner.csrf = token;
        String draft = data(owner.send("POST", "/api/activities/drafts", key(), Map.of())).get("activityId").asText();
        error(update(other, draft, key(), valid), 404, "NOT_FOUND");
        error(update(owner, draft, key(), valid), 409, "STATE_CONFLICT");
        for (Map<String,Object> bad : List.<Map<String,Object>>of(
            Map.of("expectedConfigVersion", "2", "reason", "　 ", "title", "合法"),
            Map.of("expectedConfigVersion", "2", "reason", "字".repeat(501), "title", "合法"),
            Map.of("expectedConfigVersion", "2", "reason", "合法", "title", 3),
            Map.of("expectedConfigVersion", "2", "reason", "合法", "title", "字".repeat(101)),
            Map.of("expectedConfigVersion", "2", "reason", "合法", "description", "\n\t"),
            Map.of("expectedConfigVersion", "2", "reason", "合法", "capacity", 9),
            Map.of("expectedConfigVersion", 2, "reason", "合法", "location", "地点"))) {
            error(update(owner, activity, key(), bad), 400, "VALIDATION_ERROR");
        }
        var explicitNull = new java.util.HashMap<String,Object>(valid);
        explicitNull.put("location", null);
        error(update(owner, activity, key(), explicitNull), 400, "VALIDATION_ERROR");
        error(update(owner, activity, key(), Map.of("expectedConfigVersion", "1", "reason", "合法")), 409, "STATE_CONFLICT");
        assertEquals(0, data(owner.get(base(activity) + "/changes")).get("items").size());
        assertEquals("测试活动", data(other.get(base(activity))).get("title").asText());
        jdbc.update("""
            UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 2 SECOND,
              starts_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?
            """, activity);
        assertTrue(data(update(owner, activity, key(), valid)).at("/activity/hasStarted").asBoolean());
        assertEquals(1, data(owner.get(base(activity) + "/changes")).get("items").size());
        assertEquals(0, countNotices(activity));
    }

    @Test
    void unchangedAndEffectiveReceiptsReplayBeforeVersionAndRejectMismatchedCommands() throws Exception {
        Browser owner = account(), member = account();
        String activity = activity(owner, DIRECT, "FREE"), second = activity(owner, DIRECT, "FREE");
        join(member, activity, DIRECT);
        String noChangeKey = key(), editKey = key();
        var noChange = Map.of("expectedConfigVersion", "2", "title", "　测试活动　", "reason", "仍保持");
        JsonNode unchanged = data(update(owner, activity, noChangeKey, noChange));
        assertFalse(unchanged.get("changed").asBoolean());
        assertTrue(unchanged.get("changeId").isNull());
        assertEquals("2", unchanged.at("/activity/configVersion").asText());
        assertEquals(0, countNotices(activity));
        var editing = Map.of("expectedConfigVersion", "2", "title", "修改标题", "reason", "修改说明");
        JsonNode edited = data(update(owner, activity, editKey, editing));
        var next = Map.of("expectedConfigVersion", "3", "title", "第二次标题", "reason", "第二次说明");
        data(update(owner, activity, key(), next));
        var replay = update(owner, activity, editKey, editing);
        assertEquals("true", replay.headers().firstValue("Idempotency-Replayed").orElse(""));
        assertEquals(edited, data(replay));
        assertEquals(unchanged, data(update(owner, activity, noChangeKey, noChange)));
        error(update(owner, activity, editKey, next), 409, "IDEMPOTENCY_CONFLICT");
        error(update(owner, second, editKey, editing), 409, "IDEMPOTENCY_CONFLICT");
        error(update(owner, activity, key(), editing), 409, "STATE_CONFLICT");
        assertEquals(2, countNotices(activity));
        var inbox = data(member.get(INBOX));
        assertEquals(2, inbox.get("unreadCount").asInt());
        assertEquals("第二次说明", inbox.at("/items/0/reason").asText());
        assertEquals("修改说明", inbox.at("/items/1/reason").asText());
    }

    @Test
    void eachFailingWriteRollsBackActivityChangeNoticesAndReceipt() throws Exception {
        Browser owner = account(), recipient = account();
        for (String stage : List.of("CHANGE", "NOTICE", "RECEIPT")) {
            String activity = activity(owner, DIRECT, "FREE");
            join(recipient, activity, DIRECT);
            String editKey = key();
            var failed = Map.of("expectedConfigVersion", "2", "title", "修改", "reason", "INFO_TEST_FAIL_" + stage);
            error(update(owner, activity, editKey, failed), 503, "RETRYABLE_FAILURE");
            assertEquals("2", data(owner.get(base(activity))).get("configVersion").asText());
            assertEquals("测试活动", data(owner.get(base(activity))).get("title").asText());
            assertEquals(0, data(owner.get(base(activity) + "/changes")).get("items").size());
            assertEquals(0, countNotices(activity));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, editKey));
            assertTrue(data(update(owner, activity, editKey,
                Map.of("expectedConfigVersion", "2", "title", "修改", "reason", "重试"))).get("changed").asBoolean());
            assertEquals(1, countNotices(activity));
        }
    }

    @Test
    void concurrentEnrollmentAndExitReceiveNoticeExactlyWhenTheyWereOnRosterAtEdit() throws Exception {
        Browser owner = account(), leaving = account(), joining = account();
        String activity = activity(owner, DIRECT, "FREE");
        String leavingAttempt = join(leaving, activity, DIRECT);
        var edit = Map.of("expectedConfigVersion", "2", "title", "交错写入", "reason", "并发操作");
        var responses = parallel(List.of(
            () -> update(owner, activity, key(), edit),
            () -> joining.send("POST", base(activity) + "/registrations", key(), Map.of("expectedEnrollmentMode", DIRECT)),
            () -> leaving.send("POST", base(activity) + "/registrations/" + leavingAttempt + "/exit", key(), Map.of("expectedVersion", "1"))));
        JsonNode change = data(owner.get(base(activity) + "/changes")).at("/items/0");
        Instant edited = Instant.parse(change.get("occurredAt").asText());
        assertTrue(data(responses.get(0)).get("changed").asBoolean());
        Instant joined = Instant.parse(data(responses.get(1)).at("/attempt/submittedAt").asText());
        Instant exited = Instant.parse(data(responses.get(2)).at("/attempt/exitedAt").asText());
        assertEquals(joined.isBefore(edited) ? 1 : 0, data(joining.get(INBOX)).get("unreadCount").asInt());
        assertEquals(exited.isAfter(edited) ? 1 : 0, data(leaving.get(INBOX)).get("unreadCount").asInt());
        assertEquals(1, data(owner.get(base(activity))).get("confirmedCount").asInt());
    }

    @Test
    void parallelEditorsAndSameKeyAcrossActivitiesCannotCommitTwoChanges() throws Exception {
        Browser owner = account();
        String activity = activity(owner, DIRECT, "FREE");
        var first = Map.of("expectedConfigVersion", "2", "location", "第一处", "reason", "并发编辑");
        var second = Map.of("expectedConfigVersion", "2", "location", "第二处", "reason", "并发编辑");
        var responses = parallel(List.of(() -> update(owner, activity, key(), first), () -> update(owner, activity, key(), second)));
        assertEquals(List.of(200, 409), responses.stream().map(HttpResponse::statusCode).sorted().toList());
        assertEquals(1, data(owner.get(base(activity) + "/changes")).get("items").size());
        String left = activity(owner, DIRECT, "FREE"), right = activity(owner, DIRECT, "FREE"), key = key();
        responses = parallel(List.of(() -> update(owner, left, key, first), () -> update(owner, right, key, second)));
        assertEquals(List.of(200, 409), responses.stream().map(HttpResponse::statusCode).sorted().toList());
        assertEquals(1, data(owner.get(base(left) + "/changes")).get("items").size()
            + data(owner.get(base(right) + "/changes")).get("items").size());
    }

    @Test
    void supportsDirectInboxPageAndKeepsUnknownApiJson404() throws Exception {
        Browser anonymous = new Browser();
        for (int i = 0; i < 2; i++) {
            var page = anonymous.get("/my/notifications");
            assertEquals(200, page.statusCode());
            assertTrue(page.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        }
        error(anonymous.get("/api/my/notifications/unknown"), 404, "NOT_FOUND");
        error(anonymous.get(INBOX), 401, "UNAUTHENTICATED");
    }

    private int countNotices(String id) {
        return jdbc.queryForObject("""
            SELECT COUNT(*) FROM notifications n JOIN activity_changes c ON c.change_id=n.change_id
            WHERE c.activity_id=?
            """, Integer.class, id);
    }

    private String activity(Browser owner, String mode, String policy) throws Exception {
        Instant now = jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",
            (row, index) -> row.getObject(1, LocalDateTime.class).toInstant(ZoneOffset.UTC));
        String id = data(owner.send("POST", "/api/activities/drafts", key(), Map.of("title", "测试活动",
            "description", "原说明", "location", "原地点", "capacity", 5, "enrollmentMode", mode, "exitPolicy", policy,
            "registrationOpensAt", now.minusSeconds(60).toString(), "registrationClosesAt", now.plusSeconds(360).toString(),
            "startsAt", now.plusSeconds(600).toString()))).get("activityId").asText();
        data(owner.send("POST", base(id) + "/publish", key(), Map.of("expectedConfigVersion", "1")));
        return id;
    }

    private String join(Browser actor, String id, String mode) throws Exception {
        return data(actor.send("POST", base(id) + "/registrations", key(), Map.of("expectedEnrollmentMode", mode)))
            .at("/attempt/attemptId").asText();
    }
    private void approve(Browser owner, String id, String attempt) throws Exception {
        data(owner.send("POST", base(id) + "/registrations/" + attempt + "/approve", key(), Map.of("expectedVersion", "1")));
    }
    private HttpResponse<String> update(Browser actor, String id, String key, Map<String,?> body) throws Exception {
        return actor.send("PATCH", base(id) + "/info", key, body);
    }
    private static String base(String id) { return "/api/activities/" + id; }
    private static String key() { return UUID.randomUUID().toString(); }

    private Browser account() throws Exception {
        Browser browser = new Browser();
        browser.refreshCsrf();
        String username = "info_" + key().replace("-", "").substring(0, 16);
        data(browser.send("POST", "/api/auth/register", null, Map.of("username", username, "nickname", username, "password", PASSWORD)));
        data(browser.send("POST", "/api/auth/login", null, "username=" + username + "&password=" + PASSWORD));
        browser.refreshCsrf();
        return browser;
    }
    private JsonNode data(HttpResponse<String> response) {
        assertTrue(response.statusCode() == 200 || response.statusCode() == 201, response.body());
        return json.readTree(response.body()).get("data");
    }
    private void error(HttpResponse<String> response, int status, String code) {
        assertEquals(status, response.statusCode(), response.body());
        assertEquals(code, json.readTree(response.body()).at("/error/code").asText());
    }

    private List<HttpResponse<String>> parallel(List<Callable<HttpResponse<String>>> jobs) throws Exception {
        try (var pool = Executors.newFixedThreadPool(jobs.size())) {
            var start = new CountDownLatch(1);
            var futures = jobs.stream().map(job -> pool.submit(() -> {
                start.await();
                return job.call();
            })).toList();
            start.countDown();
            var results = new java.util.ArrayList<HttpResponse<String>>();
            for (var future : futures) results.add(future.get(15, TimeUnit.SECONDS));
            return results;
        }
    }

    class Browser {
        String csrf;
        final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();

        void refreshCsrf() throws Exception { csrf = data(get("/api/auth/csrf")).get("token").asText(); }
        HttpResponse<String> get(String path) throws Exception { return send("GET", path, null, null); }
        HttpResponse<String> send(String method, String path, String key, Object body) throws Exception {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(Duration.ofSeconds(10));
            if (!"GET".equals(method) && csrf != null) request.header("X-CSRF-TOKEN", csrf);
            if (key != null) request.header("Idempotency-Key", key);
            if (body != null) request.header("Content-Type",
                body instanceof String ? "application/x-www-form-urlencoded" : "application/json");
            return client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body instanceof String form ? form : json.writeValueAsString(body))).build(),
                HttpResponse.BodyHandlers.ofString());
        }
    }

    @TestConfiguration
    static class FailureFixture {
        @Bean @Primary
        JdbcTemplate informationJdbc(DataSource source) {
            return new JdbcTemplate(source) {
                @Override public int update(PreparedStatementCreator creator, KeyHolder holder) {
                    boolean[] change = {false};
                    int written = super.update(connection -> {
                        var statement = creator.createPreparedStatement(connection);
                        change[0] = statement.toString().contains("INSERT INTO activity_changes");
                        return statement;
                    }, holder);
                    if (change[0]) failIf(holder.getKey().toString(), "CHANGE");
                    return written;
                }

                @Override public <T> int[][] batchUpdate(String sql, java.util.Collection<T> args, int size,
                        ParameterizedPreparedStatementSetter<T> setter) {
                    int[][] written = super.batchUpdate(sql, args, size, setter);
                    if (sql.startsWith("INSERT INTO notifications")) {
                        String failedChange = query("""
                            SELECT c.change_id FROM activity_changes c JOIN notifications n ON n.change_id=c.change_id
                            WHERE c.reason='INFO_TEST_FAIL_NOTICE' AND c.activity_id IN
                                (SELECT a.activity_id FROM activities a WHERE a.title='修改')
                            """, (row, index) -> row.getString(1)).stream().findFirst().orElse(null);
                        if (failedChange != null) failIf(failedChange, "NOTICE");
                    }
                    return written;
                }

                @Override public int update(String sql, Object... args) {
                    int written = super.update(sql, args);
                    if (sql.startsWith("INSERT INTO command_receipts")) {
                        var failed = query("SELECT change_id FROM activity_changes WHERE activity_id=? AND reason='INFO_TEST_FAIL_RECEIPT'",
                            (row, index) -> row.getString(1), args[3]);
                        if (!failed.isEmpty()) failIf(failed.getFirst(), "RECEIPT");
                    }
                    return written;
                }

                private void failIf(String changeId, String stage) {
                    String reason = queryForObject("SELECT reason FROM activity_changes WHERE change_id=?", String.class, changeId);
                    if (("INFO_TEST_FAIL_" + stage).equals(reason)) execute("INSERT INTO nonexistent_info_failure VALUES (1)");
                }
            };
        }
    }
}
