package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.activity.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.context.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties="spring.datasource.hikari.connection-init-sql=SET SESSION innodb_lock_wait_timeout=2")
@Import(ParticipationHistoryIntegrationTests.Fixture.class)
class ParticipationHistoryIntegrationTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @DynamicPropertySource static void database(DynamicPropertyRegistry p){RegistrationIntegrationTests.database(p);}

    @Test void realReapplicationsAfterRejectionWithdrawalFreeAndApprovedExitUseNewAttemptAndSameSlot() throws Exception {
        Browser owner=account(),a=account();
        for(String kind:List.of("REJECTED","WITHDRAWN","FREE_DIRECT","FREE_REVIEW","EXIT_DIRECT","EXIT_REVIEW")){
            String mode=kind.endsWith("DIRECT")?"FIRST_COME_FIRST_SERVED":"APPROVAL_REQUIRED",policy=kind.startsWith("EXIT")?"APPROVAL_REQUIRED":"FREE";
            String id=activity(owner,mode,policy,kind),old=ended(owner,a,id,mode,kind);
            JsonNode previous=history(a,id).get("items").get(0);var oldRow=jdbc.queryForMap("SELECT * FROM registration_attempts WHERE attempt_id=?",old);
            var response=reapply(a,id,mode,old,key());assertEquals(201,response.statusCode(),response.body());JsonNode fresh=data(response).get("attempt");
            assertNotEquals(old,fresh.get("attemptId").asText());assertEquals("1",fresh.get("version").asText());assertEquals("2",fresh.get("applicationSeq").asText());
            assertTrue(Instant.parse(fresh.get("submittedAt").asText()).isAfter(Instant.parse(previous.get("attempt").get("submittedAt").asText())));
            assertEquals(mode.equals("FIRST_COME_FIRST_SERVED")?"CONFIRMED":"PENDING",fresh.get("state").asText());
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM participation_slots WHERE activity_id=? AND user_id=?",Integer.class,id,a.actor));
            assertEquals(oldRow,jdbc.queryForMap("SELECT * FROM registration_attempts WHERE attempt_id=?",old));assertEquals(fresh,mine(a,id).get("currentAttempt"));
            var h=history(a,id);assertEquals(fresh.get("attemptId"),h.get("currentAttemptId"));assertEquals(2,h.get("items").size());assertEquals(previous,h.get("items").get(1));
            assertEquals(0,h.get("items").get(0).get("exitRequests").size());assertEquals(kind.startsWith("EXIT")?1:0,h.get("items").get(1).get("exitRequests").size());
            var managed=data(owner.get(base(id)+"/participation-management"));assertEquals(2,managed.get("applications").size());assertEquals(mode.equals("FIRST_COME_FIRST_SERVED")?1:0,managed.get("roster").size());
        }
    }
    @Test void stalePreviousIdAndOldFirstCommandsCannotCreateAThirdRoundButOriginalReceiptsReplay() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"APPROVAL_REQUIRED","FREE","过时前次"),firstKey=key();
        var original=a.send("POST",base(id)+"/registrations",firstKey,"{\"expectedEnrollmentMode\":\"APPROVAL_REQUIRED\"}");String old=data(original).get("attempt").get("attemptId").asText();
        assertEquals(200,withdrawParticipation(a,id,old,key(),"1").statusCode());String rk=key();var second=reapply(a,id,"APPROVAL_REQUIRED",old,rk);String next=data(second).get("attempt").get("attemptId").asText();
        assertEquals(200,withdrawParticipation(a,id,next,key(),"1").statusCode());
        error(reapply(a,id,"APPROVAL_REQUIRED",old,key()),409,"STATE_CONFLICT");
        error(a.join(id,"APPROVAL_REQUIRED"),409,"STATE_CONFLICT");
        assertEquals(data(original),data(a.send("POST",base(id)+"/registrations",firstKey,"{\"expectedEnrollmentMode\":\"APPROVAL_REQUIRED\"}")));
        assertEquals(data(second),data(reapply(a,id,"APPROVAL_REQUIRED",old,rk)));
        error(reapply(a,id,"APPROVAL_REQUIRED",next,rk),409,"IDEMPOTENCY_CONFLICT");assertEquals(2,attemptCount(id));
        String third=data(reapply(a,id,"APPROVAL_REQUIRED",next,key())).get("attempt").get("attemptId").asText();assertNotEquals(next,third);
        error(reapply(a,id,"APPROVAL_REQUIRED",old,key()),409,"ALREADY_PARTICIPATING");
    }
    @Test void currentPendingConfirmedAndExitRequestTerminalStatesCannotReapply() throws Exception {
        Browser owner=account(),a=account();String review=activity(owner,"APPROVAL_REQUIRED","FREE","待审"),p=data(a.join(review,"APPROVAL_REQUIRED")).get("attempt").get("attemptId").asText();
        error(reapply(a,review,"APPROVAL_REQUIRED",p,key()),409,"ALREADY_PARTICIPATING");
        String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","仍参加"),old=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED");
        error(reapply(a,id,"FIRST_COME_FIRST_SERVED",old,key()),409,"ALREADY_PARTICIPATING");
        String q=data(submit(a,id,old,key(),"1","PRIVATE-HISTORY")).get("exitRequest").get("exitRequestId").asText();
        error(reapply(a,id,"FIRST_COME_FIRST_SERVED",old,key()),409,"ALREADY_PARTICIPATING");
        assertEquals(200,reviewExit(owner,id,q,key(),false).statusCode());error(reapply(a,id,"FIRST_COME_FIRST_SERVED",old,key()),409,"ALREADY_PARTICIPATING");
        String again=data(submit(a,id,old,key(),"3","another")).get("exitRequest").get("exitRequestId").asText();assertEquals(200,withdraw(a,id,again,key(),"1").statusCode());
        error(reapply(a,id,"FIRST_COME_FIRST_SERVED",old,key()),409,"ALREADY_PARTICIPATING");assertEquals(1,attemptCount(id));assertEquals(1,pub(a,id).get("confirmedCount").asInt());
    }
    @Test void historyAndActivityGroupsUseStableNumericOrderAndExplicitCurrentPointer() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"APPROVAL_REQUIRED","FREE","十轮排序"),prior=null,current=null;
        for(int i=1;i<=10;i++){current=data(i==1?a.join(id,"APPROVAL_REQUIRED"):reapply(a,id,"APPROVAL_REQUIRED",prior,key())).get("attempt").get("attemptId").asText();if(i<10){assertEquals(200,withdrawParticipation(a,id,current,key(),"1").statusCode());prior=current;}}
        String other=activity(owner,"APPROVAL_REQUIRED","FREE","另一活动");assertEquals(201,a.join(other,"APPROVAL_REQUIRED").statusCode());
        jdbc.update("UPDATE registration_attempts SET submitted_at='2026-12-01 00:00:00' WHERE activity_id IN (?,?)",id,other);
        var h=history(a,id);assertEquals(current,h.get("currentAttemptId").asText());for(int i=0;i<10;i++)assertEquals(Integer.toString(10-i),h.get("items").get(i).get("attempt").get("applicationSeq").asText());
        var list=data(a.get("/api/my/participations")).get("items");assertEquals(other,list.get(0).get("activity").get("activityId").asText());assertEquals(id,list.get(1).get("activity").get("activityId").asText());
        jdbc.update("UPDATE registration_attempts SET submitted_at='2026-12-02 00:00:00' WHERE activity_id=? AND application_seq=9",id);
        h=history(a,id);assertEquals("9",h.get("items").get(0).get("attempt").get("applicationSeq").asText());assertFalse(h.get("items").get(0).get("isCurrent").asBoolean());assertEquals(current,h.get("currentAttemptId").asText());
        var grouped=data(a.get("/api/my/participations")).get("items").get(0);assertEquals(id,grouped.get("activity").get("activityId").asText());assertEquals(current,grouped.get("myParticipation").get("currentAttempt").get("attemptId").asText());
    }
    @Test void emptyPrivateReadsAndReasonsAreSessionOnlyReadonlyAndRemainAvailableAfterStart() throws Exception {
        Browser owner=account(),a=account(),other=account(),anon=new Browser();assertEquals(0,data(a.get("/api/my/participations")).get("items").size());
        String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","私人历史"),p=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED");
        String q=data(submit(a,id,p,key(),"1","<img src=x> PRIVATE-HISTORY")).get("exitRequest").get("exitRequestId").asText();
        assertEquals(200,withdraw(a,id,q,key(),"1").statusCode());String q2=data(submit(a,id,p,key(),"3","second")).get("exitRequest").get("exitRequestId").asText();assertEquals(200,reviewExit(owner,id,q2,key(),true).statusCode());
        String fresh=data(reapply(a,id,"FIRST_COME_FIRST_SERVED",p,key())).get("attempt").get("attemptId").asText();
        jdbc.update("UPDATE exit_requests SET submitted_at='2026-12-01 00:00:00' WHERE attempt_id=?",p);
        long receipts=jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts",Long.class);startIn(id,-1);
        var r=a.get(base(id)+"/my-participation/history");assertEquals("no-store",r.headers().firstValue("Cache-Control").orElseThrow());var h=data(r);
        assertEquals(fresh,h.get("currentAttemptId").asText());assertEquals(q2,h.get("items").get(1).get("exitRequests").get(0).get("exitRequestId").asText());
        assertEquals(2,h.get("items").get(1).get("exitRequests").size());assertEquals(0,h.get("items").get(0).get("exitRequests").size());
        assertEquals(0,history(other,id).get("items").size());assertEquals(0,history(owner,id).get("items").size());assertEquals(0,data(owner.get("/api/my/participations")).get("items").size());
        error(anon.get("/api/my/participations"),401,"UNAUTHENTICATED");error(anon.get(base(id)+"/my-participation/history"),401,"UNAUTHENTICATED");
        for(String path:List.of("/api/my/participations",base(id)+"/my-participation/history"))for(String query:List.of("userId="+a.actor,"actorId="+a.actor,"page=1","search=x"))error(other.get(path+"?"+query),400,"VALIDATION_ERROR");
        error(a.get(base("999999999999")+"/my-participation/history"),404,"NOT_FOUND");
        String draft=data(owner.send("POST","/api/activities/drafts",key(),"{}")).get("activityId").asText();error(owner.get(base(draft)+"/my-participation/history"),404,"NOT_FOUND");
        assertFalse(pub(other,id).toString().contains("PRIVATE-HISTORY"));assertFalse(data(owner.get(base(id)+"/participation-management")).toString().contains("PRIVATE-HISTORY"));
        assertEquals(receipts+1,jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts",Long.class)); // only the later draft creation writes
    }
    @Test void concurrentReapplicationsShareOneNewAttemptForSameOrDifferentKeys() throws Exception {
        Browser owner=account(),a=account();List<Map<String,Object>> rounds=new ArrayList<>();
        for(boolean same:List.of(true,false))for(int round=1;round<=3;round++){
            String id=activity(owner,"APPROVAL_REQUIRED","FREE","并发重报"),old=ended(owner,a,id,"APPROVAL_REQUIRED","WITHDRAWN"),k=key(),k2=same?k:key();
            var r=parallel(List.of(()->reapply(a,id,"APPROVAL_REQUIRED",old,k),()->reapply(a,id,"APPROVAL_REQUIRED",old,k2)));
            assertEquals(same?List.of(201,201):List.of(201,409),r.stream().map(HttpResponse::statusCode).sorted().toList());assertEquals(2,attemptCount(id));
            assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM participation_slots WHERE activity_id=?",Integer.class,id));assertEquals("2",mine(a,id).get("currentAttempt").get("applicationSeq").asText());
            rounds.add(Map.of("sameKey",same,"round",round,"httpStatuses",r.stream().map(HttpResponse::statusCode).toList()));
        }
        Path out=Path.of(System.getenv().getOrDefault("CAMPUS_PROJECT_ROOT",".."),".local/run/story-2-9/races.json");Files.createDirectories(out.getParent());Files.writeString(out,json.writeValueAsString(Map.of("scope","2 requests x 3 rounds for each key variant; not full NFR load","rounds",rounds)));
    }
    @Test void reapplicationCompetesForLastSeatAndStillObeysModeCapacityAndDeadline() throws Exception {
        Browser owner=account(),a=account(),b=account();String id=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","重报名额"),old=ended(owner,a,id,"FIRST_COME_FIRST_SERVED","FREE_DIRECT");
        var r=parallel(List.of(()->reapply(a,id,"FIRST_COME_FIRST_SERVED",old,key()),()->b.join(id,"FIRST_COME_FIRST_SERVED")));assertEquals(List.of(201,409),r.stream().map(HttpResponse::statusCode).sorted().toList());assertEquals(1,pub(a,id).get("confirmedCount").asInt());
        String review=activity(owner,"APPROVAL_REQUIRED","FREE","满额可重申请"),prior=ended(owner,a,review,"APPROVAL_REQUIRED","WITHDRAWN");confirmed(owner,b,review,"APPROVAL_REQUIRED");
        assertEquals(201,reapply(a,review,"APPROVAL_REQUIRED",prior,key()).statusCode());assertEquals("PENDING",mine(a,review).get("currentAttempt").get("state").asText());
        String closed=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","条件限制"),p=ended(owner,a,closed,"FIRST_COME_FIRST_SERVED","FREE_DIRECT");
        error(reapply(a,closed,"APPROVAL_REQUIRED",p,key()),409,"STATE_CONFLICT");confirmed(owner,b,closed,"FIRST_COME_FIRST_SERVED");error(reapply(a,closed,"FIRST_COME_FIRST_SERVED",p,key()),409,"CAPACITY_FULL");
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",closed);error(reapply(a,closed,"FIRST_COME_FIRST_SERVED",p,key()),409,"REGISTRATION_CLOSED");assertEquals(1,history(a,closed).get("items").size());
    }
    @Test void allOldParticipationCommandsAndReceiptsStayOnTheirOriginalAttempt() throws Exception {
        Browser owner=account(),a=account();String mode="APPROVAL_REQUIRED",id=activity(owner,mode,"FREE","旧参加操作"),first=key(),p=data(a.send("POST",base(id)+"/registrations",first,json.writeValueAsString(Map.of("expectedEnrollmentMode",mode)))).get("attempt").get("attemptId").asText(),rejectedKey=key();
        var rejected=owner.send("POST",base(id)+"/registrations/"+p+"/reject",rejectedKey,"{\"expectedVersion\":\"1\",\"reason\":\"old\"}");assertEquals(200,rejected.statusCode());
        String second=data(reapply(a,id,mode,p,key())).get("attempt").get("attemptId").asText();
        for(String action:List.of("approve","reject"))error(owner.send("POST",base(id)+"/registrations/"+p+"/"+action,key(),"{\"expectedVersion\":\"2\"}"),409,"STATE_CONFLICT");
        error(withdrawParticipation(a,id,p,key(),"2"),409,"STATE_CONFLICT");error(a.send("POST",base(id)+"/registrations/"+p+"/exit",key(),"{\"expectedVersion\":\"2\"}"),409,"STATE_CONFLICT");
        assertEquals(data(rejected),data(owner.send("POST",base(id)+"/registrations/"+p+"/reject",rejectedKey,"{\"expectedVersion\":\"1\",\"reason\":\"old\"}")));
        String wk=key();assertEquals(200,withdrawParticipation(a,id,second,wk,"1").statusCode());String third=data(reapply(a,id,mode,second,key())).get("attempt").get("attemptId").asText();assertEquals(200,withdrawParticipation(a,id,second,wk,"1").statusCode());assertEquals(third,mine(a,id).get("currentAttempt").get("attemptId").asText());
        String free=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","旧自由退出"),fp=confirmed(owner,a,free,"FIRST_COME_FIRST_SERVED"),ek=key();assertEquals(200,a.send("POST",base(free)+"/registrations/"+fp+"/exit",ek,"{\"expectedVersion\":\"1\"}").statusCode());
        String fresh=data(reapply(a,free,"FIRST_COME_FIRST_SERVED",fp,key())).get("attempt").get("attemptId").asText();assertEquals(200,a.send("POST",base(free)+"/registrations/"+fp+"/exit",ek,"{\"expectedVersion\":\"1\"}").statusCode());error(a.send("POST",base(free)+"/registrations/"+fp+"/exit",key(),"{\"expectedVersion\":\"2\"}"),409,"STATE_CONFLICT");assertEquals(fresh,mine(a,free).get("currentAttempt").get("attemptId").asText());
    }
    @Test void allOldExitRequestsAndParticipationApprovalCannotTouchARealNewAttempt() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"APPROVAL_REQUIRED","APPROVAL_REQUIRED","旧退出操作"),p=data(a.join(id,"APPROVAL_REQUIRED")).get("attempt").get("attemptId").asText(),ap=key();
        assertEquals(200,owner.send("POST",base(id)+"/registrations/"+p+"/approve",ap,"{\"expectedVersion\":\"1\"}").statusCode());
        String ck=key();var c=submit(a,id,p,ck,"2","old1");String q=data(c).get("exitRequest").get("exitRequestId").asText(),wk=key();assertEquals(200,withdraw(a,id,q,wk,"1").statusCode());
        String rq=data(submit(a,id,p,key(),"4","old2")).get("exitRequest").get("exitRequestId").asText(),rk=key();assertEquals(200,reviewExit(owner,id,rq,rk,false).statusCode());
        String aq=data(submit(a,id,p,key(),"6","old3")).get("exitRequest").get("exitRequestId").asText(),ak=key();assertEquals(200,reviewExit(owner,id,aq,ak,true).statusCode());
        String fresh=data(reapply(a,id,"APPROVAL_REQUIRED",p,key())).get("attempt").get("attemptId").asText();
        error(submit(a,id,p,key(),"8","bad"),409,"STATE_CONFLICT");
        for(String old:List.of(q,rq,aq)){error(withdraw(a,id,old,key(),"2"),409,"STATE_CONFLICT");for(boolean approve:List.of(true,false))error(reviewExit(owner,id,old,key(),approve),409,"STATE_CONFLICT");}
        assertEquals(data(c),data(submit(a,id,p,ck,"2","old1")));assertEquals(200,withdraw(a,id,q,wk,"1").statusCode());assertEquals(200,reviewExit(owner,id,rq,rk,false).statusCode());assertEquals(200,reviewExit(owner,id,aq,ak,true).statusCode());
        assertEquals(200,owner.send("POST",base(id)+"/registrations/"+p+"/approve",ap,"{\"expectedVersion\":\"1\"}").statusCode());error(owner.send("POST",base(id)+"/registrations/"+p+"/approve",key(),"{\"expectedVersion\":\"8\"}"),409,"STATE_CONFLICT");
        assertEquals(fresh,mine(a,id).get("currentAttempt").get("attemptId").asText());assertEquals("PENDING",mine(a,id).get("currentAttempt").get("state").asText());assertTrue(mine(a,id).get("latestExitRequest").isNull());assertEquals(0,pub(a,id).get("confirmedCount").asInt());
    }
    @Test void failuresAtNewAttemptPointerAndReceiptRollBackAndRetryWithoutSkippingSequence() throws Exception {
        Browser owner=account(),a=account();
        for(String stage:List.of("ATTEMPT","SLOT","RECEIPT")){
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","正常"),old=ended(owner,a,id,"FIRST_COME_FIRST_SERVED","FREE_DIRECT"),k=key();var before=history(a,id);
            jdbc.update("UPDATE activities SET title=? WHERE activity_id=?","HISTORY_"+stage,id);error(reapply(a,id,"FIRST_COME_FIRST_SERVED",old,k),503,"RETRYABLE_FAILURE");
            assertEquals(before,history(a,id));assertEquals(1,attemptCount(id));assertEquals(0,receipts(a,k));assertEquals(0,pub(a,id).get("confirmedCount").asInt());
            jdbc.update("UPDATE activities SET title='恢复' WHERE activity_id=?",id);var retry=reapply(a,id,"FIRST_COME_FIRST_SERVED",old,k);assertEquals(201,retry.statusCode());assertEquals("2",data(retry).get("attempt").get("applicationSeq").asText());
        }
    }
    @Test void crossActivityKeyCollisionRollsBackLosingReapplication() throws Exception {
        Browser owner=account(),a=account();String x=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","正常"),y=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","正常"),px=ended(owner,a,x,"FIRST_COME_FIRST_SERVED","FREE_DIRECT"),py=ended(owner,a,y,"FIRST_COME_FIRST_SERVED","FREE_DIRECT"),k=key();
        jdbc.update("UPDATE activities SET title='HISTORY_COLLISION' WHERE activity_id IN (?,?)",x,y);
        var r=parallel(List.of(()->reapply(a,x,"FIRST_COME_FIRST_SERVED",px,k),()->reapply(a,y,"FIRST_COME_FIRST_SERVED",py,k)));
        assertEquals(List.of(201,409),r.stream().map(HttpResponse::statusCode).sorted().toList());error(r.stream().filter(v->v.statusCode()==409).findFirst().orElseThrow(),409,"IDEMPOTENCY_CONFLICT");
        String loser=r.get(0).statusCode()==201?y:x;assertEquals(1,attemptCount(loser));assertTrue(mine(a,loser).get("currentAttempt").isNull());assertEquals(1,receipts(a,k));
    }
    @Test void lockTimeoutWaitAndSlowReceiptRecheckReapplicationDeadline() throws Exception {
        Browser owner=account(),a=account();
        for(String mode:List.of("FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED")){
            String id=activity(owner,mode,"FREE","正常"),old=ended(owner,a,id,mode,mode.equals("APPROVAL_REQUIRED")?"WITHDRAWN":"FREE_DIRECT"),k=key();var before=history(a,id);
            try(var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection()){
                c.setAutoCommit(false);try(var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){s.setString(1,id);try(var r=s.executeQuery()){assertTrue(r.next());}error(reapply(a,id,mode,old,k),503,"RETRYABLE_FAILURE");}finally{c.rollback();}
            }
            jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)+INTERVAL 1 SECOND WHERE activity_id=?",id);
            try(var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
                c.setAutoCommit(false);try(var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){s.setString(1,id);try(var r=s.executeQuery()){assertTrue(r.next());}var waiting=pool.submit(()->reapply(a,id,mode,old,k));Thread.sleep(1200);assertFalse(waiting.isDone());c.rollback();error(waiting.get(10,TimeUnit.SECONDS),409,"REGISTRATION_CLOSED");}finally{c.rollback();}
            }
            assertEquals(before,history(a,id));assertEquals(0,receipts(a,k));
            String slow=activity(owner,mode,"FREE","正常"),sp=ended(owner,a,slow,mode,mode.equals("APPROVAL_REQUIRED")?"WITHDRAWN":"FREE_DIRECT"),sk=key();
            jdbc.update("UPDATE activities SET title='HISTORY_SLOW',registration_closes_at=UTC_TIMESTAMP(6)+INTERVAL 2 SECOND WHERE activity_id=?",slow);
            error(reapply(a,slow,mode,sp,sk),409,"REGISTRATION_CLOSED");assertEquals(1,attemptCount(slow));assertEquals(0,receipts(a,sk));assertTrue(mine(a,slow).get("currentAttempt").isNull());
        }
    }
    @Test void historyPageSupportsDirectNavigationAndRefreshWithoutCatchingApi404() throws Exception {
        Browser anonymous=new Browser();
        for(int i=0;i<2;i++){var page=anonymous.get("/my/participations");assertEquals(200,page.statusCode());assertTrue(page.headers().firstValue("Content-Type").orElse("").contains("text/html"));assertTrue(page.body().contains("id=\"app\""));}
        error(anonymous.get("/api/my/participations"),401,"UNAUTHENTICATED");
        error(anonymous.get("/api/my/participations-missing"),404,"NOT_FOUND");
    }

    JsonNode history(Browser a,String id)throws Exception{return data(a.get(base(id)+"/my-participation/history"));}
    int attemptCount(String id){return jdbc.queryForObject("SELECT COUNT(*) FROM registration_attempts WHERE activity_id=?",Integer.class,id);}
    HttpResponse<String> reapply(Browser a,String id,String mode,String previous,String k)throws Exception{return a.send("POST",base(id)+"/registrations",k,json.writeValueAsString(Map.of("expectedEnrollmentMode",mode,"expectedPreviousAttemptId",previous)));}
    HttpResponse<String> withdrawParticipation(Browser a,String id,String p,String k,String version)throws Exception{return a.send("POST",base(id)+"/registrations/"+p+"/withdraw",k,json.writeValueAsString(Map.of("expectedVersion",version)));}
    HttpResponse<String> reviewExit(Browser owner,String id,String q,String k,boolean approve)throws Exception{return owner.send("POST",base(id)+"/exit-requests/"+q+(approve?"/approve":"/reject"),k,"{\"expectedVersion\":\"1\"}");}
    String ended(Browser owner,Browser a,String id,String mode,String kind)throws Exception{
        String p=data(a.join(id,mode)).get("attempt").get("attemptId").asText();
        if(kind.equals("REJECTED")){assertEquals(200,owner.send("POST",base(id)+"/registrations/"+p+"/reject",key(),"{\"expectedVersion\":\"1\",\"reason\":\"original rejection\"}").statusCode());return p;}
        if(kind.equals("WITHDRAWN")){assertEquals(200,withdrawParticipation(a,id,p,key(),"1").statusCode());return p;}
        if(mode.equals("APPROVAL_REQUIRED"))assertEquals(200,owner.send("POST",base(id)+"/registrations/"+p+"/approve",key(),"{\"expectedVersion\":\"1\"}").statusCode());
        String version=mine(a,id).get("currentAttempt").get("version").asText();
        if(kind.startsWith("FREE"))assertEquals(200,a.send("POST",base(id)+"/registrations/"+p+"/exit",key(),json.writeValueAsString(Map.of("expectedVersion",version))).statusCode());
        else {String q=data(submit(a,id,p,key(),version,"approved exit")).get("exitRequest").get("exitRequestId").asText();assertEquals(200,reviewExit(owner,id,q,key(),true).statusCode());}
        return p;
    }

    void untouched(Browser a,String id,String version,String pending) throws Exception {var own=mine(a,id);assertTrue(own.get("hasParticipation").asBoolean());assertEquals("CONFIRMED",own.get("currentAttempt").get("state").asText());assertEquals(version,own.get("currentAttempt").get("version").asText());if(pending==null)assertTrue(own.get("currentAttempt").get("pendingExitRequestId").isNull());else assertEquals(pending,own.get("currentAttempt").get("pendingExitRequestId").asText());assertEquals(1,pub(a,id).get("confirmedCount").asInt());assertEquals(0,pub(a,id).get("availableSeats").asInt());}
    void startIn(String id,int seconds){jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 3 SECOND,starts_at=TIMESTAMPADD(SECOND,?,UTC_TIMESTAMP(6)) WHERE activity_id=?",seconds,id);}
    int requestCount(String id){return jdbc.queryForObject("SELECT COUNT(*) FROM exit_requests WHERE activity_id=?",Integer.class,id);}
    int receipts(Browser a,String k){return jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE actor_id=? AND command_key=?",Integer.class,a.actor,k);}
    String base(String id){return "/api/activities/"+id;}
    String createPath(String id,String attempt){return base(id)+"/registrations/"+attempt+"/exit-requests";}
    String withdrawPath(String id,String q){return base(id)+"/exit-requests/"+q+"/withdraw";}
    String key(){return UUID.randomUUID().toString();}
    JsonNode mine(Browser a,String id)throws Exception{return data(a.get(base(id)+"/my-participation"));}
    JsonNode pub(Browser a,String id)throws Exception{return data(a.get(base(id)));}
    HttpResponse<String> submit(Browser a,String id,String attempt,String key,String version,String reason)throws Exception{return a.send("POST",createPath(id,attempt),key,json.writeValueAsString(Map.of("expectedVersion",version,"reason",reason)));}
    HttpResponse<String> withdraw(Browser a,String id,String q,String key,String version)throws Exception{return a.send("POST",withdrawPath(id,q),key,json.writeValueAsString(Map.of("expectedVersion",version)));}
    JsonNode data(HttpResponse<String> r)throws Exception{assertTrue(Set.of(200,201).contains(r.statusCode()),r.body());return json.readTree(r.body()).get("data");}
    void error(HttpResponse<String> r,int status,String code)throws Exception{assertEquals(status,r.statusCode(),r.body());assertEquals(code,json.readTree(r.body()).get("error").get("code").asText());assertFalse(r.body().contains("PRIVATE-FAULT"));}
    List<HttpResponse<String>> parallel(List<Callable<HttpResponse<String>>> jobs)throws Exception{try(var pool=Executors.newFixedThreadPool(jobs.size())){CountDownLatch start=new CountDownLatch(1);List<Future<HttpResponse<String>>> tasks=new ArrayList<>();for(var j:jobs)tasks.add(pool.submit(()->{start.await();return j.call();}));start.countDown();List<HttpResponse<String>> result=new ArrayList<>();for(var t:tasks)result.add(t.get(15,TimeUnit.SECONDS));return result;}}
    String confirmed(Browser owner,Browser a,String id,String mode)throws Exception{String attempt=data(a.join(id,mode)).get("attempt").get("attemptId").asText();if(mode.equals("APPROVAL_REQUIRED"))assertEquals(200,owner.send("POST",base(id)+"/registrations/"+attempt+"/approve",key(),"{\"expectedVersion\":\"1\"}").statusCode());return attempt;}
    String activity(Browser owner,String mode,String policy,String title)throws Exception{Instant now=jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));Map<String,Object> f=new LinkedHashMap<>();f.put("title",title);f.put("description","退出申请验证");f.put("location","校园");f.put("capacity",1);f.put("enrollmentMode",mode);f.put("exitPolicy",policy);f.put("registrationOpensAt",now.minusSeconds(60).toString());f.put("registrationClosesAt",now.plusSeconds(3600).toString());f.put("startsAt",now.plusSeconds(7200).toString());String id=data(owner.send("POST","/api/activities/drafts",key(),json.writeValueAsString(f))).get("activityId").asText();assertEquals(200,owner.send("POST",base(id)+"/publish",key(),"{\"expectedConfigVersion\":\"1\"}").statusCode());return id;}
    Browser account()throws Exception{Browser a=new Browser();a.csrf();a.username="exitreq_"+key().replace("-","").substring(0,16);a.actor=data(a.send("POST","/api/auth/register",null,json.writeValueAsString(Map.of("username",a.username,"nickname","退出申请验证同学","password","exit-request-test-password")))).get("userId").asText();assertEquals(200,a.send("POST","/api/auth/login",null,"username="+a.username+"&password=exit-request-test-password").statusCode());a.csrf();return a;}
    class Browser{String token,actor,username;HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build();void csrf()throws Exception{token=data(get("/api/auth/csrf")).get("token").asText();}HttpResponse<String> get(String p)throws Exception{return send("GET",p,null,null);}HttpResponse<String> join(String id,String mode)throws Exception{return send("POST",base(id)+"/registrations",key(),json.writeValueAsString(Map.of("expectedEnrollmentMode",mode)));}HttpResponse<String> send(String method,String p,String k,String body)throws Exception{var r=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+p)).timeout(Duration.ofSeconds(10));if(!method.equals("GET")){if(token!=null)r.header("X-CSRF-TOKEN",token);r.header("Content-Type",p.equals("/api/auth/login")?"application/x-www-form-urlencoded":"application/json");}if(k!=null)r.header("Idempotency-Key",k);return client.send(r.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());}}

    @TestConfiguration static class Fixture {
        @Bean CyclicBarrier historyCollision(){return new CyclicBarrier(2);}
        @Bean @Primary JdbcTemplate historyJdbc(DataSource source){return new JdbcTemplate(source){
            @Override public int update(PreparedStatementCreator creator,KeyHolder holder){boolean[] attempt={false};int n=super.update(c->{var statement=creator.createPreparedStatement(c);attempt[0]=statement.toString().contains("INSERT INTO registration_attempts");return statement;},holder);if(attempt[0]){String title=queryForObject("SELECT a.title FROM activities a JOIN registration_attempts r ON r.activity_id=a.activity_id WHERE r.attempt_id=?",String.class,holder.getKey());fail(title,"ATTEMPT");}return n;}
            @Override public int update(String sql,Object...args){int n=super.update(sql,args);if(sql.startsWith("UPDATE participation_slots SET current_attempt_id=?"))fail(queryForObject("SELECT a.title FROM activities a JOIN participation_slots s ON s.activity_id=a.activity_id WHERE s.slot_id=?",String.class,args[1]),"SLOT");return n;}
            void fail(String title,String stage){if(("HISTORY_"+stage).equals(title))execute("INSERT INTO nonexistent_history_failure VALUES (1)");}
        };}
        @Bean @Primary CommandReceipts historyReceipts(JdbcTemplate jdbc,ObjectMapper json,CyclicBarrier barrier){return new CommandReceipts(jdbc,json){
            @Override public void insert(String actor,String key,String digest,String target,int status,Map<String,Object> data){
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
                if(status!=201||!data.containsKey("attempt")){super.insert(actor,key,digest,target,status,data);return;}
                String title=jdbc.queryForObject("SELECT title FROM activities WHERE activity_id=?",String.class,target);
                if(title.equals("HISTORY_COLLISION"))try{barrier.await(5,TimeUnit.SECONDS);}catch(Exception e){throw new IllegalStateException(e);}
                super.insert(actor,key,digest,target,status,data);
                if(title.equals("HISTORY_RECEIPT"))jdbc.execute("INSERT INTO nonexistent_history_failure VALUES (1)");
                if(title.equals("HISTORY_SLOW")){long us=jdbc.queryForObject("SELECT TIMESTAMPDIFF(MICROSECOND,UTC_TIMESTAMP(6),registration_closes_at) FROM activities WHERE activity_id=?",Long.class,target);try{Thread.sleep(Math.max(0,us/1000)+150);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
            }
        };}
    }
}
