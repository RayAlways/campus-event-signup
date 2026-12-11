package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.notification.Notifications;
import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class ActivityInformationService {
    private static final List<String> INFO_FIELDS = List.of("title", "description", "location");
    private static final Set<String> ANNOUNCEMENT_FIELDS = Set.of(
        "body", "reason", "expectedConfigVersion", "expectedAnnouncementVersion");
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final CommandReceipts receipts;
    private final PublicActivityReader reader;
    private final Notifications notifications;
    private final RegistrationQueue queue;
    private final TransactionTemplate tx;

    private record Activity(String owner, String status, String version, Map<String,String> info,
            Announcement announcement, ActivitySchedule schedule, String exitPolicy, String enrollmentMode, int capacity) { }

    public ActivityInformationService(JdbcTemplate jdbc, ObjectMapper json, CommandReceipts receipts,
            PublicActivityReader reader, Notifications notifications, PlatformTransactionManager manager, RegistrationQueue queue) {
        this.jdbc = jdbc;
        this.json = json;
        this.receipts = receipts;
        this.reader = reader;
        this.notifications = notifications;
        this.queue = queue;
        tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public DraftService.Result update(String actor, String rawId, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId");
        requireKey(key);
        String version = DraftFields.positiveId(input.get("expectedConfigVersion"), "expectedConfigVersion");
        var errors = new LinkedHashMap<String,String>();
        var fields = new LinkedHashMap<String,String>();
        for (String field : input.keySet()) {
            switch (field) {
                case "title" -> fields.put(field, requiredText(input, field, 100, true, errors));
                case "description" -> fields.put(field, requiredText(input, field, 5000, false, errors));
                case "location" -> fields.put(field, requiredText(input, field, 200, true, errors));
                case "reason", "expectedConfigVersion" -> { }
                default -> errors.put(field, "此字段不可写");
            }
        }
        String reason = requiredText(input, "reason", 500, true, errors);
        if (!errors.isEmpty()) throw invalid(errors);

        var canonical = new TreeMap<String,Object>(fields);
        canonical.put("method", "PATCH");
        canonical.put("target", id + "/info");
        canonical.put("reason", reason);
        canonical.put("expectedConfigVersion", version);
        return mutate(actor, id, key, version, canonical, current -> updateInfo(id, current, fields, reason));
    }

    public DraftService.Result announce(String actor, String rawId, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId");
        requireKey(key);
        if (!input.keySet().equals(ANNOUNCEMENT_FIELDS)) {
            throw invalid(Map.of("request", "请完整提交公告正文、变更说明、配置版本和公告版本"));
        }
        String version = DraftFields.positiveId(input.get("expectedConfigVersion"), "expectedConfigVersion");
        Object expected = input.get("expectedAnnouncementVersion");
        String announcementVersion = expected == null ? null : DraftFields.positiveId(expected, "expectedAnnouncementVersion");
        var errors = new LinkedHashMap<String,String>();
        String body = requiredText(input, "body", 5000, true, errors);
        String reason = requiredText(input, "reason", 500, true, errors);
        if (!errors.isEmpty()) throw invalid(errors);

        var canonical = new TreeMap<String,Object>();
        canonical.put("method", "PUT");
        canonical.put("target", id + "/announcement");
        canonical.put("body", body);
        canonical.put("reason", reason);
        canonical.put("expectedConfigVersion", version);
        canonical.put("expectedAnnouncementVersion", announcementVersion);
        return mutate(actor, id, key, version, canonical,
            current -> updateAnnouncement(id, current, announcementVersion, body, reason));
    }

    public DraftService.Result reschedule(String actor, String rawId, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId");
        requireKey(key);
        String version = DraftFields.positiveId(input.get("expectedConfigVersion"), "expectedConfigVersion");
        var errors = new LinkedHashMap<String,String>();
        var fields = new LinkedHashMap<String,Instant>();
        for (String field : input.keySet()) {
            if (ActivitySchedule.FIELDS.contains(field)) {
                Instant value = DraftFields.time(input, field, errors);
                if (value == null && !"endsAt".equals(field)) errors.putIfAbsent(field, "请填写时间");
                fields.put(field, value);
            } else if (!Set.of("reason", "expectedConfigVersion").contains(field)) {
                errors.put(field, "此字段不可写");
            }
        }
        String reason = requiredText(input, "reason", 500, true, errors);
        if (!errors.isEmpty()) throw invalid(errors);

        var canonical = new TreeMap<String,Object>();
        fields.forEach((field, time) -> canonical.put(field, time == null ? null : time.toString()));
        canonical.put("method", "PATCH");
        canonical.put("target", id + "/schedule");
        canonical.put("reason", reason);
        canonical.put("expectedConfigVersion", version);
        return mutate(actor, id, key, version, canonical,
            current -> updateSchedule(id, current, fields, reason),
            current -> current.schedule().validateChange(current.schedule().merge(fields), databaseTime().toInstant(ZoneOffset.UTC)));
    }

    public DraftService.Result changeExitPolicy(String actor, String rawId, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId");
        requireKey(key);
        if (!input.keySet().equals(Set.of("exitPolicy", "reason", "expectedConfigVersion"))) {
            throw invalid(Map.of("request", "请完整提交退出策略、变更说明和配置版本"));
        }
        String version = DraftFields.positiveId(input.get("expectedConfigVersion"), "expectedConfigVersion");
        if (!(input.get("exitPolicy") instanceof String policy)
                || !Set.of("FREE", "APPROVAL_REQUIRED").contains(policy)) {
            throw invalid(Map.of("exitPolicy", "请选择有效的退出策略"));
        }
        var errors = new LinkedHashMap<String,String>();
        String reason = requiredText(input, "reason", 500, true, errors);
        if (!errors.isEmpty()) throw invalid(errors);
        var canonical = new TreeMap<String,Object>(Map.of("method", "POST", "target", id + "/exit-policy",
            "exitPolicy", policy, "reason", reason, "expectedConfigVersion", version));
        return mutate(actor, id, key, version, canonical,
            current -> updateExitPolicy(id, current, policy, reason),
            current -> requireBeforeStart(current, databaseTime(), "修改退出策略"));
    }

    public DraftService.Result changeEnrollmentMode(String actor, String rawId, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId");
        requireKey(key);
        if (!input.keySet().equals(Set.of("enrollmentMode", "reason", "expectedConfigVersion"))) {
            throw invalid(Map.of("request", "请完整提交报名模式、变更说明和配置版本"));
        }
        String version = DraftFields.positiveId(input.get("expectedConfigVersion"), "expectedConfigVersion");
        if (!(input.get("enrollmentMode") instanceof String mode)
                || !Set.of("FIRST_COME_FIRST_SERVED", "APPROVAL_REQUIRED").contains(mode)) {
            throw invalid(Map.of("enrollmentMode", "请选择有效的报名模式"));
        }
        var errors = new LinkedHashMap<String,String>();
        String reason = requiredText(input, "reason", 500, true, errors);
        if (!errors.isEmpty()) throw invalid(errors);
        var canonical = new TreeMap<String,Object>(Map.of("method", "POST", "target", id + "/enrollment-mode",
            "enrollmentMode", mode, "reason", reason, "expectedConfigVersion", version));
        return mutate(actor, id, key, version, canonical,
            current -> updateEnrollmentMode(id, current, mode, reason),
            current -> requireBeforeStart(current, databaseTime(), "修改报名模式"));
    }

    public DraftService.Result changeCapacity(String actor, String rawId, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId");
        requireKey(key);
        if (!input.keySet().equals(Set.of("capacity", "reason", "expectedConfigVersion"))) {
            throw invalid(Map.of("request", "请完整提交活动容量、变更说明和配置版本"));
        }
        String version = DraftFields.positiveId(input.get("expectedConfigVersion"), "expectedConfigVersion");
        var errors = new LinkedHashMap<String,String>();
        Integer capacity = DraftFields.capacity(input.get("capacity"), errors);
        String reason = requiredText(input, "reason", 500, true, errors);
        if (!errors.isEmpty()) throw invalid(errors);
        var canonical = new TreeMap<String,Object>(Map.of("method", "POST", "target", id + "/capacity",
            "capacity", capacity, "reason", reason, "expectedConfigVersion", version));
        return mutate(actor, id, key, version, canonical,
            current -> updateCapacity(id, current, capacity, reason),
            current -> requireBeforeStart(current, databaseTime(), "调整活动容量"));
    }

    public DraftService.Result cancel(String actor, String rawId, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId");
        requireKey(key);
        if (!input.keySet().equals(Set.of("reason", "expectedConfigVersion"))) {
            throw invalid(Map.of("request", "请完整提交取消原因和配置版本"));
        }
        String version = DraftFields.positiveId(input.get("expectedConfigVersion"), "expectedConfigVersion");
        var errors = new LinkedHashMap<String,String>();
        String reason = requiredText(input, "reason", 500, true, errors);
        if (!errors.isEmpty()) throw invalid(errors);
        var canonical = new TreeMap<String,Object>(Map.of("method", "POST", "target", id + "/cancel",
            "reason", reason, "expectedConfigVersion", version));
        return mutate(actor, id, key, version, canonical,
            current -> cancelActivity(id, current, reason),
            current -> requireBeforeStart(current, databaseTime(), "取消活动"));
    }

    private DraftService.Result mutate(String actor, String id, String key, String version, Map<String,Object> canonical,
            Function<Activity,String> change) {
        return mutate(actor, id, key, version, canonical, change, current -> { });
    }

    private DraftService.Result mutate(String actor, String id, String key, String version, Map<String,Object> canonical,
            Function<Activity,String> change, Consumer<Activity> beforeCommit) {
        String digest = DraftService.digest(json.writeValueAsString(canonical));

        try {
            return tx.execute(status -> execute(actor, id, key, digest, version, change, beforeCommit));
        } catch (DuplicateKeyException race) {
            // 回执唯一键冲突后，业务事务已回滚，再核对赢家的回执。
            return tx.execute(status -> {
                owned(actor, id, false);
                return receipts.find(actor, key).map(receipt -> replay(receipt, digest)).orElseThrow(() -> race);
            });
        }
    }

    private DraftService.Result execute(String actor, String id, String key, String digest, String version,
            Function<Activity,String> change, Consumer<Activity> beforeCommit) {
        Activity activity = owned(actor, id, true);
        var prior = receipts.find(actor, key);
        if (prior.isPresent()) return replay(prior.get(), digest);
        if ("CANCELLED".equals(activity.status())) {
            throw new ApiFailure(409, "STATE_CONFLICT", "活动已取消", Map.of());
        }
        if (!"PUBLISHED".equals(activity.status())) throw notPublished();
        if (!version.equals(activity.version())) throw conflict();

        String changeId = change.apply(activity);
        var data = new LinkedHashMap<String,Object>();
        data.put("activity", reader.detail(id));
        data.put("changed", changeId != null);
        data.put("changeId", changeId);
        receipts.insert(actor, key, digest, id, 200, data);
        beforeCommit.accept(activity);
        return new DraftService.Result(200, data, false);
    }

    private String updateInfo(String id, Activity current, Map<String,String> fields, String reason) {
        var after = new LinkedHashMap<>(current.info());
        after.putAll(fields);
        if (after.equals(current.info())) return null;
        return applyChange(id, current, "INFO_UPDATED", reason, current.info(), occurredAt -> {
            jdbc.update("""
                UPDATE activities SET title=?,description=?,location=?,config_version=config_version+1,updated_at=?
                WHERE activity_id=?
                """, after.get("title"), after.get("description"), after.get("location"), occurredAt, id);
            return after;
        });
    }

    private String updateAnnouncement(String id, Activity current, String expected, String body, String reason) {
        Announcement before = current.announcement();
        String previousVersion = before == null ? null : before.announcementVersion();
        if (!Objects.equals(expected, previousVersion)) throw conflict();
        if (before != null && body.equals(before.body())) return null;

        long next = before == null ? 1 : nextVersion(previousVersion);
        String type = before == null ? "ANNOUNCEMENT_PUBLISHED" : "ANNOUNCEMENT_UPDATED";
        return applyChange(id, current, type, reason, Collections.singletonMap("announcement", before), occurredAt -> {
            jdbc.update("""
                UPDATE activities SET announcement_body=?,announcement_version=?,announcement_published_at=?,
                    config_version=config_version+1,updated_at=? WHERE activity_id=?
                """, body, next, occurredAt, occurredAt, id);
            return Map.of("announcement", Announcement.at(body, Long.toString(next), occurredAt));
        });
    }

    private String updateSchedule(String id, Activity activity, Map<String,Instant> fields, String reason) {
        ActivitySchedule before = activity.schedule();
        ActivitySchedule next = before.merge(fields);
        before.validateChange(next, databaseTime().toInstant(ZoneOffset.UTC));
        if (before.equals(next)) return null;
        return applyChange(id, activity, "TIME_UPDATED", reason, before.snapshot(), occurredAt -> {
            Instant now = occurredAt.toInstant(ZoneOffset.UTC);
            before.validateChange(next, now);
            // 若原截止已到，校验已保证截止值未变，记录原截止的生效时点。
            ActivitySchedule saved = next.captureClosure(now);
            jdbc.update("""
                UPDATE activities SET registration_opens_at=?,registration_closes_at=?,starts_at=?,ends_at=?,
                    registration_closed_at=?,config_version=config_version+1,updated_at=? WHERE activity_id=?
                """, ActivitySchedule.utc(saved.opens()), ActivitySchedule.utc(saved.closes()), ActivitySchedule.utc(saved.starts()),
                ActivitySchedule.utc(saved.ends()), ActivitySchedule.utc(saved.closedAt()), occurredAt, id);
            return saved.snapshot();
        });
    }

    private String updateExitPolicy(String id, Activity activity, String policy, String reason) {
        requireBeforeStart(activity, databaseTime(), "修改退出策略");
        if (policy.equals(activity.exitPolicy())) return null;
        return applyChange(id, activity, "EXIT_POLICY_UPDATED", reason, Map.of("exitPolicy", activity.exitPolicy()), occurredAt -> {
            requireBeforeStart(activity, occurredAt, "修改退出策略");
            jdbc.update("""
                UPDATE activities SET exit_policy=?,config_version=config_version+1,updated_at=? WHERE activity_id=?
                """, policy, occurredAt, id);
            return Map.of("exitPolicy", policy);
        });
    }

    private String updateEnrollmentMode(String id, Activity activity, String mode, String reason) {
        requireBeforeStart(activity, databaseTime(), "修改报名模式");
        if (mode.equals(activity.enrollmentMode())) return null;
        return applyChange(id, activity, "ENROLLMENT_MODE_UPDATED", reason,
            Map.of("enrollmentMode", activity.enrollmentMode()), occurredAt -> {
                requireBeforeStart(activity, occurredAt, "修改报名模式");
                jdbc.update("""
                    UPDATE activities SET enrollment_mode=?,config_version=config_version+1,updated_at=?
                    WHERE activity_id=?
                    """, mode, occurredAt, id);
                queue.migrate(id, mode, activity.capacity(), activity.schedule().starts());
                return Map.of("enrollmentMode", mode);
            });
    }

    private String updateCapacity(String id, Activity activity, int capacity, String reason) {
        requireBeforeStart(activity, databaseTime(), "调整活动容量");
        if (capacity == activity.capacity()) return null;
        if (capacity < activity.capacity() && capacity < queue.confirmedCount(id)) {
            throw new ApiFailure(409, "STATE_CONFLICT", "活动容量不能小于当前成功人数", Map.of());
        }
        return applyChange(id, activity, "CAPACITY_UPDATED", reason,
            Map.of("capacity", activity.capacity()), occurredAt -> {
                requireBeforeStart(activity, occurredAt, "调整活动容量");
                jdbc.update("""
                    UPDATE activities SET capacity=?,config_version=config_version+1,updated_at=?
                    WHERE activity_id=?
                    """, capacity, occurredAt, id);
                if (capacity > activity.capacity()) {
                    queue.fillWaitlist(id, activity.enrollmentMode(), capacity, activity.schedule().starts());
                }
                return Map.of("capacity", capacity);
            });
    }

    private String cancelActivity(String id, Activity activity, String reason) {
        requireBeforeStart(activity, databaseTime(), "取消活动");
        return applyChange(id, activity, "ACTIVITY_CANCELLED", reason,
            cancellationSnapshot(activity.status(), null, null), occurredAt -> {
                requireBeforeStart(activity, occurredAt, "取消活动");
                jdbc.update("""
                    UPDATE registration_attempts r
                    LEFT JOIN exit_requests e ON e.activity_id=r.activity_id AND e.attempt_id=r.attempt_id
                        AND e.exit_request_id=r.pending_exit_request_id AND e.state='PENDING'
                    SET r.state=CASE WHEN r.state IN ('PENDING','WAITLISTED') THEN 'CLOSED_ACTIVITY_CANCELLED' ELSE r.state END,
                        r.pending_exit_request_id=NULL,r.version=r.version+1
                    WHERE r.activity_id=? AND (r.state IN ('PENDING','WAITLISTED') OR e.exit_request_id IS NOT NULL)
                    """, id);
                jdbc.update("""
                    UPDATE participation_slots s
                    JOIN registration_attempts r ON r.activity_id=s.activity_id AND r.slot_id=s.slot_id
                        AND r.attempt_id=s.current_attempt_id
                    SET s.current_attempt_id=NULL WHERE s.activity_id=? AND r.state='CLOSED_ACTIVITY_CANCELLED'
                    """, id);
                jdbc.update("""
                    UPDATE exit_requests SET state='CLOSED_ACTIVITY_CANCELLED',resolved_at=?,version=version+1
                    WHERE activity_id=? AND state='PENDING'
                    """, occurredAt, id);
                requireBeforeStart(activity, databaseTime(), "取消活动");
                jdbc.update("""
                    UPDATE activities SET status='CANCELLED',cancellation_reason=?,cancelled_at=?,
                        config_version=config_version+1,updated_at=? WHERE activity_id=?
                    """, reason, occurredAt, occurredAt, id);
                return cancellationSnapshot("CANCELLED", reason, occurredAt.toInstant(ZoneOffset.UTC).toString());
            });
    }

    private static Map<String,Object> cancellationSnapshot(String status, String reason, String cancelledAt) {
        var snapshot = new LinkedHashMap<String,Object>();
        snapshot.put("status", status);
        snapshot.put("cancellationReason", reason);
        snapshot.put("cancelledAt", cancelledAt);
        return snapshot;
    }

    private static void requireBeforeStart(Activity activity, LocalDateTime now, String action) {
        if (!now.toInstant(ZoneOffset.UTC).isBefore(activity.schedule().starts())) {
            throw new ApiFailure(409, "PROCESSING_CLOSED", "活动已开始，不能" + action, Map.of());
        }
    }

    private String applyChange(String id, Activity current, String type, String reason, Map<String,?> before,
            Function<LocalDateTime,Map<String,?>> update) {
        long version = nextVersion(current.version());
        List<String> recipients = jdbc.queryForList("""
            SELECT DISTINCT s.user_id FROM registration_attempts r
            JOIN participation_slots s ON s.activity_id=r.activity_id AND s.slot_id=r.slot_id
            WHERE r.activity_id=? AND r.state='CONFIRMED'
            ORDER BY s.user_id
            """, String.class, id);
        LocalDateTime occurredAt = databaseTime();
        var after = update.apply(occurredAt);
        String changeId = insertChange(id, version, type, reason, occurredAt, before, after);
        notifications.deliver(changeId, recipients);
        return changeId;
    }

    private LocalDateTime databaseTime() {
        return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)", (row, index) -> row.getObject(1, LocalDateTime.class));
    }

    private static long nextVersion(String version) {
        long previous = Long.parseLong(version);
        if (previous == Long.MAX_VALUE) throw conflict();
        return previous + 1;
    }

    private String insertChange(String id, long version, String type, String reason, LocalDateTime occurredAt,
            Map<String,?> before, Map<String,?> after) {
        String beforeJson = json.writeValueAsString(before);
        String afterJson = json.writeValueAsString(after);
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                INSERT INTO activity_changes(activity_id,config_version,change_type,reason,occurred_at,before_data,after_data)
                VALUES (?,?,?,?,?,?,?)
                """, Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, id);
            statement.setLong(2, version);
            statement.setString(3, type);
            statement.setString(4, reason);
            statement.setObject(5, occurredAt);
            statement.setString(6, beforeJson);
            statement.setString(7, afterJson);
            return statement;
        }, keys);
        return Objects.requireNonNull(keys.getKey()).toString();
    }

    public Map<String,Object> changes(String actor, String rawId) {
        String id = DraftFields.positiveId(rawId, "activityId");
        if ("DRAFT".equals(owned(actor, id, false).status())) throw notPublished();
        return Map.of("items", jdbc.query("""
            SELECT change_id,config_version,change_type,reason,occurred_at,before_data,after_data
            FROM activity_changes WHERE activity_id=? ORDER BY occurred_at DESC,change_id DESC
            """, (row, index) -> Map.of(
                "changeId", row.getString("change_id"), "activityId", id,
                "configVersion", row.getString("config_version"), "type", row.getString("change_type"),
                "reason", row.getString("reason"),
                "occurredAt", row.getObject("occurred_at", LocalDateTime.class).toInstant(ZoneOffset.UTC).toString(),
                "before", json.readValue(row.getString("before_data"), new TypeReference<Map<String,Object>>() {}),
                "after", json.readValue(row.getString("after_data"), new TypeReference<Map<String,Object>>() {})), id));
    }

    private Activity owned(String actor, String id, boolean lock) {
        Activity activity = jdbc.query("""
            SELECT owner_id,status,config_version,title,description,location,exit_policy,enrollment_mode,capacity,
                announcement_body,announcement_version,announcement_published_at,
                registration_opens_at,registration_closes_at,starts_at,ends_at,registration_closed_at
            FROM activities WHERE activity_id=?
            """ + (lock ? " FOR UPDATE" : ""), (row, index) -> {
                var info = new LinkedHashMap<String,String>();
                for (String field : INFO_FIELDS) info.put(field, row.getString(field));
                return new Activity(row.getString("owner_id"), row.getString("status"), row.getString("config_version"),
                    info, Announcement.read(row), ActivitySchedule.read(row), row.getString("exit_policy"),
                    row.getString("enrollment_mode"), row.getInt("capacity"));
            }, id).stream().findFirst().orElseThrow(ActivityInformationService::missing);
        if (!actor.equals(activity.owner())) {
            if ("DRAFT".equals(activity.status())) throw missing();
            throw new ApiFailure(403, "FORBIDDEN", "仅活动发起者可管理活动信息", Map.of());
        }
        return activity;
    }

    private static void requireKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw invalid(Map.of("idempotencyKey", "缺少或非法的Idempotency-Key"));
        }
    }

    private static String requiredText(Map<String,Object> input, String field, int limit, boolean strip,
            Map<String,String> errors) {
        String value = DraftFields.text(input, field, limit, strip, errors);
        if (value == null) errors.putIfAbsent(field, "请填写此项");
        return value;
    }

    private static DraftService.Result replay(CommandReceipts.Receipt receipt, String digest) {
        if (!receipt.digest().equals(digest)) {
            throw new ApiFailure(409, "IDEMPOTENCY_CONFLICT", "同一请求编号已用于不同操作", Map.of());
        }
        return new DraftService.Result(receipt.status(), receipt.data(), true);
    }

    private static ApiFailure invalid(Map<String,String> fields) {
        return new ApiFailure(400, "VALIDATION_ERROR", "请检查活动信息", Map.of("fields", fields));
    }
    private static ApiFailure missing() {
        return new ApiFailure(404, "NOT_FOUND", "未找到活动", Map.of());
    }
    private static ApiFailure notPublished() {
        return new ApiFailure(409, "STATE_CONFLICT", "当前活动状态不允许此操作", Map.of());
    }
    private static ApiFailure conflict() {
        return new ApiFailure(409, "STATE_CONFLICT", "活动版本已变化，请重新读取", Map.of());
    }
}
