package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class RegistrationQueue {
    private static final String DIRECT = "FIRST_COME_FIRST_SERVED";
    private static final String CURRENT = """
        FROM registration_attempts r
        JOIN participation_slots s ON s.activity_id=r.activity_id AND s.slot_id=r.slot_id
            AND s.current_attempt_id=r.attempt_id
        WHERE r.activity_id=? AND r.state=?
        """;
    private static final String ORDERED = "SELECT r.attempt_id,r.version " + CURRENT
        + " ORDER BY r.submitted_at,r.application_seq";
    private final JdbcTemplate jdbc;

    private record Candidate(String attempt, long version) { }

    RegistrationQueue(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // 调用方先锁活动，并在各自的业务事务内调用。
    void migrate(String id, String newMode, int capacity, Instant starts) {
        boolean direct = DIRECT.equals(newMode);
        String source = direct ? "PENDING" : "WAITLISTED";
        int seats = direct ? freeSeats(id, capacity) : 0;
        var candidates = jdbc.query(ORDERED, RegistrationQueue::candidate, id, source);
        for (int index = 0; index < candidates.size(); index++) {
            String destination = direct ? (index < seats ? "CONFIRMED" : "WAITLISTED") : "PENDING";
            move(id, candidates.get(index), source, destination, starts);
        }
    }

    void fillWaitlist(String id, String mode, int capacity, Instant starts) {
        if (!DIRECT.equals(mode)) return;
        int seats = freeSeats(id, capacity);
        if (seats == 0) return;
        var candidates = jdbc.query(ORDERED + " LIMIT ?", RegistrationQueue::candidate, id, "WAITLISTED", seats);
        for (Candidate candidate : candidates) {
            move(id, candidate, "WAITLISTED", "CONFIRMED", starts);
        }
    }

    boolean hasWaiting(String id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 " + CURRENT + ")",
            Boolean.class, id, "WAITLISTED"));
    }

    int freeSeats(String id, int capacity) {
        long confirmed = confirmedCount(id);
        if (confirmed > capacity) {
            throw new ApiFailure(500, "INTERNAL_ERROR", "活动名额数据异常", Map.of());
        }
        return capacity - (int) confirmed;
    }

    long confirmedCount(String id) {
        return jdbc.queryForObject(
            "SELECT COUNT(*) FROM registration_attempts WHERE activity_id=? AND state='CONFIRMED'", Long.class, id);
    }

    private void move(String id, Candidate candidate, String source, String destination, Instant starts) {
        var limit = LocalDateTime.ofInstant(starts, ZoneOffset.UTC);
        int changed = jdbc.update("""
            UPDATE registration_attempts SET state=?,version=version+1
            WHERE activity_id=? AND attempt_id=? AND state=? AND version=?
                AND version < 9223372036854775807 AND UTC_TIMESTAMP(6) < ?
            """, destination, id, candidate.attempt(), source, candidate.version(), limit);
        if (changed != 1) {
            LocalDateTime now = jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",
                (row, index) -> row.getObject(1, LocalDateTime.class));
            if (!now.isBefore(limit)) {
                throw new ApiFailure(409, "PROCESSING_CLOSED", "活动已开始，报名处理已截止", Map.of());
            }
            throw new ApiFailure(409, "STATE_CONFLICT", "报名申请状态或版本已变化", Map.of());
        }
    }

    private static Candidate candidate(ResultSet row, int index) throws SQLException {
        return new Candidate(row.getString("attempt_id"), row.getLong("version"));
    }
}
