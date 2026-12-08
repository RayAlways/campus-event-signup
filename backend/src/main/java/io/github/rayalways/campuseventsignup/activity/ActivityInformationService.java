package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.notification.Notifications;
import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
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
    private static final String TYPE = "INFO_UPDATED";
    private static final List<String> INFO_FIELDS = List.of("title", "description", "location");
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final CommandReceipts receipts;
    private final PublicActivityReader reader;
    private final Notifications notifications;
    private final TransactionTemplate tx;

    private record Activity(String owner, String status, String version, Map<String,String> info) { }

    public ActivityInformationService(JdbcTemplate jdbc, ObjectMapper json, CommandReceipts receipts,
            PublicActivityReader reader, Notifications notifications, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.json = json;
        this.receipts = receipts;
        this.reader = reader;
        this.notifications = notifications;
        tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public DraftService.Result update(String actor, String rawId, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId");
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw invalid(Map.of("idempotencyKey", "缺少或非法的Idempotency-Key"));
        }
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
        String digest = DraftService.digest(json.writeValueAsString(canonical));

        try {
            return tx.execute(status -> execute(actor, id, key, digest, version, fields, reason));
        } catch (DuplicateKeyException race) {
            // 回执唯一键冲突后，业务事务已回滚，再核对赢家的回执。
            return tx.execute(status -> {
                owned(actor, id, false);
                return receipts.find(actor, key).map(receipt -> replay(receipt, digest)).orElseThrow(() -> race);
            });
        }
    }

    private DraftService.Result execute(String actor, String id, String key, String digest, String version,
            Map<String,String> fields, String reason) {
        Activity activity = owned(actor, id, true);
        var prior = receipts.find(actor, key);
        if (prior.isPresent()) return replay(prior.get(), digest);
        if (!"PUBLISHED".equals(activity.status())) throw notPublished();
        if (!version.equals(activity.version())) throw conflict();

        var after = new LinkedHashMap<>(activity.info());
        after.putAll(fields);
        boolean changed = !after.equals(activity.info());
        String changeId = null;
        if (changed) {
            long currentVersion = Long.parseLong(version);
            if (currentVersion == Long.MAX_VALUE) throw conflict();
            List<String> recipients = jdbc.queryForList("""
                SELECT DISTINCT s.user_id FROM registration_attempts r
                JOIN participation_slots s ON s.activity_id=r.activity_id AND s.slot_id=r.slot_id
                WHERE r.activity_id=? AND r.state='CONFIRMED'
                ORDER BY s.user_id
                """, String.class, id);
            // 活动锁内、名单快照后取数据库 UTC。普通信息没有开始或截止门槛。
            LocalDateTime occurredAt = jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",
                (row, index) -> row.getObject(1, LocalDateTime.class));
            jdbc.update("""
                UPDATE activities SET title=?,description=?,location=?,config_version=config_version+1,updated_at=?
                WHERE activity_id=?
                """, after.get("title"), after.get("description"), after.get("location"), occurredAt, id);
            changeId = insertChange(id, currentVersion + 1, reason, occurredAt, activity.info(), after);
            notifications.deliver(changeId, recipients);
        }

        var data = new LinkedHashMap<String,Object>();
        data.put("activity", reader.detail(id));
        data.put("changed", changed);
        data.put("changeId", changeId);
        receipts.insert(actor, key, digest, id, 200, data);
        return new DraftService.Result(200, data, false);
    }

    private String insertChange(String id, long version, String reason, LocalDateTime occurredAt,
            Map<String,String> before, Map<String,String> after) {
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
            statement.setString(3, TYPE);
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
            SELECT owner_id,status,config_version,title,description,location FROM activities WHERE activity_id=?
            """ + (lock ? " FOR UPDATE" : ""), (row, index) -> {
                var info = new LinkedHashMap<String,String>();
                for (String field : INFO_FIELDS) info.put(field, row.getString(field));
                return new Activity(row.getString("owner_id"), row.getString("status"), row.getString("config_version"), info);
            }, id).stream().findFirst().orElseThrow(ActivityInformationService::missing);
        if (!actor.equals(activity.owner())) {
            if ("DRAFT".equals(activity.status())) throw missing();
            throw new ApiFailure(403, "FORBIDDEN", "仅活动发起者可管理活动信息", Map.of());
        }
        return activity;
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
