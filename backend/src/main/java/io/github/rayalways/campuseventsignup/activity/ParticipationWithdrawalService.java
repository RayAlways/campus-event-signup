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
public class ParticipationWithdrawalService {
    private final JdbcTemplate jdbc;
    private final CommandReceipts receipts;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private record Activity(String status, Instant starts) { }
    private record Target(String slot, String current, String state, String version, Instant submitted, String seq) { }

    public ParticipationWithdrawalService(JdbcTemplate jdbc, CommandReceipts receipts, ObjectMapper json, PlatformTransactionManager manager) {
        this.jdbc = jdbc; this.receipts = receipts; this.json = json;
        tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public DraftService.Result withdraw(String actor, String rawId, String rawAttempt, String key, Map<String,Object> input) {
        String id = DraftFields.positiveId(rawId, "activityId"), attempt = DraftFields.positiveId(rawAttempt, "attemptId");
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}")) throw invalid("idempotencyKey", "缺少或非法的Idempotency-Key");
        for (String field : input.keySet()) if (!field.equals("expectedVersion")) throw invalid(field, "此字段不可写");
        String version = DraftFields.positiveId(input.get("expectedVersion"), "expectedVersion");
        Map<String,Object> intent = new TreeMap<>();
        intent.put("method", "POST"); intent.put("target", id + "/registrations/" + attempt + "/withdraw"); intent.put("expectedVersion", version);
        String digest = DraftService.digest(json.writeValueAsString(intent));
        try {
            return tx.execute(s -> execute(actor, id, attempt, key, digest, version));
        } catch (DuplicateKeyException race) {
            // The failed business transaction has rolled back before looking up a competing receipt.
            return tx.execute(s -> {
                activity(id, false); target(actor, id, attempt);
                return receipts.find(actor, key).map(r -> replay(r, digest)).orElseThrow(() -> race);
            });
        }
    }

    private DraftService.Result execute(String actor, String id, String attempt, String key, String digest, String version) {
        Activity activity = activity(id, true);
        Target target = target(actor, id, attempt);
        var old = receipts.find(actor, key);
        if (old.isPresent()) return replay(old.get(), digest);
        Instant first = now();
        if (!attempt.equals(target.current) || !Set.of("PENDING", "WAITLISTED").contains(target.state) || !version.equals(target.version)
                || Long.parseLong(version) == Long.MAX_VALUE) throw conflict("申请状态或版本已变化，请重新查询本人结果");
        validate(activity, first);
        Instant withdrawn = now(); validate(activity, withdrawn);
        int changed = jdbc.update("UPDATE registration_attempts SET state='WITHDRAWN',version=version+1,withdrawn_at=? WHERE attempt_id=? AND state=? AND version=?",
                LocalDateTime.ofInstant(withdrawn, ZoneOffset.UTC), attempt, target.state, version);
        if (changed != 1) throw conflict("申请状态或版本已变化，请重新查询本人结果");
        if (jdbc.update("UPDATE participation_slots SET current_attempt_id=NULL WHERE slot_id=? AND current_attempt_id=?", target.slot, attempt) != 1)
            throw conflict("当前申请已变化，请重新查询本人结果");
        Map<String,Object> resultAttempt = EnrollmentService.attempt(attempt, id, "WITHDRAWN", target.submitted.toString(), target.seq,
                Long.toString(Long.parseLong(version) + 1), false);
        resultAttempt.put("withdrawnAt", withdrawn.toString());
        Map<String,Object> data = new LinkedHashMap<>();
        data.put("activityId", id); data.put("attempt", resultAttempt); data.put("exitRequest", null); data.put("hasParticipation", false);
        receipts.insert(actor, key, digest, id, 200, data);
        validate(activity, now());
        return new DraftService.Result(200, data, false);
    }

    private Activity activity(String id, boolean lock) {
        return jdbc.query("SELECT status,starts_at,published_at FROM activities WHERE activity_id=?" + (lock ? " FOR UPDATE" : ""), (r,n) -> {
            if ("DRAFT".equals(r.getString("status")) || r.getObject("published_at") == null) throw missing();
            return new Activity(r.getString("status"), time(r, "starts_at"));
        }, id).stream().findFirst().orElseThrow(ParticipationWithdrawalService::missing);
    }

    private Target target(String actor, String id, String attempt) {
        return jdbc.query("""
            SELECT r.slot_id,s.current_attempt_id,r.state,r.version,r.submitted_at,r.application_seq
            FROM registration_attempts r JOIN participation_slots s ON s.slot_id=r.slot_id AND s.activity_id=r.activity_id
            WHERE r.activity_id=? AND r.attempt_id=? AND s.user_id=?
            """, (r,n) -> new Target(r.getString("slot_id"), r.getString("current_attempt_id"), r.getString("state"),
                r.getString("version"), time(r, "submitted_at"), r.getString("application_seq")), id, attempt, actor)
            .stream().findFirst().orElseThrow(ParticipationWithdrawalService::missing);
    }

    private static void validate(Activity activity, Instant now) {
        if (!"PUBLISHED".equals(activity.status)) throw conflict("活动状态已变化，请刷新后重试");
        validateTime(now, activity.starts);
    }
    public static void validateTime(Instant now, Instant starts) {
        if (!now.isBefore(starts)) throw new ApiFailure(409, "WITHDRAWAL_CLOSED", "活动已开始，撤回处理已截止", Map.of());
    }
    private DraftService.Result replay(CommandReceipts.Receipt receipt, String digest) {
        if (!receipt.digest().equals(digest)) throw new ApiFailure(409, "IDEMPOTENCY_CONFLICT", "同一请求编号已用于不同操作", Map.of());
        return new DraftService.Result(receipt.status(), receipt.data(), true);
    }
    private Instant now() { return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)", (r,n) -> r.getObject(1, LocalDateTime.class).toInstant(ZoneOffset.UTC)); }
    private static Instant time(ResultSet r, String column) throws SQLException { return r.getObject(column, LocalDateTime.class).toInstant(ZoneOffset.UTC); }
    private static ApiFailure invalid(String field, String message) { return new ApiFailure(400, "VALIDATION_ERROR", "请检查撤回请求", Map.of("fields", Map.of(field, message))); }
    private static ApiFailure conflict(String message) { return new ApiFailure(409, "STATE_CONFLICT", message, Map.of()); }
    private static ApiFailure missing() { return new ApiFailure(404, "NOT_FOUND", "未找到可撤回的活动或本人申请", Map.of()); }
}
