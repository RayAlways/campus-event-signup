package io.github.rayalways.campuseventsignup.notification;

import io.github.rayalways.campuseventsignup.activity.DraftFields;
import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Notifications {
    private static final String SELECT = """
        SELECT n.notification_id,c.activity_id,n.change_id,c.change_type,c.reason,c.occurred_at,n.read_at
        FROM notifications n JOIN activity_changes c ON c.change_id=n.change_id
        WHERE n.recipient_id=?
        """;
    private final JdbcTemplate jdbc;

    public Notifications(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void deliver(String changeId, List<String> recipients) {
        jdbc.batchUpdate("INSERT INTO notifications(change_id,recipient_id) VALUES (?,?)",
            recipients, 100, (statement, recipient) -> {
                statement.setString(1, changeId);
                statement.setString(2, recipient);
            });
    }

    public Map<String,Object> inbox(String actor) {
        var items = jdbc.query(SELECT + " ORDER BY c.occurred_at DESC,n.notification_id DESC", this::project, actor);
        return Map.of("items", items, "unreadCount", items.stream().filter(item -> item.get("readAt") == null).count());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String,Object> markRead(String actor, String rawId) {
        String id = DraftFields.positiveId(rawId, "notificationId");
        String recipient = jdbc.query("SELECT recipient_id FROM notifications WHERE notification_id=?",
            (row, index) -> row.getString(1), id).stream().findFirst()
            .orElseThrow(() -> new ApiFailure(404, "NOT_FOUND", "未找到通知", Map.of()));
        if (!actor.equals(recipient)) throw new ApiFailure(403, "FORBIDDEN", "仅收件人可标记已读", Map.of());
        jdbc.update("""
            UPDATE notifications SET read_at=UTC_TIMESTAMP(6)
            WHERE notification_id=? AND recipient_id=? AND read_at IS NULL
            """, id, actor);
        return jdbc.queryForObject(SELECT + " AND n.notification_id=?", this::project, actor, id);
    }

    private Map<String,Object> project(ResultSet row, int index) throws SQLException {
        String activityId = row.getString("activity_id");
        LocalDateTime readAt = row.getObject("read_at", LocalDateTime.class);
        var result = new LinkedHashMap<String,Object>();
        result.put("notificationId", row.getString("notification_id"));
        result.put("activityId", activityId);
        result.put("changeId", row.getString("change_id"));
        result.put("type", row.getString("change_type"));
        result.put("reason", row.getString("reason"));
        result.put("createdAt", row.getObject("occurred_at", LocalDateTime.class).toInstant(ZoneOffset.UTC).toString());
        result.put("readAt", readAt == null ? null : readAt.toInstant(ZoneOffset.UTC).toString());
        result.put("activityPath", "/activities/" + activityId);
        return result;
    }
}
