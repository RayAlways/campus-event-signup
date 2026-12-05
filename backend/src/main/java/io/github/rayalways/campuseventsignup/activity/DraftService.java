package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@Service
public class DraftService {
    private final JdbcTemplate jdbc;
    private final CommandReceipts receipts;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    public record Result(int status, Map<String,Object> data, boolean replayed) { }
    public DraftService(JdbcTemplate jdbc, CommandReceipts receipts, ObjectMapper json, PlatformTransactionManager manager) {
        this.jdbc=jdbc; this.receipts=receipts; this.json=json;
        tx = new TransactionTemplate(manager); tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public Map<String,Object> list(String actor) {
        return Map.of("items", jdbc.query("SELECT activity_id,title,updated_at,config_version FROM activities WHERE owner_id=? AND status='DRAFT' ORDER BY updated_at DESC,activity_id DESC",
            (r,n) -> { Map<String,Object> item=new LinkedHashMap<>(); item.put("activityId",r.getString(1)); item.put("title",r.getString(2));
                item.put("updatedAt",instant(r,"updated_at")); item.put("configVersion",r.getString(4)); return item; },actor));
    }
    public Map<String,Object> read(String actor, String id) {
        Map<String,Object> draft = owned(actor, DraftFields.positiveId(id,"activityId"), false);
        if (!"DRAFT".equals(draft.get("status"))) throw missing();
        return draft;
    }
    public Result save(String actor, String id, String key, Map<String,Object> input) {
        boolean editing = id != null;
        if (editing) id = DraftFields.positiveId(id,"activityId");
        if (key == null || !key.matches("[A-Za-z0-9._:-]{1,128}"))
            throw DraftFields.invalid(Map.of("idempotencyKey","缺少或非法的Idempotency-Key（1至128个ASCII字母、数字、._:-）"));
        DraftFields fields = DraftFields.parse(input, editing);
        String version = editing ? DraftFields.positiveId(input.get("expectedConfigVersion"),"expectedConfigVersion") : null;
        Map<String,Object> canonical = new TreeMap<>(fields.values());
        canonical.put("method",editing?"PUT":"POST"); canonical.put("target",editing?id:"drafts");
        canonical.put("expectedConfigVersion",version);
        String digest = digest(json.writeValueAsString(canonical));
        String target = id;
        try { return tx.execute(status -> execute(actor,target,key,digest,fields,version)); }
        catch (DuplicateKeyException race) {
            // The failed transaction has ended. Recheck permission before reading the winning receipt.
            return tx.execute(status -> {
                if (target != null) owned(actor,target,false);
                return receipts.find(actor,key).map(r -> replay(r,digest)).orElseThrow(() -> race);
            });
        }
    }
    private Result execute(String actor,String id,String key,String digest,DraftFields fields,String version) {
        Map<String,Object> current = id != null ? owned(actor,id,true) : null;
        if (id == null) jdbc.queryForObject("SELECT user_id FROM users WHERE user_id=? FOR UPDATE",String.class,actor);
        var prior = receipts.find(actor,key);
        if (prior.isPresent()) return replay(prior.get(),digest);
        Instant now = jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)", (r,n) -> r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));
        boolean changed = true;
        if (id == null) {
            GeneratedKeyHolder keys = new GeneratedKeyHolder();
            jdbc.update(c -> {
                PreparedStatement s = c.prepareStatement("INSERT INTO activities(owner_id,created_at,updated_at) VALUES (?,?,?)",Statement.RETURN_GENERATED_KEYS);
                s.setString(1,actor); s.setObject(2,utc(now)); s.setObject(3,utc(now)); return s;
            }, keys);
            id = Objects.requireNonNull(keys.getKey()).toString();
            writeFields(id,fields,"1",now);
        } else {
            if (!"DRAFT".equals(current.get("status")) || !version.equals(current.get("configVersion"))) throw conflict();
            changed = !fields.values().entrySet().stream().allMatch(e -> Objects.equals(e.getValue(), currentValue(current,e.getKey())));
            if (changed) {
                long previous = Long.parseLong(version);
                if (previous == Long.MAX_VALUE) throw conflict();
                writeFields(id,fields,Long.toString(previous+1),now);
            }
        }
        Map<String,Object> data = owned(actor,id,false);
        if (version != null) data.put("changed",changed);
        int httpStatus = version == null ? 201 : 200;
        receipts.insert(actor,key,digest,id,httpStatus,data);
        return new Result(httpStatus,data,false);
    }
    private static Object currentValue(Map<String,Object> values,String key) { return values.get(key); }
    private void writeFields(String id,DraftFields f,String version,Instant now) {
        jdbc.update("UPDATE activities SET title=?,description=?,location=?,capacity=?,enrollment_mode=?,exit_policy=?,registration_opens_at=?,registration_closes_at=?,starts_at=?,ends_at=?,config_version=?,updated_at=? WHERE activity_id=?",
            f.title(),f.description(),f.location(),f.capacity(),f.enrollmentMode(),f.exitPolicy(),utc(f.registrationOpensAt()),
            utc(f.registrationClosesAt()),utc(f.startsAt()),utc(f.endsAt()),version,utc(now),id);
    }
    private Map<String,Object> owned(String actor,String id,boolean lock) {
        return jdbc.query("SELECT * FROM activities WHERE activity_id=? AND owner_id=?"+(lock?" FOR UPDATE":""),
            (r,n) -> {
                Map<String,Object> data = new LinkedHashMap<>();
                data.put("activityId",r.getString("activity_id")); data.put("status",r.getString("status"));
                data.put("title",r.getString("title")); data.put("description",r.getString("description")); data.put("location",r.getString("location"));
                data.put("capacity",r.getObject("capacity",Integer.class)); data.put("enrollmentMode",r.getString("enrollment_mode")); data.put("exitPolicy",r.getString("exit_policy"));
                data.put("registrationOpensAt",instant(r,"registration_opens_at")); data.put("registrationClosesAt",instant(r,"registration_closes_at"));
                data.put("startsAt",instant(r,"starts_at")); data.put("endsAt",instant(r,"ends_at"));
                data.put("configVersion",r.getString("config_version")); data.put("createdAt",instant(r,"created_at")); data.put("updatedAt",instant(r,"updated_at"));
                return data;
            },id,actor).stream().findFirst().orElseThrow(DraftService::missing);
    }
    private Result replay(CommandReceipts.Receipt receipt,String digest) {
        if (!receipt.digest().equals(digest)) throw new ApiFailure(409,"IDEMPOTENCY_CONFLICT","同一请求编号已用于不同操作，请确认结果后重新提交",Map.of());
        return new Result(receipt.status(),receipt.data(),true);
    }
    private static String digest(String source) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }
    private static LocalDateTime utc(Instant value) { return value == null ? null : LocalDateTime.ofInstant(value,ZoneOffset.UTC); }
    private static String instant(ResultSet row,String name) throws SQLException {
        LocalDateTime time = row.getObject(name,LocalDateTime.class);
        return time == null ? null : time.toInstant(ZoneOffset.UTC).toString();
    }
    private static ApiFailure missing() { return new ApiFailure(404,"NOT_FOUND","未找到草稿",Map.of()); }
    private static ApiFailure conflict() { return new ApiFailure(409,"STATE_CONFLICT","草稿已变化，请重新读取后再保存",Map.of()); }
}
