package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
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
public class EnrollmentService {
    private final JdbcTemplate jdbc;private final CommandReceipts receipts;private final ObjectMapper json;private final TransactionTemplate tx;
    private record Activity(String id,int capacity,String mode,String policy,Instant opens,Instant closes,Instant starts,Instant closedAt){}
    public EnrollmentService(JdbcTemplate jdbc,CommandReceipts receipts,ObjectMapper json,PlatformTransactionManager manager){
        this.jdbc=jdbc;this.receipts=receipts;this.json=json;tx=new TransactionTemplate(manager);tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public DraftService.Result enroll(String actor,String rawId,String key,Map<String,Object> input){
        String id=DraftFields.positiveId(rawId,"activityId");
        if(key==null || !key.matches("[A-Za-z0-9._:-]{1,128}"))throw DraftFields.invalid(Map.of("idempotencyKey","缺少或非法的Idempotency-Key"));
        for(String field:input.keySet())if(!Set.of("expectedEnrollmentMode","expectedPreviousAttemptId").contains(field))throw DraftFields.invalid(Map.of(field,"此字段不可写"));
        Object rawMode=input.get("expectedEnrollmentMode");
        if(!(rawMode instanceof String mode) || !Set.of("FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED").contains(mode))throw DraftFields.invalid(Map.of("expectedEnrollmentMode","请提供有效的报名模式"));
        String previous=input.get("expectedPreviousAttemptId")==null?null:DraftFields.positiveId(input.get("expectedPreviousAttemptId"),"expectedPreviousAttemptId");
        Map<String,Object> canonical=new TreeMap<>();canonical.put("method","POST");canonical.put("target",id+"/registrations");canonical.put("expectedEnrollmentMode",mode);canonical.put("expectedPreviousAttemptId",previous);
        String digest=DraftService.digest(json.writeValueAsString(canonical));
        try{return tx.execute(status->execute(actor,id,key,digest,mode,previous));}
        catch(DuplicateKeyException race){return tx.execute(status->{activity(id,false);return receipts.find(actor,key).map(r->replay(r,digest)).orElseThrow(()->race);});}
    }
    private DraftService.Result execute(String actor,String id,String key,String digest,String expectedMode,String previous){
        Activity a=activity(id,true);var prior=receipts.find(actor,key);if(prior.isPresent())return replay(prior.get(),digest);
        Instant first=now();
        var slots=jdbc.queryForList("SELECT slot_id,current_attempt_id FROM participation_slots WHERE activity_id=? AND user_id=?",id,actor);
        String slot=slots.isEmpty()?null:slots.getFirst().get("slot_id").toString();
        if(!slots.isEmpty() && slots.getFirst().get("current_attempt_id")!=null)throw failure("ALREADY_PARTICIPATING","已有当前报名，请先查询本人结果");
        if(slot!=null && jdbc.queryForObject("SELECT COUNT(*) FROM registration_attempts WHERE slot_id=?",Long.class,slot)>0)throw failure("STATE_CONFLICT","已有报名历史，请查询本人结果；当前不接受重报");
        if(previous!=null)throw failure("STATE_CONFLICT","先前报名记录不匹配，请重新查询");
        validate(a,expectedMode,first);
        boolean direct="FIRST_COME_FIRST_SERVED".equals(a.mode);
        String state=direct?"CONFIRMED":"PENDING";
        if(direct){
            long confirmed=jdbc.queryForObject("SELECT COUNT(*) FROM registration_attempts WHERE activity_id=? AND state='CONFIRMED'",Long.class,id);
            if(confirmed>=a.capacity)throw failure("CAPACITY_FULL","活动名额已满，请刷新查看最新信息");
            if(jdbc.queryForObject("SELECT COUNT(*) FROM registration_attempts WHERE activity_id=? AND state='WAITLISTED'",Long.class,id)>0)throw failure("STATE_CONFLICT","已有候补记录待处理，请刷新后重试");
        }
        Instant submitted=now();validate(a,expectedMode,submitted);
        long max=jdbc.queryForObject("SELECT COALESCE(MAX(application_seq),0) FROM registration_attempts WHERE activity_id=?",Long.class,id);
        if(max==Long.MAX_VALUE)throw failure("STATE_CONFLICT","受理序号已达上限");String seq=Long.toString(max+1);
        if(slot==null){GeneratedKeyHolder keys=new GeneratedKeyHolder();jdbc.update(c->{var s=c.prepareStatement("INSERT INTO participation_slots(activity_id,user_id) VALUES (?,?)",Statement.RETURN_GENERATED_KEYS);s.setString(1,id);s.setString(2,actor);return s;},keys);slot=Objects.requireNonNull(keys.getKey()).toString();}
        String actualSlot=slot;GeneratedKeyHolder keys=new GeneratedKeyHolder();
        jdbc.update(c->{var s=c.prepareStatement("INSERT INTO registration_attempts(activity_id,slot_id,state,submitted_at,application_seq) VALUES (?,?,?,?,?)",Statement.RETURN_GENERATED_KEYS);s.setString(1,id);s.setString(2,actualSlot);s.setString(3,state);s.setObject(4,LocalDateTime.ofInstant(submitted,ZoneOffset.UTC));s.setString(5,seq);return s;},keys);
        String attempt=Objects.requireNonNull(keys.getKey()).toString();jdbc.update("UPDATE participation_slots SET current_attempt_id=? WHERE slot_id=?",attempt,actualSlot);
        Map<String,Object> data=new LinkedHashMap<>();data.put("activityId",id);data.put("attempt",attempt(attempt,id,state,submitted.toString(),seq,"1",true));data.put("exitRequest",null);data.put("hasParticipation",direct);
        receipts.insert(actor,key,digest,id,201,data);validate(a,expectedMode,now());
        return new DraftService.Result(201,data,false);
    }
    public Map<String,Object> mine(String actor,String rawId){
        String id=DraftFields.positiveId(rawId,"activityId");
        return jdbc.query("""
            SELECT a.activity_id,a.owner_id,a.exit_policy,a.starts_at,UTC_TIMESTAMP(6) AS read_time,
              c.attempt_id AS current_id,c.state AS current_state,c.submitted_at AS current_submitted,c.application_seq AS current_seq,c.version AS current_version,c.participation_reviewed_at AS current_reviewed,c.participation_review_reason AS current_reason,c.withdrawn_at AS current_withdrawn,c.exited_at AS current_exited,c.pending_exit_request_id AS current_pending_exit,
              l.attempt_id AS latest_id,l.state AS latest_state,l.submitted_at AS latest_submitted,l.application_seq AS latest_seq,l.version AS latest_version,l.participation_reviewed_at AS latest_reviewed,l.participation_review_reason AS latest_reason,l.withdrawn_at AS latest_withdrawn,l.exited_at AS latest_exited,l.pending_exit_request_id AS latest_pending_exit,
            """+ExitRequestReader.columns("cq","cq")+","+ExitRequestReader.columns("lq","lq")+" "+"""
            FROM activities a LEFT JOIN participation_slots s ON s.activity_id=a.activity_id AND s.user_id=?
              LEFT JOIN registration_attempts c ON c.slot_id=s.slot_id AND c.attempt_id=s.current_attempt_id
              LEFT JOIN registration_attempts l ON l.slot_id=s.slot_id AND l.attempt_id=(SELECT r.attempt_id FROM registration_attempts r WHERE r.slot_id=s.slot_id ORDER BY r.submitted_at DESC,r.application_seq DESC LIMIT 1)
              LEFT JOIN exit_requests cq ON cq.exit_request_id=c.pending_exit_request_id AND cq.attempt_id=c.attempt_id AND cq.state='PENDING'
              LEFT JOIN exit_requests lq ON lq.attempt_id=COALESCE(c.attempt_id,l.attempt_id) AND lq.exit_request_id=(SELECT e.exit_request_id FROM exit_requests e WHERE e.attempt_id=COALESCE(c.attempt_id,l.attempt_id) ORDER BY e.submitted_at DESC,e.exit_request_id DESC LIMIT 1)
            WHERE a.activity_id=? AND a.status='PUBLISHED' AND a.published_at IS NOT NULL
            """,(r,n)->{
                Map<String,Object> current=readAttempt(r,"current",id,true),latest=readAttempt(r,"latest",id,Objects.equals(r.getString("current_id"),r.getString("latest_id")));
                Map<String,Object> result=new LinkedHashMap<>();result.put("activityId",id);result.put("canManage",actor.equals(r.getString("owner_id")));result.put("exitPolicy",r.getString("exit_policy"));result.put("currentAttempt",current);result.put("latestAttempt",latest);result.put("currentExitRequest",ExitRequestReader.read(r,"cq"));result.put("latestExitRequest",ExitRequestReader.read(r,"lq"));
                result.put("canExit",current!=null && "CONFIRMED".equals(current.get("state")) && "FREE".equals(r.getString("exit_policy")) && time(r,"read_time").isBefore(time(r,"starts_at")));result.put("hasParticipation",current!=null && "CONFIRMED".equals(current.get("state")));result.put("processingClosed",!time(r,"read_time").isBefore(time(r,"starts_at")));return result;
            },actor,id).stream().findFirst().orElseThrow(EnrollmentService::missing);
    }
    private Activity activity(String id,boolean lock){return jdbc.query("SELECT activity_id,capacity,enrollment_mode,exit_policy,registration_opens_at,registration_closes_at,starts_at,registration_closed_at FROM activities WHERE activity_id=? AND status='PUBLISHED' AND published_at IS NOT NULL"+(lock?" FOR UPDATE":""),
        (r,n)->new Activity(r.getString(1),r.getInt(2),r.getString(3),r.getString(4),time(r,"registration_opens_at"),time(r,"registration_closes_at"),time(r,"starts_at"),time(r,"registration_closed_at")),id).stream().findFirst().orElseThrow(EnrollmentService::missing);}
    private static void validate(Activity a,String expected,Instant now){
        if(!a.mode.equals(expected))throw failure("STATE_CONFLICT","报名方式已变化，请刷新活动后重新确认操作");
        validateTime(now,a.opens,a.closes,a.starts,a.closedAt);
    }
    public static void validateTime(Instant now,Instant opens,Instant closes,Instant starts,Instant closedAt){
        if(closedAt!=null || !now.isBefore(closes)||!now.isBefore(starts))throw failure("REGISTRATION_CLOSED","报名已截止或活动已开始");
        if(now.isBefore(opens))throw failure("REGISTRATION_NOT_OPEN","报名尚未开始");
    }
    private static Map<String,Object> readAttempt(ResultSet r,String prefix,String id,boolean current)throws SQLException{
        String attempt=r.getString(prefix+"_id");if(attempt==null)return null;
        Map<String,Object> data=attempt(attempt,id,r.getString(prefix+"_state"),time(r,prefix+"_submitted").toString(),r.getString(prefix+"_seq"),r.getString(prefix+"_version"),current);Instant reviewed=time(r,prefix+"_reviewed");data.put("participationReviewedAt",reviewed==null?null:reviewed.toString());data.put("participationReviewReason",r.getString(prefix+"_reason"));Instant withdrawn=time(r,prefix+"_withdrawn");data.put("withdrawnAt",withdrawn==null?null:withdrawn.toString());Instant exited=time(r,prefix+"_exited");data.put("exitedAt",exited==null?null:exited.toString());data.put("pendingExitRequestId",r.getString(prefix+"_pending_exit"));return data;
    }
    static Map<String,Object> attempt(String attempt,String id,String state,String submitted,String seq,String version,boolean current){
        Map<String,Object> data=new LinkedHashMap<>();data.put("attemptId",attempt);data.put("activityId",id);data.put("state",state);data.put("submittedAt",submitted);data.put("applicationSeq",seq);data.put("version",version);data.put("pendingExitRequestId",null);data.put("isCurrent",current);data.put("participationReviewedAt",null);data.put("participationReviewReason",null);data.put("withdrawnAt",null);data.put("exitedAt",null);return data;
    }
    private DraftService.Result replay(CommandReceipts.Receipt receipt,String digest){if(!receipt.digest().equals(digest))throw failure("IDEMPOTENCY_CONFLICT","同一请求编号已用于不同操作");return new DraftService.Result(receipt.status(),receipt.data(),true);}
    private Instant now(){return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));}
    private static Instant time(ResultSet r,String name)throws SQLException{LocalDateTime value=r.getObject(name,LocalDateTime.class);return value==null?null:value.toInstant(ZoneOffset.UTC);}
    private static ApiFailure failure(String code,String message){return new ApiFailure(409,code,message,Map.of());}
    private static ApiFailure missing(){return new ApiFailure(404,"NOT_FOUND","未找到已发布活动",Map.of());}
}
