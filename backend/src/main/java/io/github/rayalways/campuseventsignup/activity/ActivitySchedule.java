package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

record ActivitySchedule(Instant opens, Instant closes, Instant starts, Instant ends, Instant closedAt) {
    static final Set<String> FIELDS = Set.of("registrationOpensAt", "registrationClosesAt", "startsAt", "endsAt");

    static ActivitySchedule read(ResultSet row) throws SQLException {
        return new ActivitySchedule(time(row, "registration_opens_at"), time(row, "registration_closes_at"),
            time(row, "starts_at"), time(row, "ends_at"), time(row, "registration_closed_at"));
    }

    ActivitySchedule merge(Map<String,Instant> patch) {
        return new ActivitySchedule(patch.getOrDefault("registrationOpensAt", opens),
            patch.getOrDefault("registrationClosesAt", closes), patch.getOrDefault("startsAt", starts),
            patch.getOrDefault("endsAt", ends), closedAt);
    }

    void validateChange(ActivitySchedule next, Instant now) {
        if (!now.isBefore(starts)) {
            throw new ApiFailure(409, "PROCESSING_CLOSED", "活动已开始，不能调整时间", Map.of());
        }
        if (!opens.equals(next.opens) && !now.isBefore(opens)) {
            throw new ApiFailure(409, "STATE_CONFLICT", "报名已开始，不能调整原报名开始时间", Map.of());
        }
        if (!closes.equals(next.closes) && (closedAt != null || !now.isBefore(closes))) {
            throw new ApiFailure(409, "REGISTRATION_CLOSED", "报名已截止，不能调整原报名截止时间", Map.of());
        }

        var errors = new LinkedHashMap<String,String>();
        requireFuture(errors, "registrationOpensAt", opens, next.opens, now);
        requireFuture(errors, "registrationClosesAt", closes, next.closes, now);
        requireFuture(errors, "startsAt", starts, next.starts, now);
        requireFuture(errors, "endsAt", ends, next.ends, now);
        if (!next.opens.isBefore(next.closes)) errors.putIfAbsent("registrationClosesAt", "报名截止须晚于报名开始");
        if (next.closes.isAfter(next.starts)) errors.putIfAbsent("startsAt", "活动开始不得早于报名截止");
        if (next.ends != null && !next.ends.isAfter(next.starts)) errors.putIfAbsent("endsAt", "活动结束须晚于活动开始");
        if (!errors.isEmpty()) throw new ApiFailure(400, "VALIDATION_ERROR", "请检查活动时间", Map.of("fields", errors));
    }

    ActivitySchedule captureClosure(Instant now) {
        if (closedAt != null || now.isBefore(closes)) return this;
        return new ActivitySchedule(opens, closes, starts, ends, closes);
    }

    Map<String,String> snapshot() {
        var snapshot = new LinkedHashMap<String,String>();
        snapshot.put("registrationOpensAt", opens.toString());
        snapshot.put("registrationClosesAt", closes.toString());
        snapshot.put("startsAt", starts.toString());
        snapshot.put("endsAt", ends == null ? null : ends.toString());
        snapshot.put("admissionClosedAt", closedAt == null ? null : closedAt.toString());
        return snapshot;
    }

    static LocalDateTime utc(Instant time) {
        return time == null ? null : LocalDateTime.ofInstant(time, ZoneOffset.UTC);
    }

    private static Instant time(ResultSet row, String name) throws SQLException {
        LocalDateTime value = row.getObject(name, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    private static void requireFuture(Map<String,String> errors, String name, Instant old, Instant next, Instant now) {
        if (next != null && !Objects.equals(old, next) && !now.isBefore(next)) {
            errors.put(name, "新时间须晚于当前时间");
        }
    }
}
