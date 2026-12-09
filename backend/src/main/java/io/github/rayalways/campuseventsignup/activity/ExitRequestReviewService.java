package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@Service
public class ExitRequestReviewService {
    private final JdbcTemplate jdbc;
    private final CommandReceipts receipts;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final RegistrationQueue queue;
    private record Activity(String status,String mode,int capacity,Instant starts) {}
    private record Target(String attempt,String slot,String current,String state,String version,String pending,
                          Instant submitted,String seq,Instant participationReviewed,String participationReason,
                          Instant withdrawn,Instant exited,Map<String,Object> request) {}
    public ExitRequestReviewService(JdbcTemplate jdbc,CommandReceipts receipts,ObjectMapper json,PlatformTransactionManager manager,RegistrationQueue queue) {
        this.jdbc=jdbc;this.receipts=receipts;this.json=json;this.queue=queue;tx=new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public DraftService.Result review(String actor,String rawId,String rawRequest,String key,Map<String,Object> input,boolean approve) {
        String id=DraftFields.positiveId(rawId,"activityId"),request=DraftFields.positiveId(rawRequest,"exitRequestId");
        if(key==null||!key.matches("[A-Za-z0-9._:-]{1,128}"))throw DraftFields.invalid(Map.of("idempotencyKey","缺少或非法的Idempotency-Key"));
        for(String field:input.keySet())if(!"expectedVersion".equals(field))throw DraftFields.invalid(Map.of(field,"此字段不可写"));
        String version=DraftFields.positiveId(input.get("expectedVersion"),"expectedVersion");
        String digest=DraftService.digest(json.writeValueAsString(new TreeMap<>(Map.of("method","POST","target",id+"/exit-requests/"+request+(approve?"/approve":"/reject"),"expectedVersion",version))));
        try{return tx.execute(s->execute(actor,id,request,key,digest,version,approve));}
        catch(DuplicateKeyException race){return tx.execute(s->{owned(actor,id,false);target(id,request);return receipts.find(actor,key).map(r->replay(r,digest)).orElseThrow(()->race);});}
    }
    private DraftService.Result execute(String actor,String id,String request,String key,String digest,String version,boolean approve) {
        Activity activity=owned(actor,id,true);Target target=target(id,request);
        var old=receipts.find(actor,key);if(old.isPresent())return replay(old.get(),digest);
        if(!"PENDING".equals(target.request.get("state"))||!version.equals(target.request.get("version"))||!request.equals(target.pending)
            ||!target.attempt.equals(target.current)||!"CONFIRMED".equals(target.state)
            ||version.equals(Long.toString(Long.MAX_VALUE))||target.version.equals(Long.toString(Long.MAX_VALUE)))
            throw conflict("退出申请、报名资格或版本已变化，请重新读取");
        validate(activity,now());
        Instant at=now();validate(activity,at);
        String outcome=approve?"APPROVED":"REJECTED";
        LocalDateTime time=LocalDateTime.ofInstant(at,ZoneOffset.UTC);
        if(jdbc.update("UPDATE exit_requests SET state=?,version=version+1,resolved_at=?,reviewer_id=?,reviewed_at=? WHERE exit_request_id=? AND state='PENDING' AND version=?",
            outcome,time,actor,time,request,version)!=1)throw conflict("退出申请已变化");
        int parent=approve
            ?jdbc.update("UPDATE registration_attempts SET state='EXITED',version=version+1,pending_exit_request_id=NULL,exited_at=? WHERE attempt_id=? AND state='CONFIRMED' AND version=? AND pending_exit_request_id=?",
                time,target.attempt,target.version,request)
            :jdbc.update("UPDATE registration_attempts SET version=version+1,pending_exit_request_id=NULL WHERE attempt_id=? AND state='CONFIRMED' AND version=? AND pending_exit_request_id=?",
                target.attempt,target.version,request);
        if(parent!=1)throw conflict("报名或待审指针已变化");
        if(approve&&jdbc.update("UPDATE participation_slots SET current_attempt_id=NULL WHERE slot_id=? AND current_attempt_id=?",target.slot,target.attempt)!=1)
            throw conflict("当前参加指针已变化");
        if(approve)queue.fillAfterRelease(id,activity.mode,activity.capacity,activity.starts);
        Map<String,Object> attempt=EnrollmentService.attempt(target.attempt,id,approve?"EXITED":"CONFIRMED",target.submitted.toString(),target.seq,next(target.version),!approve);
        attempt.put("participationReviewedAt",text(target.participationReviewed));attempt.put("participationReviewReason",target.participationReason);
        attempt.put("withdrawnAt",text(target.withdrawn));attempt.put("exitedAt",approve?at.toString():text(target.exited));
        Map<String,Object> result=ExitRequestReader.dto(request,target.attempt,outcome,(String)target.request.get("reason"),next(version),
            Instant.parse((String)target.request.get("submittedAt")),at);
        result.put("reviewedAt",at.toString());
        Map<String,Object> data=new LinkedHashMap<>();data.put("activityId",id);data.put("attempt",attempt);data.put("exitRequest",result);data.put("hasParticipation",!approve);
        receipts.insert(actor,key,digest,id,200,data);
        validate(activity,now());
        return new DraftService.Result(200,data,false);
    }
    private Activity owned(String actor,String id,boolean lock) {
        return jdbc.query("SELECT owner_id,status,published_at,enrollment_mode,capacity,starts_at FROM activities WHERE activity_id=?"+(lock?" FOR UPDATE":""),(r,n)->{
            boolean owner=actor.equals(r.getString("owner_id"));
            if("DRAFT".equals(r.getString("status"))){
                if(!owner)throw ExitRequestReader.missing();
                throw new ApiFailure(409,"ACTIVITY_NOT_PUBLISHED","活动尚未发布",Map.of());
            }
            if(r.getObject("published_at")==null)throw ExitRequestReader.missing();
            if(!owner)throw new ApiFailure(403,"FORBIDDEN","只有本活动发起者可以审核退出申请",Map.of());
            return new Activity(r.getString("status"),r.getString("enrollment_mode"),r.getInt("capacity"),ExitRequestReader.time(r,"starts_at"));
        },id).stream().findFirst().orElseThrow(ExitRequestReader::missing);
    }
    private Target target(String id,String request) {
        return jdbc.query("SELECT r.*,s.current_attempt_id,"+ExitRequestReader.columns("e","q")+" FROM exit_requests e JOIN registration_attempts r ON r.attempt_id=e.attempt_id AND r.activity_id=e.activity_id JOIN participation_slots s ON s.slot_id=r.slot_id AND s.activity_id=r.activity_id WHERE e.activity_id=? AND e.exit_request_id=?",
            (r,n)->new Target(r.getString("attempt_id"),r.getString("slot_id"),r.getString("current_attempt_id"),r.getString("state"),r.getString("version"),r.getString("pending_exit_request_id"),
                ExitRequestReader.time(r,"submitted_at"),r.getString("application_seq"),ExitRequestReader.time(r,"participation_reviewed_at"),r.getString("participation_review_reason"),
                ExitRequestReader.time(r,"withdrawn_at"),ExitRequestReader.time(r,"exited_at"),ExitRequestReader.read(r,"q")),id,request).stream().findFirst().orElseThrow(ExitRequestReader::missing);
    }
    private static void validate(Activity activity,Instant now){
        if(!"PUBLISHED".equals(activity.status))throw conflict("活动状态已变化");
        validateTime(now,activity.starts);
    }
    public static void validateTime(Instant now,Instant starts){
        if(!now.isBefore(starts))throw new ApiFailure(409,"EXIT_REVIEW_CLOSED","活动已开始，退出审核已截止",Map.of());
    }
    private DraftService.Result replay(CommandReceipts.Receipt r,String digest){
        if(!r.digest().equals(digest))throw new ApiFailure(409,"IDEMPOTENCY_CONFLICT","同一请求编号已用于不同操作",Map.of());
        return new DraftService.Result(r.status(),r.data(),true);
    }
    private Instant now(){return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));}
    private static String next(String value){return Long.toString(Long.parseLong(value)+1);}
    private static String text(Instant value){return value==null?null:value.toString();}
    private static ApiFailure conflict(String message){return new ApiFailure(409,"STATE_CONFLICT",message,Map.of());}
}
