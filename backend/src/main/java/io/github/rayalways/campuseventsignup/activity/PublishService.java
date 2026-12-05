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
public class PublishService {
    private final JdbcTemplate jdbc;
    private final DraftService drafts;
    private final CommandReceipts receipts;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    public PublishService(JdbcTemplate jdbc,DraftService drafts,CommandReceipts receipts,ObjectMapper json,PlatformTransactionManager manager) {
        this.jdbc=jdbc;this.drafts=drafts;this.receipts=receipts;this.json=json;
        tx=new TransactionTemplate(manager);tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public DraftService.Result publish(String actor,String rawId,String key,Map<String,Object> input) {
        String id=DraftFields.positiveId(rawId,"activityId");
        if(key==null || !key.matches("[A-Za-z0-9._:-]{1,128}")) throw DraftFields.invalid(Map.of("idempotencyKey","缺少或非法的Idempotency-Key"));
        if(!input.keySet().equals(Set.of("expectedConfigVersion"))) throw DraftFields.invalid(Map.of("request","发布仅接受expectedConfigVersion"));
        String version=DraftFields.positiveId(input.get("expectedConfigVersion"),"expectedConfigVersion");
        Map<String,Object> canonical=new TreeMap<>();canonical.put("method","POST");canonical.put("target",id+"/publish");canonical.put("expectedConfigVersion",version);
        String digest=DraftService.digest(json.writeValueAsString(canonical));
        try { return tx.execute(status -> execute(actor,id,key,digest,version)); }
        catch(DuplicateKeyException race) {
            return tx.execute(status -> {
                drafts.owned(actor,id,false);
                return receipts.find(actor,key).map(receipt -> replay(receipt,digest)).orElseThrow(() -> race);
            });
        }
    }
    private DraftService.Result execute(String actor,String id,String key,String digest,String version) {
        Map<String,Object> current=drafts.owned(actor,id,true);
        var old=receipts.find(actor,key);
        if(old.isPresent())return replay(old.get(),digest);
        if(!"DRAFT".equals(current.get("status")) || !version.equals(current.get("configVersion")) || Long.parseLong(version)==Long.MAX_VALUE)
            throw new ApiFailure(409,"STATE_CONFLICT","活动状态或版本已变化，请重新读取",Map.of());
        Map<String,Object> saved=new LinkedHashMap<>();for(String field:DraftFields.NAMES)saved.put(field,current.get(field));
        DraftFields fields=DraftFields.parse(saved,false);
        Map<String,String> missing=new LinkedHashMap<>();
        for(String field:DraftFields.NAMES)if(!field.equals("endsAt") && fields.values().get(field)==null)missing.put(field,"发布前请先填写并保存此项");
        if(!missing.isEmpty())throw DraftFields.invalid(missing);
        checkDeadline(fields,databaseTime());
        Instant publishedAt=databaseTime();checkDeadline(fields,publishedAt);
        jdbc.update("UPDATE activities SET status='PUBLISHED',config_version=config_version+1,published_at=?,updated_at=? WHERE activity_id=?",
            LocalDateTime.ofInstant(publishedAt,ZoneOffset.UTC),LocalDateTime.ofInstant(publishedAt,ZoneOffset.UTC),id);
        Map<String,Object> data=publicActivity(id);
        receipts.insert(actor,key,digest,id,200,data);
        // A slow statement or receipt insert must not let a command commit across the deadline.
        checkDeadline(fields,databaseTime());
        return new DraftService.Result(200,data,false);
    }
    public Map<String,Object> publicActivity(String rawId) {
        String id=DraftFields.positiveId(rawId,"activityId");
        return jdbc.query("SELECT a.*,u.nickname,UTC_TIMESTAMP(6) AS read_time FROM activities a JOIN users u ON u.user_id=a.owner_id WHERE a.activity_id=? AND a.status='PUBLISHED' AND a.published_at IS NOT NULL",
            (row,n) -> {
                Map<String,Object> data=new LinkedHashMap<>();
                data.put("activityId",row.getString("activity_id"));data.put("status",row.getString("status"));
                data.put("title",row.getString("title"));data.put("description",row.getString("description"));data.put("location",row.getString("location"));
                data.put("capacity",row.getObject("capacity",Integer.class));data.put("enrollmentMode",row.getString("enrollment_mode"));data.put("exitPolicy",row.getString("exit_policy"));
                for(String[] time:List.of(new String[]{"registrationOpensAt","registration_opens_at"},new String[]{"registrationClosesAt","registration_closes_at"},
                    new String[]{"startsAt","starts_at"},new String[]{"endsAt","ends_at"},new String[]{"publishedAt","published_at"})) {
                    Instant value=instant(row,time[1]);data.put(time[0],value==null?null:value.toString());
                }
                Instant now=instant(row,"read_time"),opens=instant(row,"registration_opens_at"),closes=instant(row,"registration_closes_at");
                Instant starts=instant(row,"starts_at"),ends=instant(row,"ends_at");
                data.put("organizer",Map.of("displayName",row.getString("nickname")));data.put("configVersion",row.getString("config_version"));
                data.put("registrationPhase",!now.isBefore(closes)?"CLOSED":now.isBefore(opens)?"NOT_OPEN":"OPEN");
                data.put("hasStarted",!now.isBefore(starts));data.put("hasEnded",ends==null?null:!now.isBefore(ends));
                data.put("detailUrl","/activities/"+id);return data;
            },id).stream().findFirst().orElseThrow(() -> new ApiFailure(404,"NOT_FOUND","未找到已发布活动",Map.of()));
    }
    private DraftService.Result replay(CommandReceipts.Receipt receipt,String digest) {
        if(!receipt.digest().equals(digest))throw new ApiFailure(409,"IDEMPOTENCY_CONFLICT","同一请求编号已用于不同操作",Map.of());
        return new DraftService.Result(receipt.status(),receipt.data(),true);
    }
    private Instant databaseTime(){return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->instant(r,1));}
    private static Instant instant(ResultSet row,String name)throws SQLException {
        LocalDateTime time=row.getObject(name,LocalDateTime.class);return time==null?null:time.toInstant(ZoneOffset.UTC);
    }
    private static Instant instant(ResultSet row,int index)throws SQLException {return row.getObject(index,LocalDateTime.class).toInstant(ZoneOffset.UTC);}
    private static void checkDeadline(DraftFields fields,Instant now) {
        if(!now.isBefore(fields.registrationClosesAt()) || !now.isBefore(fields.startsAt()))
            throw new ApiFailure(409,"REGISTRATION_CLOSED","已到报名截止或活动开始，不能发布；请先修改并保存草稿时间",Map.of());
    }
}
