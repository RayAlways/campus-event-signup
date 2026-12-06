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
public class ExitRequestService {
    private final JdbcTemplate jdbc;
    private final CommandReceipts receipts;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private record Activity(String status,String policy,Instant starts) {}
    private record Target(String id,String slot,String current,String state,String version,String pending,Instant submitted,String seq,
                          Instant reviewed,String reviewReason,Instant withdrawn,Instant exited,Map<String,Object> request) {}
    public ExitRequestService(JdbcTemplate jdbc,CommandReceipts receipts,ObjectMapper json,PlatformTransactionManager manager) {
        this.jdbc=jdbc;this.receipts=receipts;this.json=json;tx=new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public DraftService.Result change(String actor,String rawId,String rawTarget,String key,Map<String,Object> input,boolean create) {
        String id=DraftFields.positiveId(rawId,"activityId"),target=DraftFields.positiveId(rawTarget,create?"attemptId":"exitRequestId");
        if(key==null||!key.matches("[A-Za-z0-9._:-]{1,128}"))throw invalid("idempotencyKey","缺少或非法的Idempotency-Key");
        Set<String> allowed=create?Set.of("expectedVersion","reason"):Set.of("expectedVersion");
        for(String field:input.keySet())if(!allowed.contains(field))throw invalid(field,"此字段不可写");
        String version=DraftFields.positiveId(input.get("expectedVersion"),"expectedVersion");
        String reason=create?reason(input.get("reason")):null;
        Map<String,Object> intent=new TreeMap<>();
        intent.put("method","POST");intent.put("target",id+(create?"/registrations/"+target+"/exit-requests":"/exit-requests/"+target+"/withdraw"));
        intent.put("expectedVersion",version);if(create)intent.put("reason",reason);
        String digest=DraftService.digest(json.writeValueAsString(intent));
        try { return tx.execute(s->execute(actor,id,target,key,digest,version,reason,create)); }
        catch(DuplicateKeyException race) {
            return tx.execute(s->{activity(id,false);target(actor,id,target,create);
                return receipts.find(actor,key).map(r->replay(r,digest)).orElseThrow(()->race);});
        }
    }
    private DraftService.Result execute(String actor,String id,String rawTarget,String key,String digest,String version,String reason,boolean create) {
        Activity activity=activity(id,true);
        Target target=target(actor,id,rawTarget,create);
        var old=receipts.find(actor,key);if(old.isPresent())return replay(old.get(),digest);
        if(!target.id.equals(target.current)||!"CONFIRMED".equals(target.state)||target.version.equals(Long.toString(Long.MAX_VALUE)))
            throw conflict("当前成功参加记录已变化，请重新查询");
        validate(activity,now());
        if(create) {
            if(target.pending!=null)throw new ApiFailure(409,"EXIT_REQUEST_PENDING","已有待审核退出申请，请先查看或撤回",Map.of());
            if(!target.version.equals(version)||!"APPROVAL_REQUIRED".equals(activity.policy))
                throw conflict("报名版本或退出策略已变化，请刷新后选择实际操作");
        } else {
            Map<String,Object> request=target.request;
            if(!"PENDING".equals(request.get("state"))||!rawTarget.equals(target.pending)||!version.equals(request.get("version"))||version.equals(Long.toString(Long.MAX_VALUE)))
                throw conflict("退出申请状态、指针或版本已变化，请重新查询");
        }
        Instant at=now();validate(activity,at);
        String requestId;Map<String,Object> resultRequest;
        if(create) {
            jdbc.update("INSERT INTO exit_requests(activity_id,attempt_id,state,reason,submitted_at) VALUES (?,?,'PENDING',?,?)",
                id,target.id,reason,LocalDateTime.ofInstant(at,ZoneOffset.UTC));
            requestId=jdbc.queryForObject("SELECT LAST_INSERT_ID()",String.class);
            if(jdbc.update("UPDATE registration_attempts SET pending_exit_request_id=?,version=version+1 WHERE attempt_id=? AND state='CONFIRMED' AND version=? AND pending_exit_request_id IS NULL",
                requestId,target.id,target.version)!=1)throw conflict("参加记录已变化");
            resultRequest=ExitRequestReader.dto(requestId,target.id,"PENDING",reason,"1",at,null);
        } else {
            requestId=rawTarget;
            if(jdbc.update("UPDATE exit_requests SET state='WITHDRAWN',version=version+1,resolved_at=? WHERE exit_request_id=? AND state='PENDING' AND version=?",
                LocalDateTime.ofInstant(at,ZoneOffset.UTC),requestId,version)!=1)throw conflict("退出申请已变化");
            if(jdbc.update("UPDATE registration_attempts SET pending_exit_request_id=NULL,version=version+1 WHERE attempt_id=? AND state='CONFIRMED' AND version=? AND pending_exit_request_id=?",
                target.id,target.version,requestId)!=1)throw conflict("当前待审指针已变化");
            resultRequest=ExitRequestReader.dto(requestId,target.id,"WITHDRAWN",(String)target.request.get("reason"),next(version),Instant.parse((String)target.request.get("submittedAt")),at);
        }
        Map<String,Object> attempt=EnrollmentService.attempt(target.id,id,"CONFIRMED",target.submitted.toString(),target.seq,next(target.version),true);
        attempt.put("pendingExitRequestId",create?requestId:null);
        attempt.put("participationReviewedAt",text(target.reviewed));attempt.put("participationReviewReason",target.reviewReason);
        attempt.put("withdrawnAt",text(target.withdrawn));attempt.put("exitedAt",text(target.exited));
        Map<String,Object> data=new LinkedHashMap<>();
        data.put("activityId",id);data.put("attempt",attempt);data.put("exitRequest",resultRequest);data.put("hasParticipation",true);
        receipts.insert(actor,key,digest,id,create?201:200,data);
        validate(activity,now());
        return new DraftService.Result(create?201:200,data,false);
    }
    private Activity activity(String id,boolean lock) {
        return jdbc.query("SELECT status,exit_policy,starts_at,published_at FROM activities WHERE activity_id=?"+(lock?" FOR UPDATE":""),(r,n)->{
            if("DRAFT".equals(r.getString("status"))||r.getObject("published_at")==null)throw ExitRequestReader.missing();
            return new Activity(r.getString("status"),r.getString("exit_policy"),ExitRequestReader.time(r,"starts_at"));
        },id).stream().findFirst().orElseThrow(ExitRequestReader::missing);
    }
    private Target target(String actor,String id,String rawTarget,boolean create) {
        String sql=create?"SELECT r.*,s.current_attempt_id FROM registration_attempts r JOIN participation_slots s ON s.slot_id=r.slot_id AND s.activity_id=r.activity_id WHERE r.activity_id=? AND r.attempt_id=? AND s.user_id=?"
            :"SELECT r.*,s.current_attempt_id,"+ExitRequestReader.columns("e","target")+" FROM exit_requests e JOIN registration_attempts r ON r.attempt_id=e.attempt_id AND r.activity_id=e.activity_id JOIN participation_slots s ON s.slot_id=r.slot_id AND s.activity_id=r.activity_id WHERE r.activity_id=? AND e.exit_request_id=? AND s.user_id=?";
        return jdbc.query(sql,(r,n)->new Target(r.getString("attempt_id"),r.getString("slot_id"),r.getString("current_attempt_id"),r.getString("state"),r.getString("version"),r.getString("pending_exit_request_id"),
            ExitRequestReader.time(r,"submitted_at"),r.getString("application_seq"),ExitRequestReader.time(r,"participation_reviewed_at"),r.getString("participation_review_reason"),
            ExitRequestReader.time(r,"withdrawn_at"),ExitRequestReader.time(r,"exited_at"),create?null:ExitRequestReader.read(r,"target")),id,rawTarget,actor).stream().findFirst().orElseThrow(ExitRequestReader::missing);
    }
    private static String reason(Object raw) {
        if(!(raw instanceof String text))throw invalid("reason","退出理由必填，须为文本");
        String value=DraftFields.trim(text);int count=value.codePointCount(0,value.length());
        if(count<1||count>500||value.codePoints().anyMatch(c->c>=0xD800&&c<=0xDFFF))throw invalid("reason","退出理由去首尾空白后须为1–500个有效字符");
        return value;
    }
    private static void validate(Activity a,Instant now) {
        if(!"PUBLISHED".equals(a.status))throw conflict("活动状态已变化");
        validateTime(now,a.starts);
    }
    public static void validateTime(Instant now,Instant starts) {
        if(!now.isBefore(starts))throw new ApiFailure(409,"EXIT_CLOSED","活动已开始，退出申请处理已截止",Map.of());
    }
    private DraftService.Result replay(CommandReceipts.Receipt r,String digest) {
        if(!r.digest().equals(digest))throw new ApiFailure(409,"IDEMPOTENCY_CONFLICT","同一请求编号已用于不同操作",Map.of());
        return new DraftService.Result(r.status(),r.data(),true);
    }
    private Instant now(){return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));}
    private static String next(String value){return Long.toString(Long.parseLong(value)+1);}
    private static String text(Instant value){return value==null?null:value.toString();}
    private static ApiFailure invalid(String field,String message){return DraftFields.invalid(Map.of(field,message));}
    private static ApiFailure conflict(String message){return new ApiFailure(409,"STATE_CONFLICT",message,Map.of());}
}
