package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@Service
public class ParticipationExitService {
    private final JdbcTemplate jdbc;
    private final CommandReceipts receipts;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final RegistrationQueue queue;

    private record Activity(String status, String policy, String mode, int capacity, Instant starts) {}
    private record Target(String slot, String current, String state, String version,
                          Instant submitted, String seq, Instant reviewed, String reason,
                          String pendingExitRequestId, Map<String,Object> pendingExitRequest) {}

    public ParticipationExitService(JdbcTemplate jdbc, CommandReceipts receipts, ObjectMapper json,
                                    PlatformTransactionManager manager, RegistrationQueue queue) {
        this.jdbc = jdbc; this.receipts = receipts; this.json = json; this.queue = queue;
        tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public DraftService.Result exit(String actor, String rawId, String rawAttempt, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId");
        String attempt = DraftFields.positiveId(rawAttempt, "attemptId");
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}"))
            throw DraftFields.invalid(Map.of("idempotencyKey", "缺少或非法的Idempotency-Key"));
        for (String field : input.keySet()) if (!"expectedVersion".equals(field))
            throw DraftFields.invalid(Map.of(field, "此字段不可写"));
        String version = DraftFields.positiveId(input.get("expectedVersion"), "expectedVersion");
        String digest = DraftService.digest(json.writeValueAsString(new TreeMap<>(Map.of(
            "method", "POST", "target", id + "/registrations/" + attempt + "/exit", "expectedVersion", version))));
        try {
            return tx.execute(s -> execute(actor, id, attempt, key, digest, version));
        } catch (DuplicateKeyException race) {
            // A key reused concurrently on another activity must roll back every write here.
            return tx.execute(s -> {
                activity(id, false); target(actor, id, attempt);
                return receipts.find(actor, key).map(r -> replay(r, digest)).orElseThrow(() -> race);
            });
        }
    }

    private DraftService.Result execute(String actor, String id, String attempt, String key, String digest, String version) {
        // Enrollment and participation review take this same lock before counting or changing seats.
        Activity activity = activity(id, true);
        Target target = target(actor, id, attempt);
        var prior = receipts.find(actor, key);
        if (prior.isPresent()) return replay(prior.get(), digest);
        if ("CANCELLED".equals(activity.status)) throw new ApiFailure(409, "PROCESSING_CLOSED", "活动已取消", Map.of());
        if (!attempt.equals(target.current) || !"CONFIRMED".equals(target.state) || !version.equals(target.version)
                || Long.parseLong(version) == Long.MAX_VALUE)
            throw conflict("参加记录或版本已变化，请重新查询本人结果");
        validate(activity, now());
        Instant exited = now();
        validate(activity, exited);
        var time = LocalDateTime.ofInstant(exited, ZoneOffset.UTC);
        Map<String,Object> closedRequest = target.pendingExitRequestId == null ? null
            : closePendingRequest(id, attempt, target, exited, time);
        int changed = jdbc.update("""
            UPDATE registration_attempts SET state='EXITED', version=version+1, exited_at=?, pending_exit_request_id=NULL
            WHERE activity_id=? AND attempt_id=? AND version=? AND state='CONFIRMED' AND pending_exit_request_id <=> ?
            """, time, id, attempt, version, target.pendingExitRequestId);
        if (changed != 1) throw conflict("参加记录已变化，请重新查询本人结果");
        if (jdbc.update("UPDATE participation_slots SET current_attempt_id=NULL WHERE slot_id=? AND current_attempt_id=?",
                target.slot, attempt) != 1) throw conflict("当前参加记录已变化，请重新查询本人结果");
        queue.fillWaitlist(id, activity.mode, activity.capacity, activity.starts);
        Map<String,Object> result = EnrollmentService.attempt(attempt, id, "EXITED", target.submitted.toString(),
            target.seq, Long.toString(Long.parseLong(version) + 1), false);
        result.put("participationReviewedAt", target.reviewed == null ? null : target.reviewed.toString());
        result.put("participationReviewReason", target.reason);
        result.put("exitedAt", exited.toString());
        Map<String,Object> data = new LinkedHashMap<>();
        data.put("activityId", id); data.put("attempt", result); data.put("exitRequest", closedRequest); data.put("hasParticipation", false);
        receipts.insert(actor, key, digest, id, 200, data);
        validate(activity, now());
        return new DraftService.Result(200, data, false);
    }

