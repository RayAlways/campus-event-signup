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
import java.util.Objects;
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
    void announcementPublishesAndUpdatesAfterStartWithoutRecipientsAndKeepsImmutableVersions() throws Exception {
        Browser owner = account(), anonymous = new Browser();
        String id = activity(owner, DIRECT, "FREE");
        jdbc.update("""
            UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 2 SECOND,
              starts_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?
            """, id);
        JsonNode original = data(anonymous.get(base(id)));
        assertTrue(original.get("announcement").isNull());

        String firstKey = key();
        var firstRequest = announcement("2", null, "　第一版\n<em>纯文本</em>  ", "  首次告知  ");
        JsonNode first = data(announce(owner, id, firstKey, firstRequest));
        JsonNode versionOne = first.at("/activity/announcement");
        assertEquals("第一版\n<em>纯文本</em>", versionOne.get("body").asText());
        assertEquals("1", versionOne.get("announcementVersion").asText());
        assertEquals("3", first.at("/activity/configVersion").asText());
        assertTrue(first.at("/activity/hasStarted").asBoolean());
        assertTrue(first.get("changed").asBoolean());
        assertTrue(first.get("changeId").isTextual());
        assertEquals(3, versionOne.size());

        var unchangedRequest = announcement("3", "1", "  第一版\n<em>纯文本</em> ", "核对");
        String unchangedKey = key();
        JsonNode unchanged = data(announce(owner, id, unchangedKey, unchangedRequest));
        assertFalse(unchanged.get("changed").asBoolean());
        assertTrue(unchanged.get("changeId").isNull());
        assertEquals("3", unchanged.at("/activity/configVersion").asText());
        assertEquals(versionOne, unchanged.at("/activity/announcement"));

        JsonNode second = data(announce(owner, id, key(), announcement("3", "1", "最新公告", "更新安排")));
        JsonNode versionTwo = second.at("/activity/announcement");
        assertEquals("4", second.at("/activity/configVersion").asText());
        assertEquals("2", versionTwo.get("announcementVersion").asText());
        assertTrue(Instant.parse(versionTwo.get("publishedAt").asText()).isAfter(Instant.parse(versionOne.get("publishedAt").asText())));
        JsonNode publicData = data(anonymous.get(base(id)));
        assertEquals(versionTwo, publicData.get("announcement"));
        for (String field : List.of("title", "location", "description", "capacity", "confirmedCount", "availableSeats",
                "enrollmentMode", "exitPolicy", "registrationOpensAt", "registrationClosesAt", "startsAt", "publishedAt")) {
            assertEquals(original.get(field), publicData.get(field), field);
        }

        JsonNode history = data(owner.get(base(id) + "/changes")).get("items");
        assertEquals(2, history.size());
        JsonNode newer = history.get(0), older = history.get(1);
        assertEquals("ANNOUNCEMENT_UPDATED", newer.get("type").asText());
        assertEquals(versionOne, newer.at("/before/announcement"));
        assertEquals(versionTwo, newer.at("/after/announcement"));
        assertEquals(versionTwo.get("publishedAt"), newer.get("occurredAt"));
        assertEquals("更新安排", newer.get("reason").asText());
        assertEquals("ANNOUNCEMENT_PUBLISHED", older.get("type").asText());
        assertEquals(1, older.get("before").size());
        assertTrue(older.at("/before/announcement").isNull());
        assertEquals(versionOne, older.at("/after/announcement"));
        assertEquals("首次告知", older.get("reason").asText());
        assertEquals(0, countNotices(id));
        var replay = announce(owner, id, firstKey, announcement("2", null, "第一版\n<em>纯文本</em>", "首次告知"));
        assertEquals("true", replay.headers().firstValue("Idempotency-Replayed").orElse(""));
        assertEquals(first, data(replay));
        assertEquals(unchanged, data(announce(owner, id, unchangedKey, unchangedRequest)));
        error(announce(owner, id, firstKey, announcement("2", null, "异载荷", "首次告知")), 409, "IDEMPOTENCY_CONFLICT");
        String other = activity(owner, DIRECT, "FREE");
        error(announce(owner, other, firstKey, firstRequest), 409, "IDEMPOTENCY_CONFLICT");
    }

    @Test
    void announcementAuthorizationTextAndBothVersionsAreChecked() throws Exception {
        Browser owner = account(), other = account(), anonymous = new Browser();
        anonymous.refreshCsrf();
        String id = activity(owner, DIRECT, "FREE");
        var first = announcement("2", null, "首次公告", "有效说明");
        error(announce(anonymous, id, key(), first), 401, "UNAUTHENTICATED");
        error(announce(other, id, key(), first), 403, "FORBIDDEN");
        String token = owner.csrf;
        owner.csrf = null;
        error(announce(owner, id, key(), first), 403, "CSRF_INVALID");
        owner.csrf = token;
        String draft = data(owner.send("POST", "/api/activities/drafts", key(), Map.of())).get("activityId").asText();
        error(announce(owner, draft, key(), announcement("1", null, "公告", "说明")), 409, "STATE_CONFLICT");
        error(announce(other, draft, key(), first), 404, "NOT_FOUND");
        error(announce(owner, "9223372036854775807", key(), first), 404, "NOT_FOUND");
        error(announce(owner, id, key(), announcement("2", null, "　 ", "有效说明")), 400, "VALIDATION_ERROR");
        error(announce(owner, id, key(), announcement("2", null, "公告", "　 ")), 400, "VALIDATION_ERROR");
        error(announce(owner, id, key(), announcement("2", null, "🙂".repeat(5001), "说明")), 400, "VALIDATION_ERROR");
        error(announce(owner, id, key(), announcement("2", null, "公告", "字".repeat(501))), 400, "VALIDATION_ERROR");
        var malformed = new java.util.HashMap<>(first);
        malformed.put("expectedAnnouncementVersion", 1);
        error(announce(owner, id, key(), malformed), 400, "VALIDATION_ERROR");
        malformed.remove("expectedAnnouncementVersion");
        error(announce(owner, id, key(), malformed), 400, "VALIDATION_ERROR");
        malformed.put("expectedAnnouncementVersion", null);
        malformed.put("capacity", 6);
        error(announce(owner, id, key(), malformed), 400, "VALIDATION_ERROR");
        assertTrue(data(anonymous.get(base(id))).get("announcement").isNull());

        String boundary = "🙂".repeat(5000);
        assertEquals(boundary, data(announce(owner, id, key(), announcement("2", null, "　" + boundary + " ", "说明")))
            .at("/activity/announcement/body").asText());
        data(update(owner, id, key(), Map.of("expectedConfigVersion", "3", "location", "新地点", "reason", "信息修改")));
        error(announce(owner, id, key(), announcement("3", "1", "配置已过期", "说明")), 409, "STATE_CONFLICT");
        error(announce(owner, id, key(), announcement("4", "2", "公告已过期", "说明")), 409, "STATE_CONFLICT");
        error(announce(owner, id, key(), announcement("4", null, "再次首发", "说明")), 409, "STATE_CONFLICT");
        assertEquals(boundary, data(anonymous.get(base(id))).at("/announcement/body").asText());
        assertEquals(2, data(owner.get(base(id) + "/changes")).get("items").size());
        assertEquals(0, countNotices(id));
    }

    @Test
    void publicationAndUpdateBothUseOriginalRosterAndRecipientReadPermissions() throws Exception {
        Browser owner = account(), exiting = account(), pending = account();
        String id = activity(owner, REVIEW, REVIEW);
        approve(owner, id, join(owner, id, REVIEW));
        String leaving = join(exiting, id, REVIEW);
        approve(owner, id, leaving);
        data(exiting.send("POST", base(id) + "/registrations/" + leaving + "/exit-requests", key(),
            Map.of("expectedVersion", "2", "reason", "仅本人和发起者可见的退出理由")));
        join(pending, id, REVIEW);
        JsonNode exitBefore = data(exiting.get(base(id) + "/my-participation"));
        data(announce(owner, id, key(), announcement("2", null, "公告一", "说明一")));
        JsonNode result = data(announce(owner, id, key(), announcement("3", "1", "公告二", "说明二")));
        var inbox = data(exiting.get(INBOX));
        assertEquals(2, inbox.get("unreadCount").asInt());
        assertEquals("ANNOUNCEMENT_UPDATED", inbox.at("/items/0/type").asText());
        assertEquals("ANNOUNCEMENT_PUBLISHED", inbox.at("/items/1/type").asText());
        assertEquals("说明二", inbox.at("/items/0/reason").asText());
        assertEquals("说明一", inbox.at("/items/1/reason").asText());
        assertEquals(result.get("changeId"), inbox.at("/items/0/changeId"));
        assertEquals("/activities/" + id, inbox.at("/items/0/activityPath").asText());
        assertEquals(2, data(owner.get(INBOX)).get("unreadCount").asInt());
        assertEquals(0, data(pending.get(INBOX)).get("unreadCount").asInt());
        assertFalse(inbox.toString().contains("退出理由"));
        String read = INBOX + "/" + inbox.at("/items/0/notificationId").asText() + "/read";
        error(pending.send("POST", read, null, null), 403, "FORBIDDEN");
        data(exiting.send("POST", read, null, null));
        assertEquals(1, data(exiting.get(INBOX)).get("unreadCount").asInt());
        assertEquals(exitBefore, data(exiting.get(base(id) + "/my-participation")));
        assertEquals(4, countNotices(id));
    }

    @Test
    void failedAnnouncementHistoryNotificationOrReceiptRollsBackBothVersions() throws Exception {
        Browser owner = account(), member = account();
        for (String stage : List.of("CHANGE", "NOTICE", "RECEIPT")) {
            String id = activity(owner, DIRECT, "FREE");
            join(member, id, DIRECT);
            var initial = announcement("2", null, "第一版", "初版");
            JsonNode first = data(announce(owner, id, key(), initial));
            String command = key();
            error(announce(owner, id, command, announcement("3", "1", "未提交", "INFO_TEST_FAIL_" + stage)),
                503, "RETRYABLE_FAILURE");
            JsonNode activity = data(owner.get(base(id)));
            assertEquals(first.at("/activity/announcement"), activity.get("announcement"));
            assertEquals("3", activity.get("configVersion").asText());
            assertEquals(1, countNotices(id));
            assertEquals(1, data(owner.get(base(id) + "/changes")).get("items").size());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, command));
            data(announce(owner, id, command, announcement("3", "1", "重试成功", "重试")));
            assertEquals(2, countNotices(id));
        }
    }

    @Test
    void parallelFirstPublicationsOnlyCreateOneVersionAndSameKeyCanReplayConcurrently() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, DIRECT, "FREE");
        join(member, id, DIRECT);
        var one = announcement("2", null, "公告甲", "说明");
        var two = announcement("2", null, "公告乙", "说明");
        var responses = parallel(List.of(() -> announce(owner, id, key(), one), () -> announce(owner, id, key(), two)));
        assertEquals(List.of(200, 409), responses.stream().map(HttpResponse::statusCode).sorted().toList());
        assertEquals("1", data(owner.get(base(id))).at("/announcement/announcementVersion").asText());
        assertEquals(1, data(owner.get(base(id) + "/changes")).get("items").size());
        assertEquals(1, countNotices(id));

        String repeated = activity(owner, DIRECT, "FREE"), sameKey = key();
        join(member, repeated, DIRECT);
        responses = parallel(List.of(() -> announce(owner, repeated, sameKey, one), () -> announce(owner, repeated, sameKey, one)));
        assertEquals(List.of(200, 200), responses.stream().map(HttpResponse::statusCode).toList());
        assertEquals(1, responses.stream().filter(r -> r.headers().firstValue("Idempotency-Replayed").isPresent()).count());
        assertEquals(data(responses.get(0)), data(responses.get(1)));
        assertEquals(1, countNotices(repeated));
    }

    @Test
    void rescheduleNormalizesActuallyChangedFieldsAndDistinguishesOmittedAndClearedEnd() throws Exception {
        Browser owner = account(), member = account(), anonymous = new Browser();
        String id = activity(owner, DIRECT, "FREE");
        join(member, id, DIRECT);
        JsonNode before = data(anonymous.get(base(id)));
        Instant start = Instant.parse(before.get("startsAt").asText());
        String end = start.plusSeconds(600).toString();
        String openOffset = Instant.parse(before.get("registrationOpensAt").asText()).atOffset(ZoneOffset.ofHours(8)).toString();
        String command = key();
        var first = Map.of("expectedConfigVersion", "2", "registrationOpensAt", openOffset, "endsAt", end, "reason", " 比赛延期 ");
        JsonNode changed = data(reschedule(owner, id, command, first));
        assertEquals("3", changed.at("/activity/configVersion").asText());
        assertEquals(end, changed.at("/activity/endsAt").asText());
        assertEquals(1, countNotices(id));

        var same = Map.of("expectedConfigVersion", "3", "endsAt", Instant.parse(end).atOffset(ZoneOffset.ofHours(8)).toString(), "reason", "核对");
        String noChangeKey = key();
        JsonNode unchanged = data(reschedule(owner, id, noChangeKey, same));
        assertFalse(unchanged.get("changed").asBoolean());
        assertTrue(unchanged.get("changeId").isNull());
        assertEquals("3", unchanged.at("/activity/configVersion").asText());

        var moving = Map.of("expectedConfigVersion", "3", "startsAt", start.plusSeconds(60).toString(), "reason", "延后开始");
        assertEquals(end, data(reschedule(owner, id, key(), moving)).at("/activity/endsAt").asText());
        error(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "4", "startsAt", end, "reason", "超出结束")),
            400, "VALIDATION_ERROR");
        var clear = new java.util.HashMap<String,Object>();
        clear.put("expectedConfigVersion", "4"); clear.put("reason", "不设结束"); clear.put("endsAt", null);
        JsonNode cleared = data(reschedule(owner, id, key(), clear));
        assertTrue(cleared.at("/activity/endsAt").isNull());
        JsonNode history = data(owner.get(base(id) + "/changes")).get("items");
        assertEquals(3, history.size());
        assertEquals("TIME_UPDATED", history.at("/0/type").asText());
        assertEquals(end, history.at("/0/before/endsAt").asText());
        assertTrue(history.at("/0/after/endsAt").isNull());
        assertEquals(5, history.at("/0/after").size());
        assertEquals(3, countNotices(id));
        assertEquals("TIME_UPDATED", data(member.get(INBOX)).at("/items/0/type").asText());
        assertEquals(unchanged, data(reschedule(owner, id, noChangeKey, same)));
        var equivalent = Map.of("expectedConfigVersion", "2", "registrationOpensAt", before.get("registrationOpensAt").asText(),
            "endsAt", end, "reason", "比赛延期");
        assertEquals(changed, data(reschedule(owner, id, command, equivalent)));
        error(reschedule(owner, id, noChangeKey, Map.of("expectedConfigVersion", "3", "reason", "核对")), 409, "IDEMPOTENCY_CONFLICT");
        assertEquals(start.plusSeconds(60).toString(), data(anonymous.get(base(id))).get("startsAt").asText());
        JsonNode listed = null;
        for (JsonNode item : data(anonymous.get("/api/activities")).get("items")) {
            if (id.equals(item.get("activityId").asText())) listed = item;
        }
        assertNotNull(listed);
        assertEquals(cleared.at("/activity/startsAt"), listed.get("startsAt"));
    }

    @Test
    void reschedulePersistsNaturalClosureAndPreservesOriginalParticipantsAndOrder() throws Exception {
        Browser owner = account(), confirmed = account(), pending = account(), newcomer = account(), withdrawn = account();
        String id = activity(owner, REVIEW, REVIEW);
        approve(owner, id, join(owner, id, REVIEW));
        String memberAttempt = join(confirmed, id, REVIEW);
        approve(owner, id, memberAttempt);
        data(confirmed.send("POST", base(id) + "/registrations/" + memberAttempt + "/exit-requests", key(),
            Map.of("expectedVersion", "2", "reason", "测试退出待审")));
        String pendingAttempt = join(pending, id, REVIEW);
        String prior = join(withdrawn, id, REVIEW);
        data(withdrawn.send("POST", base(id) + "/registrations/" + prior + "/withdraw", key(), Map.of("expectedVersion", "1")));
        JsonNode pendingBefore = data(pending.get(base(id) + "/my-participation"));
        JsonNode confirmedBefore = data(confirmed.get(base(id) + "/my-participation"));
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        JsonNode before = data(owner.get(base(id)));
        String close = before.get("registrationClosesAt").asText();
        String start = Instant.parse(before.get("startsAt").asText()).plusSeconds(90).toString();
        error(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2", "registrationClosesAt", start, "reason", "尝试重开")),
            409, "REGISTRATION_CLOSED");
        JsonNode changed = data(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2",
            "registrationClosesAt", close, "startsAt", start, "reason", "延期开始")));
        assertEquals("CLOSED", changed.at("/activity/registrationPhase").asText());
        assertEquals(2, changed.at("/activity/confirmedCount").asInt());
        JsonNode history = data(owner.get(base(id) + "/changes"));
        assertTrue(history.at("/items/0/before/admissionClosedAt").isNull());
        assertEquals(close, history.at("/items/0/after/admissionClosedAt").asText());
        assertEquals(pendingBefore, data(pending.get(base(id) + "/my-participation")));
        assertEquals(confirmedBefore, data(confirmed.get(base(id) + "/my-participation")));
        assertEquals(2, countNotices(id));
        assertEquals(1, data(owner.get(INBOX)).get("unreadCount").asInt());
        assertEquals(1, data(confirmed.get(INBOX)).get("unreadCount").asInt());
        assertEquals(0, data(pending.get(INBOX)).get("unreadCount").asInt());
        error(newcomer.send("POST", base(id) + "/registrations", key(), Map.of("expectedEnrollmentMode", REVIEW)),
            409, "REGISTRATION_CLOSED");
        error(withdrawn.send("POST", base(id) + "/registrations", key(),
            Map.of("expectedEnrollmentMode", REVIEW, "expectedPreviousAttemptId", prior)), 409, "REGISTRATION_CLOSED");
        approve(owner, id, pendingAttempt);
        assertEquals(3, data(owner.get(base(id))).get("confirmedCount").asInt());
        assertEquals(2, countNotices(id));
    }

    @Test
    void rescheduleRejectsUnauthorizedInvalidAndLockedTimes() throws Exception {
        Browser owner = account(), other = account(), anonymous = new Browser();
        anonymous.refreshCsrf();
        String id = activity(owner, DIRECT, "FREE");
        String future = Instant.now().plusSeconds(1500).toString();
        var valid = Map.of("expectedConfigVersion", "2", "startsAt", future, "reason", "延期");
        error(reschedule(anonymous, id, key(), valid), 401, "UNAUTHENTICATED");
        error(reschedule(other, id, key(), valid), 403, "FORBIDDEN");
        String token = owner.csrf;
        owner.csrf = null;
        error(reschedule(owner, id, key(), valid), 403, "CSRF_INVALID");
        owner.csrf = token;
        error(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "1", "reason", "旧版")), 409, "STATE_CONFLICT");
        error(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2", "registrationOpensAt", future, "reason", "重开")),
            409, "STATE_CONFLICT");
        error(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2", "reason", "　", "startsAt", future)), 400, "VALIDATION_ERROR");
        error(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2", "reason", "无时区", "startsAt", "2026-12-09T12:00:00")),
            400, "VALIDATION_ERROR");
        error(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2", "reason", "越范围", "capacity", "7")), 400, "VALIDATION_ERROR");
        var nulled = new java.util.HashMap<String,Object>(valid);
        nulled.put("startsAt", null);
        error(reschedule(owner, id, key(), nulled), 400, "VALIDATION_ERROR");
        jdbc.update("""
            UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 2 SECOND,
                starts_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?
            """, id);
        error(reschedule(owner, id, key(), valid), 409, "PROCESSING_CLOSED");
        assertEquals("2", data(owner.get(base(id))).get("configVersion").asText());
        assertTrue(data(owner.get(base(id) + "/changes")).get("items").isEmpty());
    }

    @Test
    void rescheduleRollsBackTimeClosureHistoryNoticesAndReceiptOnFailures() throws Exception {
        Browser owner = account(), member = account();
        for (String stage : List.of("CHANGE", "NOTICE", "RECEIPT")) {
            String id = activity(owner, DIRECT, "FREE");
            join(member, id, DIRECT);
            jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
            String command = key();
            String initial = data(owner.get(base(id))).get("startsAt").asText();
            error(reschedule(owner, id, command, Map.of("expectedConfigVersion", "2",
                "startsAt", Instant.parse(initial).plusSeconds(45).toString(), "reason", "INFO_TEST_FAIL_" + stage)),
                503, "RETRYABLE_FAILURE");
            assertEquals(initial, data(owner.get(base(id))).get("startsAt").asText());
            assertEquals("2", data(owner.get(base(id))).get("configVersion").asText());
            assertNull(jdbc.queryForObject("SELECT registration_closed_at FROM activities WHERE activity_id=?", LocalDateTime.class, id));
            assertEquals(0, countNotices(id));
            assertTrue(data(owner.get(base(id) + "/changes")).get("items").isEmpty());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, command));
        }
    }

    @Test
    void rescheduleCanMoveAllFourTimesBeforeOpeningAndCannotIntroduceAnElapsedTime() throws Exception {
        Browser owner = account();
        String id = activity(owner, DIRECT, "FREE");
        Instant now = jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",
            (row, index) -> row.getObject(1, LocalDateTime.class).toInstant(ZoneOffset.UTC));
        jdbc.update("UPDATE activities SET registration_opens_at=? WHERE activity_id=?",
            LocalDateTime.ofInstant(now.plusSeconds(45), ZoneOffset.UTC), id);
        error(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2",
            "registrationOpensAt", now.minusSeconds(2).toString(), "reason", "不能提前到过去")), 400, "VALIDATION_ERROR");
        var changed = data(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2",
            "registrationOpensAt", now.plusSeconds(60).toString(),
            "registrationClosesAt", now.plusSeconds(300).toString(),
            "startsAt", now.plusSeconds(300).toString(),
            "endsAt", now.plusSeconds(500).toString(), "reason", "调整全部时段")));
        assertEquals("3", changed.at("/activity/configVersion").asText());
        assertEquals("NOT_OPEN", changed.at("/activity/registrationPhase").asText());
        assertEquals(now.plusSeconds(300).toString(), changed.at("/activity/startsAt").asText());
        assertEquals(now.plusSeconds(500).toString(), changed.at("/activity/endsAt").asText());
        assertEquals(1, data(owner.get(base(id) + "/changes")).get("items").size());
        assertEquals(0, countNotices(id));
    }

    @Test
    void rescheduleUsesTheRosterAtItsActualPositionAmongEnrollmentAndExit() throws Exception {
        Browser owner = account(), leaving = account(), joining = account();
        String id = activity(owner, DIRECT, "FREE");
        String attempt = join(leaving, id, DIRECT);
        String start = Instant.now().plusSeconds(900).toString();
        var responses = parallel(List.of(
            () -> reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2", "startsAt", start, "reason", "交错改期")),
            () -> joining.send("POST", base(id) + "/registrations", key(), Map.of("expectedEnrollmentMode", DIRECT)),
            () -> leaving.send("POST", base(id) + "/registrations/" + attempt + "/exit", key(), Map.of("expectedVersion", "1"))));
        assertTrue(data(responses.get(0)).get("changed").asBoolean());
        Instant changed = Instant.parse(data(owner.get(base(id) + "/changes")).at("/items/0/occurredAt").asText());
        Instant joined = Instant.parse(data(responses.get(1)).at("/attempt/submittedAt").asText());
        Instant exited = Instant.parse(data(responses.get(2)).at("/attempt/exitedAt").asText());
        assertEquals(joined.isBefore(changed) ? 1 : 0, data(joining.get(INBOX)).get("unreadCount").asInt());
        assertEquals(exited.isAfter(changed) ? 1 : 0, data(leaving.get(INBOX)).get("unreadCount").asInt());
        assertEquals(1, data(owner.get(base(id))).get("confirmedCount").asInt());
    }

    @Test
    void rescheduleRejectsCrossingOriginalStartWhileWaitingForRootLock() throws Exception {
        Browser owner = account();
        String id = activity(owner, DIRECT, "FREE");
        try (var connection = Objects.requireNonNull(jdbc.getDataSource()).getConnection();
                var pool = Executors.newSingleThreadExecutor()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("""
                UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,
                    starts_at=UTC_TIMESTAMP(6)+INTERVAL 1 SECOND WHERE activity_id=?
                """)) {
                statement.setString(1, id);
                statement.executeUpdate();
            }
            try {
                var response = pool.submit(() -> reschedule(owner, id, key(), Map.of("expectedConfigVersion", "2",
                    "startsAt", Instant.now().plusSeconds(800).toString(), "reason", "等待活动锁")));
                Thread.sleep(1300);
                assertFalse(response.isDone());
                connection.commit();
                error(response.get(5, TimeUnit.SECONDS), 409, "PROCESSING_CLOSED");
            } finally {
                connection.rollback();
            }
        }
        assertTrue(data(owner.get(base(id) + "/changes")).get("items").isEmpty());
    }

    @Test
    void rescheduleChecksOriginalStartAgainAfterWritingReceipt() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, DIRECT, "FREE");
        join(member, id, DIRECT);
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND, starts_at=UTC_TIMESTAMP(6)+INTERVAL 2 SECOND WHERE activity_id=?", id);
        String original = data(owner.get(base(id))).get("startsAt").asText(), command = key();
        error(reschedule(owner, id, command, Map.of("expectedConfigVersion", "2",
            "startsAt", Instant.now().plusSeconds(800).toString(), "reason", "TIME_TEST_CROSS_START")), 409, "PROCESSING_CLOSED");
        assertEquals(original, data(owner.get(base(id))).get("startsAt").asText());
        assertNull(jdbc.queryForObject("SELECT registration_closed_at FROM activities WHERE activity_id=?", LocalDateTime.class, id));
        assertTrue(data(owner.get(base(id) + "/changes")).get("items").isEmpty());
        assertEquals(0, countNotices(id));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, command));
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

    @Test
    void exitPolicySwitchesAfterRegistrationClosesAndKeepsOldRequestAndOriginalRoster() throws Exception {
        Browser owner = account(), member = account(), pending = account();
        String id = activity(owner, REVIEW, REVIEW);
        approve(owner, id, join(owner, id, REVIEW));
        String attempt = join(member, id, REVIEW);
        approve(owner, id, attempt);
        String request = exitRequest(member, id, attempt, "2");
        join(pending, id, REVIEW);
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        var original = data(owner.get(base(id) + "/exit-requests")).get("items");
        String switchKey = key();
        var free = policy("2", "FREE", "  <b>自由退出</b>  ");
        var changed = data(exitPolicy(owner, id, switchKey, free));
        assertEquals("3", changed.at("/activity/configVersion").asText());
        assertEquals("FREE", changed.at("/activity/exitPolicy").asText());
        assertEquals("CLOSED", changed.at("/activity/registrationPhase").asText());
        assertEquals(REVIEW, changed.at("/activity/enrollmentMode").asText());
        assertEquals(2, changed.at("/activity/confirmedCount").asInt());
        assertEquals(3, changed.at("/activity/availableSeats").asInt());
        assertEquals("FREE", data(member.get(base(id))).get("exitPolicy").asText());
        assertEquals("FREE", data(owner.get(base(id) + "/participation-management")).at("/activity/exitPolicy").asText());
        assertTrue(data(member.get(base(id) + "/my-participation")).get("canExit").asBoolean());
        assertEquals(original, data(owner.get(base(id) + "/exit-requests")).get("items"));
        var history = data(owner.get(base(id) + "/changes")).at("/items/0");
        assertEquals("EXIT_POLICY_UPDATED", history.get("type").asText());
        assertEquals(json.valueToTree(Map.of("exitPolicy", REVIEW)), history.get("before"));
        assertEquals(json.valueToTree(Map.of("exitPolicy", "FREE")), history.get("after"));
        assertEquals("<b>自由退出</b>", history.get("reason").asText());
        assertEquals(1, data(owner.get(INBOX)).get("unreadCount").asInt());
        var notice = data(member.get(INBOX)).at("/items/0");
        assertEquals(history.get("changeId"), notice.get("changeId"));
        assertTrue(notice.get("readAt").isNull());
        assertEquals(0, data(pending.get(INBOX)).get("unreadCount").asInt());

        String noChangeKey = key();
        var noChange = policy("3", "FREE", "同一策略");
        var unchanged = data(exitPolicy(owner, id, noChangeKey, noChange));
        assertFalse(unchanged.get("changed").asBoolean());
        assertTrue(unchanged.get("changeId").isNull());
        assertEquals("3", unchanged.at("/activity/configVersion").asText());
        assertEquals(2, countNotices(id));
        data(exitPolicy(owner, id, key(), policy("3", REVIEW, "恢复审核")));
        assertEquals(original, data(owner.get(base(id) + "/exit-requests")).get("items"));
        assertEquals(request, data(member.get(base(id) + "/my-participation")).at("/currentExitRequest/exitRequestId").asText());
        error(member.send("POST", base(id) + "/registrations/" + attempt + "/exit-requests", key(),
            Map.of("expectedVersion", "3", "reason", "重复申请")), 409, "EXIT_REQUEST_PENDING");
        error(directExit(member, id, attempt, key(), "3"), 409, "EXIT_REVIEW_REQUIRED");

        var replay = exitPolicy(owner, id, switchKey, free);
        assertEquals("true", replay.headers().firstValue("Idempotency-Replayed").orElseThrow());
        assertEquals(changed, data(replay));
        assertEquals(unchanged, data(exitPolicy(owner, id, noChangeKey, noChange)));
        error(exitPolicy(owner, id, switchKey, policy("4", "FREE", "另一个命令")), 409, "IDEMPOTENCY_CONFLICT");
        assertEquals(4, countNotices(id));
    }

    @Test
    void directlyExitingClosesOnlyTheOldRequestAndPreservesItsHistoryAcrossRealReapplication() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, DIRECT, REVIEW), attempt = join(member, id, DIRECT);
        String request = exitRequest(member, id, attempt, "1"), exitKey = key();
        data(exitPolicy(owner, id, key(), policy("2", "FREE", "切换退出策略")));
        var before = data(member.get(base(id) + "/my-participation")).get("currentExitRequest");
        var exited = data(directExit(member, id, attempt, exitKey, "2"));
        assertEquals("EXITED", exited.at("/attempt/state").asText());
        assertEquals("3", exited.at("/attempt/version").asText());
        assertTrue(exited.at("/attempt/pendingExitRequestId").isNull());
        assertEquals("CLOSED_PARTICIPATION_ENDED", exited.at("/exitRequest/state").asText());
        assertEquals("2", exited.at("/exitRequest/version").asText());
        assertEquals(before.get("reason"), exited.at("/exitRequest/reason"));
        assertEquals(before.get("submittedAt"), exited.at("/exitRequest/submittedAt"));
        assertEquals(exited.at("/attempt/exitedAt"), exited.at("/exitRequest/resolvedAt"));
        assertTrue(exited.at("/exitRequest/reviewedAt").isNull());
        assertTrue(data(member.get(base(id) + "/my-participation")).get("currentAttempt").isNull());
        assertEquals(5, data(member.get(base(id))).get("availableSeats").asInt());
        var managed = data(owner.get(base(id) + "/exit-requests")).at("/items/0");
        assertEquals(request, managed.get("exitRequestId").asText());
        assertFalse(managed.get("isCurrent").asBoolean());
        assertFalse(managed.get("hasParticipation").asBoolean());
        String fresh = data(member.send("POST", base(id) + "/registrations", key(),
            Map.of("expectedEnrollmentMode", DIRECT, "expectedPreviousAttemptId", attempt))).at("/attempt/attemptId").asText();
        assertNotEquals(attempt, fresh);
        for (String action : List.of("approve", "reject", "withdraw")) {
            error(resolveExit("withdraw".equals(action) ? member : owner, id, request, action), 409, "STATE_CONFLICT");
        }
        error(directExit(member, id, attempt, key(), "2"), 409, "STATE_CONFLICT");
        assertEquals(exited, data(directExit(member, id, attempt, exitKey, "2")));
        assertEquals(fresh, data(member.get(base(id) + "/my-participation")).at("/currentAttempt/attemptId").asText());
        assertEquals(4, data(member.get(base(id))).get("availableSeats").asInt());
        assertEquals("CLOSED_PARTICIPATION_ENDED", jdbc.queryForObject(
            "SELECT state FROM exit_requests WHERE exit_request_id=?", String.class, request));
    }

    @Test
    void directExitAndReviewOrWithdrawalSerializeAndReleaseExactlyOnce() throws Exception {
        Browser owner = account(), member = account();
        for (String action : List.of("approve", "reject", "withdraw")) {
            String id = activity(owner, DIRECT, REVIEW), attempt = join(member, id, DIRECT);
            String request = exitRequest(member, id, attempt, "1");
            data(exitPolicy(owner, id, key(), policy("2", "FREE", "切换退出策略")));
            var results = parallel(List.of(() -> directExit(member, id, attempt, key(), "2"),
                () -> resolveExit("withdraw".equals(action) ? member : owner, id, request, action)));
            assertEquals(List.of(200, 409), results.stream().map(HttpResponse::statusCode).sorted().toList());
            if (results.getFirst().statusCode() == 200) {
                assertEquals("CLOSED_PARTICIPATION_ENDED", data(results.getFirst()).at("/exitRequest/state").asText());
            } else if (!"approve".equals(action)) {
                assertEquals(1, data(member.get(base(id))).get("confirmedCount").asInt());
                assertTrue(data(directExit(member, id, attempt, key(), "3")).get("exitRequest").isNull());
            }
            assertEquals(5, data(member.get(base(id))).get("availableSeats").asInt());
        }
    }

    @Test
    void resolvingTheOldRequestFirstLeavesOnlyTheCorrectDirectExitAvailable() throws Exception {
        Browser owner = account(), member = account();
        for (String action : List.of("approve", "reject", "withdraw")) {
            String id = activity(owner, DIRECT, REVIEW), attempt = join(member, id, DIRECT);
            String request = exitRequest(member, id, attempt, "1");
            data(exitPolicy(owner, id, key(), policy("2", "FREE", "切换退出策略")));
            var resolved = data(resolveExit("withdraw".equals(action) ? member : owner, id, request, action));
            error(directExit(member, id, attempt, key(), "2"), 409, "STATE_CONFLICT");
            if ("approve".equals(action)) {
                assertFalse(resolved.get("hasParticipation").asBoolean());
                error(directExit(member, id, attempt, key(), "3"), 409, "STATE_CONFLICT");
            } else {
                assertTrue(resolved.get("hasParticipation").asBoolean());
                assertEquals(4, data(member.get(base(id))).get("availableSeats").asInt());
                assertTrue(data(directExit(member, id, attempt, key(), "3")).get("exitRequest").isNull());
            }
            assertEquals(5, data(member.get(base(id))).get("availableSeats").asInt());
        }
    }

    @Test
    void exitPolicyAndExitCommandsUseTheStrategyThatWinsTheRootLock() throws Exception {
        Browser owner = account(), member = account();
        String free = activity(owner, DIRECT, "FREE"), first = join(member, free, DIRECT);
        var direct = parallel(List.of(() -> exitPolicy(owner, free, key(), policy("2", REVIEW, "切换须审核")),
            () -> directExit(member, free, first, key(), "1")));
        assertEquals(REVIEW, data(direct.getFirst()).at("/activity/exitPolicy").asText());
        if (direct.get(1).statusCode() != 200) error(direct.get(1), 409, "EXIT_REVIEW_REQUIRED");
        assertEquals(direct.get(1).statusCode() == 200 ? 0 : 1, data(member.get(base(free))).get("confirmedCount").asInt());
        assertEquals(direct.get(1).statusCode() == 200 ? 0 : 1, countNotices(free));
        String restricted = activity(owner, DIRECT, REVIEW), second = join(member, restricted, DIRECT);
        var request = parallel(List.of(() -> exitPolicy(owner, restricted, key(), policy("2", "FREE", "切换自由退出")),
            () -> member.send("POST", base(restricted) + "/registrations/" + second + "/exit-requests",
                key(), Map.of("expectedVersion", "1", "reason", "测试退出原因"))));
        assertEquals("FREE", data(request.getFirst()).at("/activity/exitPolicy").asText());
        if (request.get(1).statusCode() != 201) error(request.get(1), 409, "STATE_CONFLICT");
        var mine = data(member.get(base(restricted) + "/my-participation"));
        assertEquals(request.get(1).statusCode() != 201, mine.get("currentExitRequest").isNull());
        assertTrue(mine.get("hasParticipation").asBoolean());
    }

    @Test
    void exitPolicyValidationAndWriteFailuresHaveNoSideEffects() throws Exception {
        Browser owner = account(), member = account(), anonymous = new Browser();
        anonymous.refreshCsrf();
        String id = activity(owner, DIRECT, REVIEW);
        join(member, id, DIRECT);
        var valid = policy("2", "FREE", "变更策略");
        error(exitPolicy(anonymous, id, key(), valid), 401, "UNAUTHENTICATED");
        error(exitPolicy(member, id, key(), valid), 403, "FORBIDDEN");
        String csrf = owner.csrf;
        owner.csrf = null;
        error(exitPolicy(owner, id, key(), valid), 403, "CSRF_INVALID");
        owner.csrf = csrf;
        error(exitPolicy(owner, id, key(), policy("1", "FREE", "旧版本")), 409, "STATE_CONFLICT");
        error(exitPolicy(owner, id, key(), policy("2", "UNKNOWN", "说明")), 400, "VALIDATION_ERROR");
        error(exitPolicy(owner, id, key(), policy("2", "FREE", "　 ")), 400, "VALIDATION_ERROR");
        error(exitPolicy(owner, id, key(), policy("2", "FREE", "🙂".repeat(501))), 400, "VALIDATION_ERROR");
        for (String write : List.of("CHANGE", "NOTICE", "RECEIPT")) {
            String commandKey = key();
            error(exitPolicy(owner, id, commandKey, policy("2", "FREE", "INFO_TEST_FAIL_" + write)), 503, "RETRYABLE_FAILURE");
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, commandKey));
            assertEquals(REVIEW, data(member.get(base(id))).get("exitPolicy").asText());
            assertEquals(0, countNotices(id));
            assertEquals(0, data(owner.get(base(id) + "/changes")).get("items").size());
        }
        String allowed = key();
        var body = policy("2", "FREE", "🙂".repeat(500));
        var applied = data(exitPolicy(owner, id, allowed, body));
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 3 SECOND,starts_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        error(exitPolicy(owner, id, key(), policy("3", REVIEW, "已开始")), 409, "PROCESSING_CLOSED");
        assertEquals(applied, data(exitPolicy(owner, id, allowed, body)));
        assertEquals(1, countNotices(id));
    }

    @Test
    void exitPolicyRejectsCrossingStartDuringLockWaitOrBeforeCommit() throws Exception {
        Browser owner = account(), member = account();
        String waiting = activity(owner, DIRECT, REVIEW), delayed = activity(owner, DIRECT, REVIEW);
        join(member, delayed, DIRECT);
        try (var connection = Objects.requireNonNull(jdbc.getDataSource()).getConnection();
                var pool = Executors.newSingleThreadExecutor()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("""
                UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,
                    starts_at=UTC_TIMESTAMP(6)+INTERVAL 1 SECOND WHERE activity_id=?
                """)) {
                statement.setString(1, waiting);
                statement.executeUpdate();
                var response = pool.submit(() -> exitPolicy(owner, waiting, key(), policy("2", "FREE", "等待活动锁")));
                Thread.sleep(1300);
                assertFalse(response.isDone());
                connection.commit();
                error(response.get(5, TimeUnit.SECONDS), 409, "PROCESSING_CLOSED");
            } finally {
                connection.rollback();
            }
        }
        jdbc.update("""
            UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,
                starts_at=UTC_TIMESTAMP(6)+INTERVAL 2 SECOND WHERE activity_id=?
            """, delayed);
        String commandKey = key();
        error(exitPolicy(owner, delayed, commandKey, policy("2", "FREE", "TIME_TEST_CROSS_START")), 409, "PROCESSING_CLOSED");
        for (String id : List.of(waiting, delayed)) {
            var snapshot = data(owner.get(base(id)));
            assertEquals(REVIEW, snapshot.get("exitPolicy").asText());
            assertEquals("2", snapshot.get("configVersion").asText());
            assertTrue(data(owner.get(base(id) + "/changes")).get("items").isEmpty());
            assertEquals(0, countNotices(id));
        }
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, commandKey));
    }

    @Test
    void directExitRollsBackClosedRequestAndBothPointersOnWriteFailure() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, DIRECT, REVIEW), attempt = join(member, id, DIRECT);
        exitRequest(member, id, attempt, "1");
        data(exitPolicy(owner, id, key(), policy("2", "FREE", "切换退出策略")));
        var before = data(member.get(base(id) + "/my-participation"));
        for (String stage : List.of("CLOSE", "POINTER")) {
            jdbc.update("UPDATE activities SET title=? WHERE activity_id=?", "DIRECT_EXIT_FAIL_" + stage, id);
            String commandKey = key();
            error(directExit(member, id, attempt, commandKey, "2"), 503, "RETRYABLE_FAILURE");
            assertEquals(before, data(member.get(base(id) + "/my-participation")));
            assertEquals(1, data(member.get(base(id))).get("confirmedCount").asInt());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, commandKey));
        }
        jdbc.update("UPDATE activities SET title='退出恢复' WHERE activity_id=?", id);
        assertEquals("CLOSED_PARTICIPATION_ENDED", data(directExit(member, id, attempt, key(), "2")).at("/exitRequest/state").asText());
    }

    @Test
    void modeMigrationUsesOriginalNumericOrderAndOnlyNotifiesThePreviousRoster() throws Exception {
        Browser owner = account(), first = account(), second = account(), later = account(), former = account();
        String id = activity(owner, REVIEW, REVIEW, 2);
        String organizer = join(owner, id, REVIEW);
        approve(owner, id, organizer);
        exitRequest(owner, id, organizer, "2");
        String a = join(first, id, REVIEW), b = join(second, id, REVIEW), c = join(later, id, REVIEW);
        String history = join(former, id, REVIEW);
        data(withdraw(former, id, history, "1"));
        // 同一微秒内，数字受理顺序为 2、10、20。
        jdbc.update("UPDATE registration_attempts SET application_seq=10 WHERE attempt_id=?", b);
        jdbc.update("UPDATE registration_attempts SET application_seq=20 WHERE attempt_id=?", c);
        LocalDateTime stamp = jdbc.queryForObject("SELECT submitted_at FROM registration_attempts WHERE attempt_id=?",
            LocalDateTime.class, a);
        jdbc.update("UPDATE registration_attempts SET submitted_at=? WHERE attempt_id IN (?,?)", stamp, b, c);
        var firstBefore = current(first, id);
        var secondBefore = current(second, id);
        var organizerBefore = current(owner, id);
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        var outcome = data(mode(owner, id, key(), "2", DIRECT, "<em>按原顺序录入</em>"));
        assertEquals("3", outcome.at("/activity/configVersion").asText());
        assertEquals(DIRECT, outcome.at("/activity/enrollmentMode").asText());
        assertEquals(REVIEW, outcome.at("/activity/exitPolicy").asText());
        assertEquals("CLOSED", outcome.at("/activity/registrationPhase").asText());
        assertEquals(organizerBefore, current(owner, id));
        assertMigrated(firstBefore, current(first, id), "CONFIRMED", "2");
        assertMigrated(secondBefore, current(second, id), "WAITLISTED", "2");
        assertTrue(current(first, id).get("participationReviewedAt").isNull());
        assertEquals("WAITLISTED", current(later, id).get("state").asText());
        var managed = data(owner.get(base(id) + "/participation-management"));
        assertEquals(2, managed.at("/summary/confirmedCount").asInt());
        assertEquals(2, managed.at("/summary/waitlistedCount").asInt());
        assertEquals(0, managed.at("/summary/pendingCount").asInt());
        var queue = new java.util.ArrayList<String>();
        for (var item : managed.get("applications")) {
            if ("WAITLISTED".equals(item.get("state").asText())) queue.add(item.get("attemptId").asText());
        }
        assertEquals(List.of(b, c), queue);
        assertEquals("WITHDRAWN", data(former.get(base(id) + "/my-participation")).at("/latestAttempt/state").asText());
        assertEquals("ENROLLMENT_MODE_UPDATED", data(owner.get(INBOX)).at("/items/0/type").asText());
        assertEquals("<em>按原顺序录入</em>", data(owner.get(INBOX)).at("/items/0/reason").asText());
        assertEquals(1, countNotices(id));
        for (Browser applicant : List.of(first, second, later, former)) {
            assertEquals(0, data(applicant.get(INBOX)).get("unreadCount").asInt());
            error(applicant.get(base(id) + "/participation-management"), 403, "FORBIDDEN");
        }
        assertEquals(REVIEW, data(owner.get(base(id) + "/changes")).at("/items/0/before/enrollmentMode").asText());
    }

    @Test
    void switchingBackStopsAutomaticApprovalAndInvalidatesOldVersionsEvenAfterRoundTrips() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, REVIEW, "FREE", 1);
        String occupied = join(owner, id, REVIEW);
        approve(owner, id, occupied);
        String queued = join(member, id, REVIEW);
        var original = current(member, id);
        data(mode(owner, id, key(), "2", DIRECT, "改为先到先得"));
        assertMigrated(original, current(member, id), "WAITLISTED", "2");
        data(mode(owner, id, key(), "3", REVIEW, "恢复发起者审核"));
        assertMigrated(original, current(member, id), "PENDING", "3");
        error(owner.send("POST", base(id) + "/registrations/" + queued + "/approve", key(),
            Map.of("expectedVersion", "1")), 409, "STATE_CONFLICT");
        data(directExit(owner, id, occupied, key(), "2"));
        assertMigrated(original, current(member, id), "PENDING", "3");
        assertEquals(1, data(owner.get(base(id))).get("availableSeats").asInt());
        data(mode(owner, id, key(), "4", DIRECT, "按原序再次录入"));
        assertMigrated(original, current(member, id), "CONFIRMED", "4");
        assertEquals(0, data(owner.get(base(id))).get("availableSeats").asInt());
    }

    @Test
    void directExitWithAnOldRequestAndPromotionRollBackAsOneThenFillBeforeNewEnrollment() throws Exception {
        Browser owner = account(), member = account(), waiting = account(), newcomer = account();
        String id = activity(owner, REVIEW, REVIEW, 1);
        String occupied = join(member, id, REVIEW);
        approve(owner, id, occupied);
        exitRequest(member, id, occupied, "2");
        join(waiting, id, REVIEW);
        data(mode(owner, id, key(), "2", DIRECT, "启用队列"));
        data(exitPolicy(owner, id, key(), policy("3", "FREE", "允许直接退出")));
        var before = data(member.get(base(id) + "/my-participation"));
        var queued = current(waiting, id);
        String exitKey = key();
        jdbc.update("UPDATE activities SET title='QUEUE_MOVE_FAIL' WHERE activity_id=?", id);
        error(directExit(member, id, occupied, exitKey, "3"), 503, "RETRYABLE_FAILURE");
        assertEquals(before, data(member.get(base(id) + "/my-participation")));
        assertEquals(queued, current(waiting, id));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, exitKey));
        jdbc.update("UPDATE activities SET title='恢复补录' WHERE activity_id=?", id);

        var race = parallel(List.of(() -> directExit(member, id, occupied, exitKey, "3"),
            () -> newcomer.send("POST", base(id) + "/registrations", key(), Map.of("expectedEnrollmentMode", DIRECT))));
        var result = data(race.getFirst());
        error(race.get(1), 409, "CAPACITY_FULL");
        assertEquals("CLOSED_PARTICIPATION_ENDED", result.at("/exitRequest/state").asText());
        assertMigrated(queued, current(waiting, id), "CONFIRMED", "3");
        assertTrue(current(newcomer, id).isNull());
        assertEquals(1, data(owner.get(base(id))).get("confirmedCount").asInt());
        assertEquals(result, data(directExit(member, id, occupied, exitKey, "3")));
        assertEquals("3", current(waiting, id).get("version").asText());
    }

    @Test
    void exitApprovalAfterRegistrationClosesPromotesOldQueueAndDenialOrWithdrawalDoesNot() throws Exception {
        Browser owner = account(), member = account(), waiting = account(), newcomer = account();
        String id = activity(owner, REVIEW, REVIEW, 1);
        String occupied = join(member, id, REVIEW);
        approve(owner, id, occupied);
        join(waiting, id, REVIEW);
        data(mode(owner, id, key(), "2", DIRECT, "保留退出审核"));
        var queued = current(waiting, id);
        String rejected = exitRequest(member, id, occupied, "2");
        data(resolveExit(owner, id, rejected, "reject"));
        assertEquals(queued, current(waiting, id));
        String withdrawn = exitRequest(member, id, occupied, "4");
        data(resolveExit(member, id, withdrawn, "withdraw"));
        assertEquals(queued, current(waiting, id));
        String approved = exitRequest(member, id, occupied, "6");
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        var result = data(resolveExit(owner, id, approved, "approve"));
        assertEquals("EXITED", result.at("/attempt/state").asText());
        assertMigrated(queued, current(waiting, id), "CONFIRMED", "3");
        error(newcomer.send("POST", base(id) + "/registrations", key(), Map.of("expectedEnrollmentMode", DIRECT)),
            409, "REGISTRATION_CLOSED");
        error(member.send("POST", base(id) + "/registrations", key(),
            Map.of("expectedEnrollmentMode", DIRECT, "expectedPreviousAttemptId", occupied)), 409, "REGISTRATION_CLOSED");
    }

    @Test
    void waitlistWithdrawalRacesPromotionAndCanReapplyOnlyWithANewAttempt() throws Exception {
        Browser owner = account(), first = account(), second = account();
        String id = activity(owner, REVIEW, "FREE", 1);
        String occupied = join(owner, id, REVIEW);
        approve(owner, id, occupied);
        String queued = join(first, id, REVIEW), alternative = join(second, id, REVIEW);
        data(mode(owner, id, key(), "2", DIRECT, "启用候补"));
        var original = current(first, id);
        var results = parallel(List.of(() -> withdraw(first, id, queued, "2"),
            () -> directExit(owner, id, occupied, key(), "2")));
        data(results.get(1));
        if (results.getFirst().statusCode() == 200) {
            assertEquals("WITHDRAWN", data(results.getFirst()).at("/attempt/state").asText());
            assertEquals("CONFIRMED", current(second, id).get("state").asText());
        } else {
            error(results.getFirst(), 409, "STATE_CONFLICT");
            assertEquals("CONFIRMED", current(first, id).get("state").asText());
            data(directExit(first, id, queued, key(), "3"));
        }
        assertEquals("CONFIRMED", current(second, id).get("state").asText());
        data(directExit(second, id, alternative, key(), "3"));
        var retry = data(first.send("POST", base(id) + "/registrations", key(),
            Map.of("expectedEnrollmentMode", DIRECT, "expectedPreviousAttemptId", queued))).get("attempt");
        assertNotEquals(original.get("attemptId"), retry.get("attemptId"));
        assertTrue(Long.parseLong(retry.get("applicationSeq").asText()) > Long.parseLong(original.get("applicationSeq").asText()));
        assertEquals("1", retry.get("version").asText());
        error(withdraw(first, id, queued, "2"), 409, "STATE_CONFLICT");
    }

    @Test
    void modeChangePermissionNoopEmptyQueuesAndOriginalReceiptsKeepTheirBoundaries() throws Exception {
        Browser owner = account(), outsider = account(), anonymous = new Browser();
        anonymous.refreshCsrf();
        String id = activity(owner, REVIEW, "FREE", 1), original = key(), unchanged = key();
        error(mode(anonymous, id, key(), "2", DIRECT, "说明"), 401, "UNAUTHENTICATED");
        error(mode(outsider, id, key(), "2", DIRECT, "说明"), 403, "FORBIDDEN");
        String csrf = owner.csrf;
        owner.csrf = null;
        error(mode(owner, id, key(), "2", DIRECT, "说明"), 403, "CSRF_INVALID");
        owner.csrf = csrf;
        error(mode(owner, id, key(), "2", DIRECT, "　"), 400, "VALIDATION_ERROR");
        error(mode(owner, id, key(), "2", "UNKNOWN", "说明"), 400, "VALIDATION_ERROR");
        error(mode(owner, id, key(), "2", DIRECT, "🙂".repeat(501)), 400, "VALIDATION_ERROR");
        error(mode(owner, id, key(), "1", DIRECT, "旧版本"), 409, "STATE_CONFLICT");
        var noop = data(mode(owner, id, unchanged, "2", REVIEW, "无变化"));
        assertFalse(noop.get("changed").asBoolean());
        var changed = data(mode(owner, id, original, "2", DIRECT, "🙂".repeat(500)));
        assertEquals("3", changed.at("/activity/configVersion").asText());
        error(outsider.send("POST", base(id) + "/registrations", key(), Map.of("expectedEnrollmentMode", REVIEW)),
            409, "STATE_CONFLICT");
        data(mode(owner, id, key(), "3", REVIEW, "切回审核"));
        error(outsider.send("POST", base(id) + "/registrations", key(), Map.of("expectedEnrollmentMode", DIRECT)),
            409, "STATE_CONFLICT");
        assertEquals(noop, data(mode(owner, id, unchanged, "2", REVIEW, "无变化")));
        var replay = mode(owner, id, original, "2", DIRECT, "🙂".repeat(500));
        assertEquals("true", replay.headers().firstValue("Idempotency-Replayed").orElseThrow());
        assertEquals(changed, data(replay));
        error(mode(owner, id, original, "4", DIRECT, "同键异命令"), 409, "IDEMPOTENCY_CONFLICT");
        assertEquals(0, countNotices(id));
        assertEquals(2, data(owner.get(base(id) + "/changes")).get("items").size());
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 2 SECOND,starts_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        error(mode(owner, id, key(), "4", DIRECT, "活动已开始"), 409, "PROCESSING_CLOSED");
        assertEquals(changed, data(mode(owner, id, original, "2", DIRECT, "🙂".repeat(500))));
    }

    @Test
    void failedModeChangesRollBackMigrationNotificationsAndReceiptsIncludingCrossingStart() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, REVIEW, "FREE", 2);
        approve(owner, id, join(owner, id, REVIEW));
        join(member, id, REVIEW);
        var original = current(member, id);
        for (String reason : List.of("INFO_TEST_FAIL_CHANGE", "INFO_TEST_FAIL_NOTICE", "INFO_TEST_FAIL_RECEIPT", "TIME_TEST_CROSS_START")) {
            if (reason.startsWith("TIME")) {
                jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,starts_at=UTC_TIMESTAMP(6)+INTERVAL 2 SECOND WHERE activity_id=?", id);
            }
            String modeKey = key();
            boolean crossing = reason.startsWith("TIME");
            error(mode(owner, id, modeKey, "2", DIRECT, reason), crossing ? 409 : 503,
                crossing ? "PROCESSING_CLOSED" : "RETRYABLE_FAILURE");
            assertEquals(original, current(member, id));
            var activity = data(owner.get(base(id)));
            assertEquals(REVIEW, activity.get("enrollmentMode").asText());
            assertEquals("2", activity.get("configVersion").asText());
            assertEquals(1, activity.get("confirmedCount").asInt());
            assertEquals(0, countNotices(id));
            assertTrue(data(owner.get(base(id) + "/changes")).get("items").isEmpty());
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, modeKey));
        }
    }

    @Test
    void withdrawalAfterCloseLeavesHistoryAndPromotionSkipsThatAttempt() throws Exception {
        Browser owner = account(), first = account(), second = account();
        String id = activity(owner, REVIEW, "FREE", 1), occupied = join(owner, id, REVIEW);
        approve(owner, id, occupied);
        String withdrawn = join(first, id, REVIEW);
        join(second, id, REVIEW);
        data(mode(owner, id, key(), "2", DIRECT, "启用候补"));
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        data(withdraw(first, id, withdrawn, "2"));
        assertTrue(current(first, id).isNull());
        assertEquals("WITHDRAWN", data(first.get(base(id) + "/my-participation/history")).at("/items/0/attempt/state").asText());
        assertEquals("WAITLISTED", current(second, id).get("state").asText());
        assertEquals(0, data(owner.get(base(id))).get("availableSeats").asInt());
        data(directExit(owner, id, occupied, key(), "2"));
        assertEquals("CONFIRMED", current(second, id).get("state").asText());
        error(first.send("POST", base(id) + "/registrations", key(),
            Map.of("expectedEnrollmentMode", DIRECT, "expectedPreviousAttemptId", withdrawn)), 409, "REGISTRATION_CLOSED");
    }

    @Test
    void modeSwitchRacingAnOldPageDoesNotSilentlyConvertItsCommand() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, REVIEW, "FREE", 1), original = key();
        var intent = Map.of("expectedEnrollmentMode", REVIEW);
        var results = parallel(List.of(() -> mode(owner, id, key(), "2", DIRECT, "按序接纳旧申请"),
            () -> member.send("POST", base(id) + "/registrations", original, intent)));
        data(results.getFirst());
        if (results.get(1).statusCode() == 201) {
            var receipt = data(results.get(1));
            assertEquals("PENDING", receipt.at("/attempt/state").asText());
            assertMigrated(receipt.get("attempt"), current(member, id), "CONFIRMED", "2");
            assertEquals(receipt, data(member.send("POST", base(id) + "/registrations", original, intent)));
        } else {
            error(results.get(1), 409, "STATE_CONFLICT");
            assertTrue(current(member, id).isNull());
        }
        error(member.send("POST", base(id) + "/registrations", key(), intent), 409, "STATE_CONFLICT");
    }

    @Test
    void modeSwitchWaitingForTheActivityLockCannotCrossStart() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, REVIEW, "FREE", 1), commandKey = key();
        join(member, id, REVIEW);
        var before = current(member, id);
        try (var connection = Objects.requireNonNull(jdbc.getDataSource()).getConnection();
                var pool = Executors.newSingleThreadExecutor()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("""
                UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,
                    starts_at=UTC_TIMESTAMP(6)+INTERVAL 1 SECOND WHERE activity_id=?
                """)) {
                statement.setString(1, id);
                statement.executeUpdate();
                var response = pool.submit(() -> mode(owner, id, commandKey, "2", DIRECT, "等待活动锁"));
                Thread.sleep(1300);
                assertFalse(response.isDone());
                connection.commit();
                error(response.get(5, TimeUnit.SECONDS), 409, "PROCESSING_CLOSED");
            } finally {
                connection.rollback();
            }
        }
        assertEquals(before, current(member, id));
        assertEquals(REVIEW, data(owner.get(base(id))).get("enrollmentMode").asText());
        assertTrue(data(owner.get(base(id) + "/changes")).get("items").isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, commandKey));
    }

    @Test
    void capacityReductionAfterCloseKeepsConfirmedAndPendingExitAndRejectsBelowOccupied() throws Exception {
        Browser owner = account(), exiting = account();
        String id = activity(owner, DIRECT, REVIEW, 3);
        join(owner, id, DIRECT);
        String attempt = join(exiting, id, DIRECT);
        exitRequest(exiting, id, attempt, "1");
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        var before = data(exiting.get(base(id) + "/my-participation"));
        error(capacity(owner, id, key(), "2", 1, "低于已占人数"), 409, "STATE_CONFLICT");
        assertEquals(0, countNotices(id));
        assertEquals("2", data(owner.get(base(id))).get("configVersion").asText());
        var changed = data(capacity(owner, id, key(), "2", 2, "　缩容说明　"));
        assertCapacity(changed.get("activity"), 2, 2);
        assertEquals("3", changed.at("/activity/configVersion").asText());
        assertEquals("CLOSED", changed.at("/activity/registrationPhase").asText());
        assertCapacity(data(owner.get(base(id) + "/participation-management")).get("summary"), 2, 2);
        assertEquals(before, data(exiting.get(base(id) + "/my-participation")));
        for (Browser recipient : List.of(owner, exiting)) {
            var notice = data(recipient.get(INBOX)).at("/items/0");
            assertEquals("CAPACITY_UPDATED", notice.get("type").asText());
            assertEquals("缩容说明", notice.get("reason").asText());
            assertTrue(notice.get("readAt").isNull());
        }
        var history = data(owner.get(base(id) + "/changes")).at("/items/0");
        assertEquals(json.readTree("{\"capacity\":3}"), history.get("before"));
        assertEquals(json.readTree("{\"capacity\":2}"), history.get("after"));
        assertEquals(2, countNotices(id));
    }

    @Test
    void capacityIncreaseAfterClosePromotesInOriginalOrderAndNotifiesOnlyThePriorRoster() throws Exception {
        Browser owner = account(), first = account(), second = account(), last = account(), former = account();
        String id = activity(owner, REVIEW, "FREE", 1);
        approve(owner, id, join(owner, id, REVIEW));
        String a = join(first, id, REVIEW), b = join(second, id, REVIEW), c = join(last, id, REVIEW);
        String history = join(former, id, REVIEW);
        data(withdraw(former, id, history, "1"));
        jdbc.update("UPDATE registration_attempts SET application_seq=10 WHERE attempt_id=?", b);
        jdbc.update("UPDATE registration_attempts SET application_seq=20 WHERE attempt_id=?", c);
        var stamp = jdbc.queryForObject("SELECT submitted_at FROM registration_attempts WHERE attempt_id=?", LocalDateTime.class, a);
        jdbc.update("UPDATE registration_attempts SET submitted_at=? WHERE attempt_id IN (?,?)", stamp, b, c);
        data(mode(owner, id, key(), "2", DIRECT, "迁移候补"));
        var firstBefore = current(first, id);
        var secondBefore = current(second, id);
        var lastBefore = current(last, id);
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        var result = data(capacity(owner, id, key(), "3", 3, "扩容补录"));
        assertCapacity(result.get("activity"), 3, 3);
        assertEquals("CLOSED", result.at("/activity/registrationPhase").asText());
        assertMigrated(firstBefore, current(first, id), "CONFIRMED", "3");
        assertMigrated(secondBefore, current(second, id), "CONFIRMED", "3");
        assertEquals(lastBefore, current(last, id));
        assertEquals("WITHDRAWN", data(former.get(base(id) + "/my-participation")).at("/latestAttempt/state").asText());
        error(former.send("POST", base(id) + "/registrations", key(),
            Map.of("expectedEnrollmentMode", DIRECT, "expectedPreviousAttemptId", history)), 409, "REGISTRATION_CLOSED");
        assertEquals(1, data(owner.get(base(id) + "/participation-management")).at("/summary/waitlistedCount").asInt());
        assertEquals(2, countNotices(id));
        assertEquals("CAPACITY_UPDATED", data(owner.get(INBOX)).at("/items/0/type").asText());
        for (Browser applicant : List.of(first, second, last, former)) {
            assertEquals(0, data(applicant.get(INBOX)).get("unreadCount").asInt());
        }
    }

    @Test
    void capacityValidatesIntegerPermissionsAndReplaysBeforeNewExecutionChecks() throws Exception {
        Browser owner = account(), member = account(), anonymous = new Browser();
        anonymous.refreshCsrf();
        String id = activity(owner, REVIEW, "FREE", 1);
        error(capacity(anonymous, id, key(), "2", 2, "说明"), 401, "UNAUTHENTICATED");
        error(capacity(member, id, key(), "2", 2, "说明"), 403, "FORBIDDEN");
        String csrf = owner.csrf;
        owner.csrf = null;
        error(capacity(owner, id, key(), "2", 2, "说明"), 403, "CSRF_INVALID");
        owner.csrf = csrf;
        for (Object amount : List.of(0, -1, 1.0, 1.5, 2147483648L, new java.math.BigInteger("9223372036854775808"), "2")) {
            error(capacity(owner, id, key(), "2", amount, "说明"), 400, "VALIDATION_ERROR");
        }
        error(capacity(owner, id, key(), "2", 2, "　"), 400, "VALIDATION_ERROR");
        error(capacity(owner, id, key(), "2", 2, "🙂".repeat(501)), 400, "VALIDATION_ERROR");
        var noop = data(capacity(owner, id, key(), "2", 1, "相同容量"));
        assertFalse(noop.get("changed").asBoolean());
        assertTrue(noop.get("changeId").isNull());
        assertEquals("2", noop.at("/activity/configVersion").asText());
        String originalKey = key(), reason = "🙂".repeat(500);
        var changed = data(capacity(owner, id, originalKey, "2", Integer.MAX_VALUE, reason));
        assertCapacity(changed.get("activity"), Integer.MAX_VALUE, 0);
        join(member, id, REVIEW);
        var pending = current(member, id);
        error(capacity(owner, id, key(), "2", 2, "旧版本"), 409, "STATE_CONFLICT");
        data(capacity(owner, id, key(), "3", 2, "缩容"));
        assertCapacity(data(capacity(owner, id, key(), "4", 3, "审核模式扩容")).get("activity"), 3, 0);
        assertEquals(pending, current(member, id));
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 2 SECOND,starts_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);
        error(capacity(owner, id, key(), "5", 3, "活动已开始"), 409, "PROCESSING_CLOSED");
        var replay = capacity(owner, id, originalKey, "2", Integer.MAX_VALUE, reason);
        assertEquals("true", replay.headers().firstValue("Idempotency-Replayed").orElseThrow());
        assertEquals(changed, data(replay));
        error(capacity(owner, id, originalKey, "2", 2, reason), 409, "IDEMPOTENCY_CONFLICT");
        assertEquals(0, countNotices(id));
        assertEquals(3, data(owner.get(base(id) + "/changes")).get("items").size());
    }

    @Test
    void capacityIncreaseRacingAnEnrollmentAndModeSwitchKeepsTheOriginalQueueFirst() throws Exception {
        Browser owner = account(), first = account(), newcomer = account();
        String id = activity(owner, REVIEW, "FREE", 1);
        approve(owner, id, join(owner, id, REVIEW));
        join(first, id, REVIEW);
        data(mode(owner, id, key(), "2", DIRECT, "先到先得"));
        var responses = parallel(List.of(
            () -> capacity(owner, id, key(), "3", 2, "扩容"),
            () -> mode(owner, id, key(), "3", REVIEW, "切回审核"),
            () -> newcomer.send("POST", base(id) + "/registrations", key(), Map.of("expectedEnrollmentMode", DIRECT))));
        assertEquals(409, responses.get(2).statusCode(), responses.get(2).body());
        assertTrue(current(newcomer, id).isNull());
        var managed = data(owner.get(base(id) + "/participation-management"));
        if (responses.get(0).statusCode() == 200) {
            error(responses.get(1), 409, "STATE_CONFLICT");
            assertEquals("CONFIRMED", current(first, id).get("state").asText());
            assertCapacity(managed.get("summary"), 2, 2);
        } else {
            error(responses.get(0), 409, "STATE_CONFLICT");
            data(responses.get(1));
            assertEquals("PENDING", current(first, id).get("state").asText());
            assertCapacity(managed.get("summary"), 1, 1);
        }
    }

    @Test
    void capacityReductionAndApprovalUseTheOccupiedCountAtTheirActualPosition() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, REVIEW, "FREE", 2);
        approve(owner, id, join(owner, id, REVIEW));
        String attempt = join(member, id, REVIEW);
        var results = parallel(List.of(
            () -> capacity(owner, id, key(), "2", 1, "缩容"),
            () -> owner.send("POST", base(id) + "/registrations/" + attempt + "/approve", key(), Map.of("expectedVersion", "1"))));
        var activity = data(owner.get(base(id)));
        if (results.get(0).statusCode() == 200) {
            error(results.get(1), 409, "CAPACITY_FULL");
            assertCapacity(activity, 1, 1);
            assertEquals("PENDING", current(member, id).get("state").asText());
        } else {
            error(results.get(0), 409, "STATE_CONFLICT");
            data(results.get(1));
            assertCapacity(activity, 2, 2);
            assertEquals("CONFIRMED", current(member, id).get("state").asText());
        }
    }

    @Test
    void capacityIncreaseAndWithdrawOrExitSerializeWithoutPromotingAWithdrawnAttempt() throws Exception {
        Browser owner = account(), head = account(), next = account(), last = account();
        String id = activity(owner, REVIEW, "FREE", 1);
        String organizer = join(owner, id, REVIEW);
        approve(owner, id, organizer);
        String first = join(head, id, REVIEW);
        join(next, id, REVIEW);
        join(last, id, REVIEW);
        data(mode(owner, id, key(), "2", DIRECT, "迁移候补"));
        var results = parallel(List.of(
            () -> capacity(owner, id, key(), "3", 2, "扩容"),
            () -> withdraw(head, id, first, "2"),
            () -> directExit(owner, id, organizer, key(), "2")));
        data(results.get(0));
        data(results.get(2));
        assertCapacity(data(owner.get(base(id))), 2, 2);
        assertEquals("CONFIRMED", current(next, id).get("state").asText());
        if (results.get(1).statusCode() == 200) {
            assertEquals("WITHDRAWN", data(head.get(base(id) + "/my-participation")).at("/latestAttempt/state").asText());
            assertEquals("CONFIRMED", current(last, id).get("state").asText());
        } else {
            error(results.get(1), 409, "STATE_CONFLICT");
            assertEquals("CONFIRMED", current(head, id).get("state").asText());
            assertEquals("WAITLISTED", current(last, id).get("state").asText());
        }
    }

    @Test
    void capacityIncreaseRollsBackPromotionHistoryNoticesAndReceiptOnEachFailure() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, REVIEW, "FREE", 1);
        approve(owner, id, join(owner, id, REVIEW));
        join(member, id, REVIEW);
        data(mode(owner, id, key(), "2", DIRECT, "迁移候补"));
        var before = current(member, id);
        var changes = data(owner.get(base(id) + "/changes"));
        for (String reason : List.of("候补写入失败", "INFO_TEST_FAIL_CHANGE", "INFO_TEST_FAIL_NOTICE",
                "INFO_TEST_FAIL_RECEIPT", "TIME_TEST_CROSS_START")) {
            boolean crossing = reason.startsWith("TIME");
            if (crossing) {
                jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,starts_at=UTC_TIMESTAMP(6)+INTERVAL 2 SECOND WHERE activity_id=?", id);
            }
            jdbc.update("UPDATE activities SET title=? WHERE activity_id=?",
                "候补写入失败".equals(reason) ? "QUEUE_MOVE_FAIL" : "测试活动", id);
            String commandKey = key();
            error(capacity(owner, id, commandKey, "3", 2, reason), crossing ? 409 : 503,
                crossing ? "PROCESSING_CLOSED" : "RETRYABLE_FAILURE");
            assertEquals(before, current(member, id));
            var activity = data(owner.get(base(id)));
            assertCapacity(activity, 1, 1);
            assertEquals("3", activity.get("configVersion").asText());
            assertEquals(changes, data(owner.get(base(id) + "/changes")));
            assertEquals(1, countNotices(id));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, commandKey));
        }
    }

    @Test
    void cancellationPreservesConfirmedHistoryAndClosesWaitingAndPendingExit() throws Exception {
        Browser owner = account(), member = account(), waiting = account(), former = account();
        String id = activity(owner, REVIEW, REVIEW, 2);
        String ownerAttempt = join(owner, id, REVIEW), memberAttempt = join(member, id, REVIEW);
        approve(owner, id, ownerAttempt);
        approve(owner, id, memberAttempt);
        String waitingAttempt = join(waiting, id, REVIEW), formerAttempt = join(former, id, REVIEW);
        data(withdraw(former, id, formerAttempt, "1"));
        String exitId = exitRequest(member, id, memberAttempt, "2");
        data(mode(owner, id, key(), "2", DIRECT, "准备候补"));
        var waitingBefore = current(waiting, id);
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?", id);

        var cancelled = data(cancel(owner, id, key(), "3", "　<em>场地停用</em>　"));
        var detail = data(new Browser().get(base(id)));
        var publicSnapshot = (tools.jackson.databind.node.ObjectNode) detail.deepCopy();
        publicSnapshot.put("serverTime", cancelled.at("/activity/serverTime").asText());
        assertEquals(cancelled.get("activity"), publicSnapshot);
        assertEquals("CANCELLED", detail.get("status").asText());
        assertEquals("CANCELLED", detail.get("registrationPhase").asText());
        assertEquals(2, detail.get("capacity").asInt());
        assertEquals(2, detail.get("confirmedCount").asInt());
        assertTrue(detail.get("availableSeats").isNull());
        assertEquals("<em>场地停用</em>", detail.get("cancellationReason").asText());
        assertEquals("4", detail.get("configVersion").asText());
        String cancelledAt = detail.get("cancelledAt").asText();

        var memberMine = data(member.get(base(id) + "/my-participation"));
        assertEquals(memberAttempt, memberMine.at("/currentAttempt/attemptId").asText());
        assertEquals("CONFIRMED", memberMine.at("/currentAttempt/state").asText());
        assertEquals("4", memberMine.at("/currentAttempt/version").asText());
        assertTrue(memberMine.at("/currentAttempt/exitedAt").isNull());
        assertTrue(memberMine.at("/currentAttempt/pendingExitRequestId").isNull());
        assertTrue(memberMine.get("processingClosed").asBoolean());
        assertFalse(memberMine.get("hasParticipation").asBoolean());
        assertFalse(memberMine.get("canExit").asBoolean());
        assertTrue(memberMine.get("currentExitRequest").isNull());
        assertEquals(exitId, memberMine.at("/latestExitRequest/exitRequestId").asText());
        assertEquals("CLOSED_ACTIVITY_CANCELLED", memberMine.at("/latestExitRequest/state").asText());
        assertEquals("2", memberMine.at("/latestExitRequest/version").asText());
        assertEquals(cancelledAt, memberMine.at("/latestExitRequest/resolvedAt").asText());
        assertTrue(memberMine.at("/latestExitRequest/reviewedAt").isNull());
        assertEquals(ownerAttempt, current(owner, id).get("attemptId").asText());
        assertEquals("2", current(owner, id).get("version").asText());

        var waitHistory = data(waiting.get(base(id) + "/my-participation/history"));
        assertTrue(waitHistory.get("currentAttemptId").isNull());
        assertEquals(waitingAttempt, waitHistory.at("/items/0/attempt/attemptId").asText());
        assertMigrated(waitingBefore, waitHistory.at("/items/0/attempt"), "CLOSED_ACTIVITY_CANCELLED", "3");
        assertEquals(cancelledAt, waitHistory.at("/items/0/endedAt").asText());
        assertTrue(waitHistory.at("/items/0/attempt/withdrawnAt").isNull());
        assertEquals("WITHDRAWN", data(former.get(base(id) + "/my-participation/history")).at("/items/0/attempt/state").asText());
        var group = data(member.get("/api/my/participations")).at("/items/0");
        assertEquals(id, group.at("/activity/activityId").asText());
        assertFalse(group.at("/myParticipation/hasParticipation").asBoolean());
        var management = data(owner.get(base(id) + "/participation-management"));
        assertEquals(2, management.get("roster").size());
        assertEquals(0, management.at("/summary/waitlistedCount").asInt());
        assertTrue(management.at("/summary/availableSeats").isNull());
        var managedExit = data(owner.get(base(id) + "/exit-requests"));
        assertTrue(managedExit.get("processingClosed").asBoolean());
        assertFalse(managedExit.at("/items/0/hasParticipation").asBoolean());
        error(waiting.get(base(id) + "/exit-requests"), 403, "FORBIDDEN");
        error(waiting.get(base(id) + "/participation-management"), 403, "FORBIDDEN");
        assertFalse(detail.has("roster"));
        assertFalse(detail.has("exitRequest"));
        var change = data(owner.get(base(id) + "/changes")).at("/items/0");
        assertEquals("PUBLISHED", change.at("/before/status").asText());
        assertTrue(change.at("/before/cancellationReason").isNull());
        assertTrue(change.at("/before/cancelledAt").isNull());
        assertEquals("CANCELLED", change.at("/after/status").asText());
        assertEquals(cancelledAt, change.at("/after/cancelledAt").asText());
        for (Browser recipient : List.of(owner, member)) {
            var notice = data(recipient.get(INBOX)).at("/items/0");
            assertEquals("ACTIVITY_CANCELLED", notice.get("type").asText());
            assertEquals(change.get("changeId"), notice.get("changeId"));
            assertEquals("/activities/" + id, notice.get("activityPath").asText());
            assertTrue(notice.get("readAt").isNull());
            data(recipient.send("POST", INBOX + "/" + notice.get("notificationId").asText() + "/read", null, null));
            assertFalse(data(recipient.get(INBOX)).at("/items/0/readAt").isNull());
        }
        assertEquals(0, data(waiting.get(INBOX)).get("unreadCount").asInt());
        assertEquals(0, data(former.get(INBOX)).get("unreadCount").asInt());
    }

    @Test
    void cancellationBlocksAllNewActivityCommandsButKeepsOriginalReceipts() throws Exception {
        Browser owner = account(), member = account(), pending = account(), former = account();
        String id = activity(owner, REVIEW, REVIEW, 2), api = base(id);
        String originalKey = key();
        var enrollment = Map.of("expectedEnrollmentMode", REVIEW);
        var original = data(pending.send("POST", api + "/registrations", originalKey, enrollment));
        String pendingAttempt = original.at("/attempt/attemptId").asText();
        String memberAttempt = join(member, id, REVIEW), formerAttempt = join(former, id, REVIEW);
        approve(owner, id, memberAttempt);
        data(withdraw(former, id, formerAttempt, "1"));
        String exit = exitRequest(member, id, memberAttempt, "2");
        var originalInfo = Map.of("title", "取消前标题", "expectedConfigVersion", "2", "reason", "更正");
        String infoKey = key();
        var info = data(update(owner, id, infoKey, originalInfo));
        var outcome = data(cancel(owner, id, key(), "3", "取消"));
        assertEquals("CLOSED_ACTIVITY_CANCELLED", data(pending.get(api + "/my-participation")).at("/latestAttempt/state").asText());
        assertEquals(original, data(pending.send("POST", api + "/registrations", originalKey, enrollment)));
        assertEquals(info, data(update(owner, id, infoKey, originalInfo)));

        error(former.send("POST", api + "/registrations", key(),
            Map.of("expectedEnrollmentMode", REVIEW, "expectedPreviousAttemptId", formerAttempt)), 409, "PROCESSING_CLOSED");
        error(withdraw(pending, id, pendingAttempt, "2"), 409, "STATE_CONFLICT");
        error(directExit(member, id, memberAttempt, key(), "4"), 409, "PROCESSING_CLOSED");
        for (String action : List.of("approve", "reject")) {
            error(owner.send("POST", api + "/registrations/" + pendingAttempt + "/" + action, key(),
                Map.of("expectedVersion", "2")), 409, "STATE_CONFLICT");
            error(resolveExit(owner, id, exit, action), 409, "STATE_CONFLICT");
        }
        error(member.send("POST", api + "/exit-requests/" + exit + "/withdraw", key(), Map.of("expectedVersion", "2")), 409, "STATE_CONFLICT");
        error(member.send("POST", api + "/registrations/" + memberAttempt + "/exit-requests", key(),
            Map.of("expectedVersion", "4", "reason", "新退出")), 409, "STATE_CONFLICT");
        error(update(owner, id, key(), Map.of("title", "新标题", "expectedConfigVersion", "4", "reason", "编辑")), 409, "STATE_CONFLICT");
        error(announce(owner, id, key(), announcement("4", null, "新公告", "编辑")), 409, "STATE_CONFLICT");
        error(reschedule(owner, id, key(), Map.of("expectedConfigVersion", "4", "reason", "改期")), 409, "STATE_CONFLICT");
        error(exitPolicy(owner, id, key(), policy("4", "FREE", "改退出策略")), 409, "STATE_CONFLICT");
        error(mode(owner, id, key(), "4", DIRECT, "改模式"), 409, "STATE_CONFLICT");
        error(capacity(owner, id, key(), "4", 4, "扩容"), 409, "STATE_CONFLICT");
        assertEquals(outcome.at("/activity/configVersion"), data(owner.get(api)).get("configVersion"));
        assertEquals(2, data(owner.get(api + "/changes")).get("items").size());
    }

    @Test
    void cancellationValidatesOwnershipVersionReasonAndDifferentKeyRepeat() throws Exception {
        Browser owner = account(), outsider = account(), anonymous = new Browser();
        anonymous.refreshCsrf();
        String id = activity(owner, REVIEW, "FREE", 1);
        error(cancel(anonymous, id, key(), "2", "原因"), 401, "UNAUTHENTICATED");
        error(cancel(outsider, id, key(), "2", "原因"), 403, "FORBIDDEN");
        String csrf = owner.csrf;
        owner.csrf = null;
        error(cancel(owner, id, key(), "2", "原因"), 403, "CSRF_INVALID");
        owner.csrf = csrf;
        error(cancel(owner, id, key(), "1", "旧版本"), 409, "STATE_CONFLICT");
        error(cancel(owner, id, key(), "2", "　"), 400, "VALIDATION_ERROR");
        error(cancel(owner, id, key(), "2", "🙂".repeat(501)), 400, "VALIDATION_ERROR");
        String command = key(), reason = "🙂".repeat(500);
        var original = data(cancel(owner, id, command, "2", "　" + reason + "　"));
        var repeat = cancel(owner, id, key(), "2", reason);
        error(repeat, 409, "STATE_CONFLICT");
        assertEquals("活动已取消", json.readTree(repeat.body()).at("/error/message").asText());
        var replay = cancel(owner, id, command, "2", reason);
        assertEquals("true", replay.headers().firstValue("Idempotency-Replayed").orElseThrow());
        assertEquals(original, data(replay));
        error(cancel(owner, id, command, "2", "异载荷"), 409, "IDEMPOTENCY_CONFLICT");
        assertEquals(1, data(owner.get(base(id) + "/changes")).get("items").size());
        assertEquals(0, countNotices(id));
    }

    @Test
    void cancellationListGloballySortsCancelledActivitiesByPublicationTimeAndNumericId() throws Exception {
        Browser owner = account();
        String open = activity(owner, DIRECT, "FREE"), oldest = activity(owner, DIRECT, "FREE");
        String sameTime = activity(owner, DIRECT, "FREE"), sameTimeLaterId = activity(owner, DIRECT, "FREE");
        jdbc.update("UPDATE activities SET published_at='2026-01-01 00:00:00' WHERE activity_id=?", open);
        jdbc.update("UPDATE activities SET published_at='2026-01-02 00:00:00' WHERE activity_id=?", oldest);
        jdbc.update("UPDATE activities SET published_at='2026-01-03 00:00:00' WHERE activity_id IN (?,?)", sameTime, sameTimeLaterId);
        for (String id : List.of(oldest, sameTime, sameTimeLaterId)) data(cancel(owner, id, key(), "2", "取消"));
        var items = data(new Browser().get("/api/activities")).get("items");
        var selected = new java.util.ArrayList<String>();
        var tracked = List.of(open, oldest, sameTime, sameTimeLaterId);
        boolean foundCancelled = false;
        for (var row : items) {
            boolean cancelled = "CANCELLED".equals(row.get("status").asText());
            assertTrue(cancelled || !foundCancelled);
            foundCancelled |= cancelled;
            String id = row.get("activityId").asText();
            if (tracked.contains(id)) selected.add(id);
        }
        assertEquals(List.of(open, sameTimeLaterId, sameTime, oldest), selected);
    }

    @Test
    void cancellationAndEnrollmentSerializeBeforeClosingAnyNewPendingApplication() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, REVIEW, "FREE");
        var results = parallel(List.of(
            () -> cancel(owner, id, key(), "2", "取消"),
            () -> member.send("POST", base(id) + "/registrations", key(), Map.of("expectedEnrollmentMode", REVIEW))));
        data(results.getFirst());
        var mine = data(member.get(base(id) + "/my-participation"));
        assertTrue(mine.get("currentAttempt").isNull());
        if (results.get(1).statusCode() == 201) {
            assertEquals("CLOSED_ACTIVITY_CANCELLED", mine.at("/latestAttempt/state").asText());
        } else {
            error(results.get(1), 409, "PROCESSING_CLOSED");
            assertTrue(mine.get("latestAttempt").isNull());
        }
        assertEquals(0, countNotices(id));
    }

    @Test
    void cancellationAndDirectExitUseTheRosterAfterAnyEarlierWaitlistPromotion() throws Exception {
        Browser owner = account(), waiting = account();
        String id = activity(owner, REVIEW, "FREE", 1);
        String organizer = join(owner, id, REVIEW);
        approve(owner, id, organizer);
        join(waiting, id, REVIEW);
        data(mode(owner, id, key(), "2", DIRECT, "准备候补"));
        String exitKey = key();
        var results = parallel(List.of(
            () -> cancel(owner, id, key(), "3", "取消"),
            () -> directExit(owner, id, organizer, exitKey, "2")));
        data(results.getFirst());
        if (results.get(1).statusCode() == 200) {
            assertEquals(data(results.get(1)), data(directExit(owner, id, organizer, exitKey, "2")));
            assertEquals("CONFIRMED", current(waiting, id).get("state").asText());
            assertEquals("ACTIVITY_CANCELLED", data(waiting.get(INBOX)).at("/items/0/type").asText());
            assertEquals("ENROLLMENT_MODE_UPDATED", data(owner.get(INBOX)).at("/items/0/type").asText());
        } else {
            error(results.get(1), 409, "PROCESSING_CLOSED");
            assertEquals("CLOSED_ACTIVITY_CANCELLED", data(waiting.get(base(id) + "/my-participation")).at("/latestAttempt/state").asText());
            assertEquals("ACTIVITY_CANCELLED", data(owner.get(INBOX)).at("/items/0/type").asText());
            assertEquals(0, data(waiting.get(INBOX)).get("unreadCount").asInt());
        }
        assertEquals(1, data(owner.get(base(id))).get("confirmedCount").asInt());
        assertEquals(2, countNotices(id));
    }

    @Test
    void cancellationRollsBackMigrationsHistoryNotificationsAndReceiptOnFailure() throws Exception {
        Browser owner = account(), member = account();
        String id = activity(owner, REVIEW, REVIEW, 1);
        String attempt = join(owner, id, REVIEW);
        approve(owner, id, attempt);
        exitRequest(owner, id, attempt, "2");
        join(member, id, REVIEW);
        var ownerBefore = data(owner.get(base(id) + "/my-participation"));
        var memberBefore = current(member, id);
        for (String reason : List.of("关闭失败", "INFO_TEST_FAIL_CHANGE", "INFO_TEST_FAIL_NOTICE", "INFO_TEST_FAIL_RECEIPT", "TIME_TEST_CROSS_START")) {
            boolean crossing = reason.startsWith("TIME");
            if (crossing) {
                jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,starts_at=UTC_TIMESTAMP(6)+INTERVAL 2 SECOND WHERE activity_id=?", id);
            }
            jdbc.update("UPDATE activities SET title=? WHERE activity_id=?",
                "关闭失败".equals(reason) ? "CANCEL_MIGRATION_FAIL" : "测试活动", id);
            String command = key();
            error(cancel(owner, id, command, "2", reason), crossing ? 409 : 503,
                crossing ? "PROCESSING_CLOSED" : "RETRYABLE_FAILURE");
            var detail = data(owner.get(base(id)));
            assertEquals("PUBLISHED", detail.get("status").asText());
            assertEquals("2", detail.get("configVersion").asText());
            assertCapacity(detail, 1, 1);
            var ownerAfter = (tools.jackson.databind.node.ObjectNode) data(owner.get(base(id) + "/my-participation"));
            assertEquals(crossing, ownerAfter.get("processingClosed").asBoolean());
            ownerAfter.put("processingClosed", false);
            assertEquals(ownerBefore, ownerAfter);
            assertEquals(memberBefore, current(member, id));
            assertTrue(data(owner.get(base(id) + "/changes")).get("items").isEmpty());
            assertEquals(0, countNotices(id));
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE command_key=?", Integer.class, command));
        }
    }

    @Test
    void cancellationWaitingOnTheRootRejectsACommandThatCrossesStart() throws Exception {
        Browser owner = account();
        String id = activity(owner, REVIEW, "FREE"), command = key();
        try (var connection = Objects.requireNonNull(jdbc.getDataSource()).getConnection();
                var pool = Executors.newSingleThreadExecutor()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("""
                UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,
                    starts_at=UTC_TIMESTAMP(6)+INTERVAL 1 SECOND WHERE activity_id=?
                """)) {
                statement.setString(1, id);
                statement.executeUpdate();
                var response = pool.submit(() -> cancel(owner, id, command, "2", "等待活动锁"));
                Thread.sleep(1300);
                assertFalse(response.isDone());
                connection.commit();
                error(response.get(5, TimeUnit.SECONDS), 409, "PROCESSING_CLOSED");
            } finally {
                connection.rollback();
            }
        }
        assertEquals("PUBLISHED", data(owner.get(base(id))).get("status").asText());
        assertTrue(data(owner.get(base(id) + "/changes")).get("items").isEmpty());
    }

    private HttpResponse<String> cancel(Browser owner, String id, String key, String version, String reason) throws Exception {
        return owner.send("POST", base(id) + "/cancel", key, Map.of("expectedConfigVersion", version, "reason", reason));
    }

    private HttpResponse<String> capacity(Browser owner, String id, String key, String version, Object capacity, String reason) throws Exception {
        return owner.send("POST", base(id) + "/capacity", key,
            Map.of("expectedConfigVersion", version, "capacity", capacity, "reason", reason));
    }

    private static void assertCapacity(JsonNode data, int capacity, int confirmed) {
        assertEquals(capacity, data.get("capacity").asInt());
        assertEquals(confirmed, data.get("confirmedCount").asInt());
        assertEquals(capacity - confirmed, data.get("availableSeats").asInt());
    }

    private HttpResponse<String> mode(Browser owner, String id, String key, String version, String mode, String reason) throws Exception {
        return owner.send("POST", base(id) + "/enrollment-mode", key,
            Map.of("expectedConfigVersion", version, "enrollmentMode", mode, "reason", reason));
    }

    private HttpResponse<String> withdraw(Browser member, String id, String attempt, String version) throws Exception {
        return member.send("POST", base(id) + "/registrations/" + attempt + "/withdraw", key(), Map.of("expectedVersion", version));
    }

    private JsonNode current(Browser member, String id) throws Exception {
        return data(member.get(base(id) + "/my-participation")).get("currentAttempt");
    }

    private static void assertMigrated(JsonNode before, JsonNode after, String state, String version) {
        for (String field : List.of("attemptId", "submittedAt", "applicationSeq")) {
            assertEquals(before.get(field), after.get(field));
        }
        assertEquals(state, after.get("state").asText());
        assertEquals(version, after.get("version").asText());
    }

    private static Map<String,String> policy(String config, String policy, String reason) {
        return Map.of("expectedConfigVersion", config, "exitPolicy", policy, "reason", reason);
    }

    private HttpResponse<String> exitPolicy(Browser owner, String id, String key, Map<String,String> body) throws Exception {
        return owner.send("POST", base(id) + "/exit-policy", key, body);
    }

    private String exitRequest(Browser member, String id, String attempt, String version) throws Exception {
        return data(member.send("POST", base(id) + "/registrations/" + attempt + "/exit-requests", key(),
            Map.of("expectedVersion", version, "reason", "测试专用退出理由"))).at("/exitRequest/exitRequestId").asText();
    }

    private HttpResponse<String> directExit(Browser member, String id, String attempt, String key, String version) throws Exception {
        return member.send("POST", base(id) + "/registrations/" + attempt + "/exit", key, Map.of("expectedVersion", version));
    }

    private HttpResponse<String> resolveExit(Browser actor, String id, String request, String action) throws Exception {
        return actor.send("POST", base(id) + "/exit-requests/" + request + "/" + action, key(), Map.of("expectedVersion", "1"));
    }

    private static Map<String,Object> announcement(String cfg, String version, String body, String reason) {
        var input = new java.util.HashMap<String,Object>();
        input.put("expectedConfigVersion", cfg);
        input.put("expectedAnnouncementVersion", version);
        input.put("body", body);
        input.put("reason", reason);
        return input;
    }

    private HttpResponse<String> announce(Browser owner, String id, String key, Map<String,Object> body) throws Exception {
        return owner.send("PUT", base(id) + "/announcement", key, body);
    }

    private HttpResponse<String> reschedule(Browser owner, String id, String key, Map<String,?> body) throws Exception {
        return owner.send("PATCH", base(id) + "/schedule", key, body);
    }

    private int countNotices(String id) {
        return jdbc.queryForObject("""
            SELECT COUNT(*) FROM notifications n JOIN activity_changes c ON c.change_id=n.change_id
            WHERE c.activity_id=?
            """, Integer.class, id);
    }

    private String activity(Browser owner, String mode, String policy) throws Exception {
        return activity(owner, mode, policy, 5);
    }

    private String activity(Browser owner, String mode, String policy, int capacity) throws Exception {
        Instant now = jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",
            (row, index) -> row.getObject(1, LocalDateTime.class).toInstant(ZoneOffset.UTC));
        String id = data(owner.send("POST", "/api/activities/drafts", key(), Map.of("title", "测试活动",
            "description", "原说明", "location", "原地点", "capacity", capacity, "enrollmentMode", mode, "exitPolicy", policy,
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
                            WHERE c.reason='INFO_TEST_FAIL_NOTICE'
                            """, (row, index) -> row.getString(1)).stream().findFirst().orElse(null);
                        if (failedChange != null) failIf(failedChange, "NOTICE");
                    }
                    return written;
                }

                @Override public int update(String sql, Object... args) {
                    int written = super.update(sql, args);
                    if (sql.startsWith("UPDATE exit_requests SET state='CLOSED_ACTIVITY_CANCELLED'")) {
                        String title = queryForObject("SELECT title FROM activities WHERE activity_id=?", String.class, args[1]);
                        if ("CANCEL_MIGRATION_FAIL".equals(title)) execute("INSERT INTO missing_cancellation_failure VALUES (1)");
                    }
                    if (sql.startsWith("UPDATE registration_attempts SET state=?,version=version+1")
                            && "WAITLISTED".equals(args[3])) {
                        String title = queryForObject("SELECT title FROM activities WHERE activity_id=?", String.class, args[1]);
                        if ("QUEUE_MOVE_FAIL".equals(title)) execute("INSERT INTO missing_queue_move_failure VALUES (1)");
                    }
                    if (sql.startsWith("UPDATE exit_requests SET state='CLOSED_PARTICIPATION_ENDED'")) {
                        failDirectExit("CLOSE", "SELECT title FROM activities WHERE activity_id=?", args[1]);
                    }
                    if (sql.startsWith("UPDATE participation_slots SET current_attempt_id=NULL")) {
                        failDirectExit("POINTER", """
                            SELECT a.title FROM activities a JOIN participation_slots s ON a.activity_id=s.activity_id
                            WHERE s.slot_id=?
                            """, args[0]);
                    }
                    if (sql.startsWith("INSERT INTO command_receipts")) {
                        var failed = query("SELECT change_id FROM activity_changes WHERE activity_id=? AND reason='INFO_TEST_FAIL_RECEIPT'",
                            (row, index) -> row.getString(1), args[3]);
                        if (!failed.isEmpty()) failIf(failed.getFirst(), "RECEIPT");
                        int delayed = queryForObject("""
                            SELECT COUNT(*) FROM activity_changes WHERE activity_id=? AND reason='TIME_TEST_CROSS_START'
                            """, Integer.class, args[3]);
                        if (delayed > 0) queryForObject("SELECT SLEEP(2.2)", Integer.class);
                    }
                    return written;
                }

                private void failDirectExit(String stage, String sql, Object id) {
                    var title = queryForObject(sql, String.class, id);
                    if (("DIRECT_EXIT_FAIL_" + stage).equals(title)) {
                        execute("INSERT INTO missing_direct_exit_failure VALUES (1)");
                    }
                }

                private void failIf(String changeId, String stage) {
                    String reason = queryForObject("SELECT reason FROM activity_changes WHERE change_id=?", String.class, changeId);
                    if (("INFO_TEST_FAIL_" + stage).equals(reason)) execute("INSERT INTO nonexistent_info_failure VALUES (1)");
                }
            };
        }
    }
}
