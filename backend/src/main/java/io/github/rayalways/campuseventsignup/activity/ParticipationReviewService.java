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
public class ParticipationReviewService {
    private final JdbcTemplate jdbc;private final CommandReceipts receipts;private final ObjectMapper json;private final TransactionTemplate tx;
    private record Activity(String status,String mode,int capacity,Instant starts){}
    private record Target(String id,String slot,String current,String state,String version,Instant submitted,String seq){}
    public ParticipationReviewService(JdbcTemplate jdbc,CommandReceipts receipts,ObjectMapper json,PlatformTransactionManager manager){this.jdbc=jdbc;this.receipts=receipts;this.json=json;tx=new TransactionTemplate(manager);tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);}
    public DraftService.Result review(String actor,String rawId,String rawAttempt,String key,Map<String,Object> input,boolean approve){
        String id=DraftFields.positiveId(rawId,"activityId"),attempt=DraftFields.positiveId(rawAttempt,"attemptId");
        if(key==null||!key.matches("[A-Za-z0-9._:-]{1,128}"))throw invalid("idempotencyKey","缺少或非法的Idempotency-Key");
        Set<String> allowed=approve?Set.of("expectedVersion"):Set.of("expectedVersion","reason");
        for(String field:input.keySet())if(!allowed.contains(field))throw invalid(field,"此字段不可写");
        String version=DraftFields.positiveId(input.get("expectedVersion"),"expectedVersion"),reason=approve?null:reason(input.get("reason"));
        Map<String,Object> intent=new TreeMap<>();intent.put("method","POST");intent.put("target",id+"/registrations/"+attempt+(approve?"/approve":"/reject"));intent.put("expectedVersion",version);if(!approve)intent.put("reason",reason);
        String digest=DraftService.digest(json.writeValueAsString(intent));
        try{return tx.execute(s->execute(actor,id,attempt,key,digest,version,reason,approve));}
        catch(DuplicateKeyException race){return tx.execute(s->{owned(actor,id,false);target(id,attempt);return receipts.find(actor,key).map(r->replay(r,digest)).orElseThrow(()->race);});}
    }
    private DraftService.Result execute(String actor,String id,String attempt,String key,String digest,String version,String reason,boolean approve){
        Activity activity=owned(actor,id,true);Target target=target(id,attempt);
        var old=receipts.find(actor,key);if(old.isPresent())return replay(old.get(),digest);
        Instant first=now();
        if(!target.id.equals(target.current)||!target.state.equals("PENDING")||!target.version.equals(version)||Long.parseLong(version)==Long.MAX_VALUE)throw conflict("申请状态或版本已变化，请刷新后处理");
        validate(activity,first);
        if(approve && jdbc.queryForObject("SELECT COUNT(*) FROM registration_attempts WHERE activity_id=? AND state='CONFIRMED'",Long.class,id)>=activity.capacity)throw new ApiFailure(409,"CAPACITY_FULL","名额已满，该申请仍待审核",Map.of());
        Instant reviewed=now();validate(activity,reviewed);String state=approve?"CONFIRMED":"REJECTED";
        int changed=jdbc.update("UPDATE registration_attempts SET state=?,version=version+1,participation_reviewed_by=?,participation_reviewed_at=?,participation_review_reason=? WHERE attempt_id=? AND version=? AND state='PENDING'",state,actor,LocalDateTime.ofInstant(reviewed,ZoneOffset.UTC),reason,attempt,version);
        if(changed!=1)throw conflict("申请状态或版本已变化，请刷新后处理");
        if(!approve)jdbc.update("UPDATE participation_slots SET current_attempt_id=NULL WHERE slot_id=? AND current_attempt_id=?",target.slot,attempt);
        Map<String,Object> resultAttempt=EnrollmentService.attempt(attempt,id,state,target.submitted.toString(),target.seq,Long.toString(Long.parseLong(version)+1),approve);
        resultAttempt.put("participationReviewedAt",reviewed.toString());resultAttempt.put("participationReviewReason",reason);
        Map<String,Object> data=new LinkedHashMap<>();data.put("activityId",id);data.put("attempt",resultAttempt);data.put("exitRequest",null);data.put("hasParticipation",approve);
        receipts.insert(actor,key,digest,id,200,data);validate(activity,now());
        return new DraftService.Result(200,data,false);
    }
    private Activity owned(String actor,String id,boolean lock){return jdbc.query("SELECT owner_id,status,enrollment_mode,capacity,starts_at FROM activities WHERE activity_id=?"+(lock?" FOR UPDATE":""),(r,n)->{
        boolean owner=actor.equals(r.getString("owner_id"));String status=r.getString("status");
        if(!owner){if("DRAFT".equals(status))throw missing();throw new ApiFailure(403,"FORBIDDEN","只有活动发起者可以审核申请",Map.of());}
        if("DRAFT".equals(status))throw new ApiFailure(409,"ACTIVITY_NOT_PUBLISHED","活动尚未发布",Map.of());
        return new Activity(status,r.getString("enrollment_mode"),r.getInt("capacity"),time(r,"starts_at"));
    },id).stream().findFirst().orElseThrow(ParticipationReviewService::missing);}
    private Target target(String id,String attempt){return jdbc.query("SELECT r.attempt_id,r.slot_id,s.current_attempt_id,r.state,r.version,r.submitted_at,r.application_seq FROM registration_attempts r JOIN participation_slots s ON s.slot_id=r.slot_id AND s.activity_id=r.activity_id WHERE r.activity_id=? AND r.attempt_id=?",
        (r,n)->new Target(r.getString("attempt_id"),r.getString("slot_id"),r.getString("current_attempt_id"),r.getString("state"),r.getString("version"),time(r,"submitted_at"),r.getString("application_seq")),id,attempt).stream().findFirst().orElseThrow(ParticipationReviewService::missing);}
    private static String reason(Object raw){
        if(raw==null)return null;if(!(raw instanceof String text))throw invalid("reason","拒绝理由须为文本");String value=DraftFields.trim(text);
        if(value.codePointCount(0,value.length())>500||value.codePoints().anyMatch(c->c>=0xD800&&c<=0xDFFF))throw invalid("reason","拒绝理由须为有效文本，至多500个字符");return value.isEmpty()?null:value;
    }
    private static void validate(Activity a,Instant now){if(!"PUBLISHED".equals(a.status)||!"APPROVAL_REQUIRED".equals(a.mode))throw conflict("活动状态或报名模式已变化，请刷新后处理");validateTime(now,a.starts);}
    public static void validateTime(Instant now,Instant starts){if(!now.isBefore(starts))throw new ApiFailure(409,"REVIEW_CLOSED","活动已开始，审核已截止",Map.of());}
    private DraftService.Result replay(CommandReceipts.Receipt r,String digest){if(!r.digest().equals(digest))throw new ApiFailure(409,"IDEMPOTENCY_CONFLICT","同一请求编号已用于不同操作",Map.of());return new DraftService.Result(r.status(),r.data(),true);}
    private Instant now(){return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));}
    private static Instant time(ResultSet r,String column)throws SQLException{LocalDateTime t=r.getObject(column,LocalDateTime.class);return t==null?null:t.toInstant(ZoneOffset.UTC);}
    private static ApiFailure invalid(String field,String message){return new ApiFailure(400,"VALIDATION_ERROR","请检查审核内容",Map.of("fields",Map.of(field,message)));}
    private static ApiFailure conflict(String message){return new ApiFailure(409,"STATE_CONFLICT",message,Map.of());}
    private static ApiFailure missing(){return new ApiFailure(404,"NOT_FOUND","未找到可审核的活动或申请",Map.of());}
}