    private Map<String,Object> closePendingRequest(String id, String attempt, Target target, Instant exited, LocalDateTime time) {
        var pending = target.pendingExitRequest;
        if (pending == null || !"PENDING".equals(pending.get("state"))) {
            throw conflict("退出申请状态已变化，请重新查询本人结果");
        }
        String version = (String) pending.get("version");
        long previous = Long.parseLong(version);
        if (previous == Long.MAX_VALUE) throw conflict("退出申请版本已变化");
        if (jdbc.update("""
            UPDATE exit_requests SET state='CLOSED_PARTICIPATION_ENDED', version=version+1, resolved_at=?
            WHERE activity_id=? AND attempt_id=? AND exit_request_id=? AND state='PENDING' AND version=?
            """, time, id, attempt, target.pendingExitRequestId, version) != 1) {
            throw conflict("退出申请状态已变化，请重新查询本人结果");
        }
        return ExitRequestReader.dto(target.pendingExitRequestId, attempt, "CLOSED_PARTICIPATION_ENDED",
            (String) pending.get("reason"), Long.toString(previous + 1),
            Instant.parse((String) pending.get("submittedAt")), exited);
    }

    private Activity activity(String id, boolean lock) {
        return jdbc.query("SELECT status,exit_policy,enrollment_mode,capacity,starts_at FROM activities WHERE activity_id=? AND status IN ('PUBLISHED','CANCELLED') AND published_at IS NOT NULL"
            + (lock ? " FOR UPDATE" : ""), (r,n) -> new Activity(r.getString("status"), r.getString("exit_policy"), r.getString("enrollment_mode"),
                r.getInt("capacity"), time(r, "starts_at")), id)
            .stream().findFirst().orElseThrow(ParticipationExitService::missing);
    }

    private Target target(String actor, String id, String attempt) {
        // The organizer has no override, and foreign attempt IDs reveal no participant information.
        return jdbc.query("""
            SELECT r.*,s.current_attempt_id,
            """ + ExitRequestReader.columns("e", "pending") + """
              FROM registration_attempts r
              JOIN participation_slots s ON s.slot_id=r.slot_id AND s.activity_id=r.activity_id
              LEFT JOIN exit_requests e ON e.exit_request_id=r.pending_exit_request_id
                AND e.activity_id=r.activity_id AND e.attempt_id=r.attempt_id
            WHERE r.activity_id=? AND r.attempt_id=? AND s.user_id=?
            """, (r,n) -> new Target(r.getString("slot_id"), r.getString("current_attempt_id"), r.getString("state"),
                r.getString("version"), time(r,"submitted_at"), r.getString("application_seq"),
                time(r,"participation_reviewed_at"), r.getString("participation_review_reason"),
                r.getString("pending_exit_request_id"), ExitRequestReader.read(r, "pending")), id, attempt, actor)
            .stream().findFirst().orElseThrow(ParticipationExitService::missing);
    }

    private static void validate(Activity activity, Instant now) {
        if (!"FREE".equals(activity.policy)) throw new ApiFailure(409, "EXIT_REVIEW_REQUIRED", "此活动退出须审核，不能直接退出", Map.of());
        validateTime(now, activity.starts);
    }
    public static void validateTime(Instant now, Instant starts) {
        if (!now.isBefore(starts)) throw new ApiFailure(409, "EXIT_CLOSED", "活动已开始，不能退出", Map.of());
    }
    private DraftService.Result replay(CommandReceipts.Receipt receipt, String digest) {
        if (!receipt.digest().equals(digest)) throw new ApiFailure(409, "IDEMPOTENCY_CONFLICT", "同一请求编号已用于不同操作", Map.of());
        return new DraftService.Result(receipt.status(), receipt.data(), true);
    }
    private Instant now() {
        return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)", (r,n) -> r.getObject(1, LocalDateTime.class).toInstant(ZoneOffset.UTC));
    }
    private static Instant time(ResultSet r, String column) throws SQLException {
        LocalDateTime t = r.getObject(column, LocalDateTime.class); return t == null ? null : t.toInstant(ZoneOffset.UTC);
    }
    private static ApiFailure conflict(String message) { return new ApiFailure(409, "STATE_CONFLICT", message, Map.of()); }
    private static ApiFailure missing() { return new ApiFailure(404, "NOT_FOUND", "未找到本人的参加记录或已发布活动", Map.of()); }
}
