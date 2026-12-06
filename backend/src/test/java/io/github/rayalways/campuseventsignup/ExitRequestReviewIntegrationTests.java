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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties="spring.datasource.hikari.connection-init-sql=SET SESSION innodb_lock_wait_timeout=2")
@Import(ExitRequestReviewIntegrationTests.Fixture.class)
class ExitRequestReviewIntegrationTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @DynamicPropertySource static void database(DynamicPropertyRegistry p){RegistrationIntegrationTests.database(p);}

    @Test void approveAndRejectBothSourcesAfterRegistrationCutoffPreserveAuditAndPrivateResults() throws Exception {
        Browser owner=account(),a=account(),other=account();
        for(String mode:List.of("FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED"))for(boolean approve:List.of(true,false)){
            String id=activity(owner,mode,"APPROVAL_REQUIRED","退出审核"),attempt=confirmed(owner,a,id,mode);
            JsonNode before=mine(a,id).get("currentAttempt");String reason="<script>PRIVATE-REVIEW</script>";
            String q=pending(a,id,attempt),original=mine(a,id).get("currentExitRequest").get("submittedAt").asText();
            jdbc.update("UPDATE exit_requests SET reason=? WHERE exit_request_id=?",reason,q);
            jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,exit_policy='FREE' WHERE activity_id=?",id);
            var response=review(owner,id,q,key(),"1",approve);assertEquals(200,response.statusCode(),response.body());
            assertEquals("no-store",response.headers().firstValue("Cache-Control").orElseThrow());
            JsonNode own=mine(a,id),req=own.get("latestExitRequest"),parent=own.get(approve?"latestAttempt":"currentAttempt");
            assertEquals(approve?"APPROVED":"REJECTED",req.get("state").asText());assertEquals("2",req.get("version").asText());
            assertEquals(reason,req.get("reason").asText());assertEquals(original,req.get("submittedAt").asText());
            assertEquals(req.get("resolvedAt"),req.get("reviewedAt"));Instant.parse(req.get("reviewedAt").asText());
            assertEquals(owner.actor,jdbc.queryForObject("SELECT reviewer_id FROM exit_requests WHERE exit_request_id=?",String.class,q));
            assertEquals(data(response).get("attempt"),parent);assertEquals(data(response).get("exitRequest"),req);
            assertEquals(before.get("version").asLong()+2,parent.get("version").asLong());assertTrue(parent.get("pendingExitRequestId").isNull());assertTrue(own.get("currentExitRequest").isNull());
            assertEquals(!approve,own.get("hasParticipation").asBoolean());assertEquals(approve?"EXITED":"CONFIRMED",parent.get("state").asText());
            for(String field:List.of("submittedAt","applicationSeq","participationReviewedAt","participationReviewReason"))assertEquals(before.get(field),parent.get(field));
            if(approve){assertTrue(own.get("currentAttempt").isNull());assertEquals(req.get("reviewedAt"),parent.get("exitedAt"));}
            else assertTrue(parent.get("exitedAt").isNull());
            var management=data(owner.get(base(id)+"/participation-management"));assertEquals(approve?0:1,management.get("roster").size());
            assertEquals(approve?0:1,pub(a,id).get("confirmedCount").asInt());assertEquals(approve?1:0,pub(a,id).get("availableSeats").asInt());
            assertFalse(management.toString().contains(reason));assertFalse(pub(other,id).toString().contains(reason));assertTrue(mine(other,id).get("latestExitRequest").isNull());
            assertEquals(req.get("reviewedAt"),data(owner.get(base(id)+"/exit-requests")).get("items").get(0).get("reviewedAt"));
            assertEquals(1,requestCount(id));
        }
    }
    @Test void onlyOwnerWithSessionCsrfAndCorrectResourceMayReviewIncludingSelf() throws Exception {
        Browser owner=account(),a=account(),other=account(),anon=new Browser();String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","权限"),p=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),q=pending(a,id,p);
        anon.csrf();error(review(anon,id,q,key(),"1",true),401,"UNAUTHENTICATED");
        a.token=null;assertEquals(403,review(a,id,q,key(),"1",true).statusCode());a.token="forged";assertEquals(403,review(a,id,q,key(),"1",true).statusCode());a.csrf();
        error(review(a,id,q,key(),"1",true),403,"FORBIDDEN");error(review(other,id,"999999999999",key(),"1",true),403,"FORBIDDEN");
        error(review(owner,id,"999999999999",key(),"1",true),404,"NOT_FOUND");
        String otherId=activity(other,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","另一场"),otherQ=pending(a,otherId,confirmed(other,a,otherId,"FIRST_COME_FIRST_SERVED"));
        error(review(owner,id,otherQ,key(),"1",true),404,"NOT_FOUND");error(review(owner,"999999999999",q,key(),"1",true),404,"NOT_FOUND");
        String draft=data(owner.send("POST","/api/activities/drafts",key(),"{}")).get("activityId").asText();
        error(review(owner,draft,q,key(),"1",true),409,"ACTIVITY_NOT_PUBLISHED");error(review(other,draft,q,key(),"1",true),404,"NOT_FOUND");
        String self=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","自己参加"),sp=confirmed(owner,owner,self,"FIRST_COME_FIRST_SERVED"),sq=pending(owner,self,sp);
        assertEquals("PENDING",mine(owner,self).get("currentExitRequest").get("state").asText());assertEquals(200,review(owner,self,sq,key(),"1",true).statusCode());
    }
    @Test void strictRequestVersionAndNoWritableReviewerReasonOrTime() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","字段"),p=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),q=pending(a,id,p);
        for(Object v:List.of(1,"0","01","-1","9223372036854775808"))error(owner.send("POST",reviewPath(id,q,true),key(),json.writeValueAsString(Map.of("expectedVersion",v))),400,"VALIDATION_ERROR");
        for(String f:List.of("reason","reviewerId","reviewedAt","state","attemptId"))error(owner.send("POST",reviewPath(id,q,true),key(),json.writeValueAsString(Map.of("expectedVersion","1",f,"fake"))),400,"VALIDATION_ERROR");
        error(owner.send("POST",reviewPath(id,q,true)+"?x=1",key(),"{\"expectedVersion\":\"1\"}"),400,"VALIDATION_ERROR");
        error(review(owner,id,q,null,"1",true),400,"VALIDATION_ERROR");error(review(owner,id,q,key(),"2",true),409,"STATE_CONFLICT");
        untouched(a,id,"2",q);assertTrue(mine(a,id).get("currentExitRequest").get("reviewedAt").isNull());
    }
    @Test void rejectReapplyAndOldReceiptsCannotTouchTheNewRequestEvenAfterStart() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","重提"),p=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),q=pending(a,id,p),k=key();
        var rejected=review(owner,id,q,k,"1",false);assertEquals(200,rejected.statusCode());
        String next=data(submit(a,id,p,key(),"3","新的理由")).get("exitRequest").get("exitRequestId").asText();assertNotEquals(q,next);
        assertEquals(data(rejected),data(review(owner,id,q,k,"1",false)));error(review(owner,id,q,key(),"2",true),409,"STATE_CONFLICT");error(withdraw(a,id,q,key(),"2"),409,"STATE_CONFLICT");
        assertEquals(next,mine(a,id).get("currentExitRequest").get("exitRequestId").asText());assertEquals("4",mine(a,id).get("currentAttempt").get("version").asText());
        error(review(owner,id,q,k,"1",true),409,"IDEMPOTENCY_CONFLICT");
        String ak=key();var approved=review(owner,id,next,ak,"1",true);assertEquals(200,approved.statusCode());startIn(id,-1);
        assertEquals(data(approved),data(review(owner,id,next,ak,"1",true)));assertEquals("true",review(owner,id,next,ak,"1",true).headers().firstValue("Idempotency-Replayed").orElseThrow());
        assertEquals(data(rejected),data(review(owner,id,q,k,"1",false)));
        error(submit(a,id,p,key(),"5","bad"),409,"STATE_CONFLICT");assertEquals(0,pub(a,id).get("confirmedCount").asInt());assertEquals(2,requestCount(id));
    }
    @Test void withdrawalCompetesWithEitherReviewInThreeRealDatabaseRounds() throws Exception {
        Browser owner=account(),a=account();List<Map<String,Object>> rounds=new ArrayList<>();
        for(boolean approve:List.of(true,false))for(int round=1;round<=3;round++){
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","撤回竞争"),p=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),q=pending(a,id,p);
            var r=parallel(List.of(()->withdraw(a,id,q,key(),"1"),()->review(owner,id,q,key(),"1",approve)));
            assertEquals(List.of(200,409),r.stream().map(HttpResponse::statusCode).sorted().toList());
            boolean exited="APPROVED".equals(mine(a,id).get("latestExitRequest").get("state").asText());
            assertEquals(exited?0:1,pub(a,id).get("confirmedCount").asInt());assertEquals(exited?"EXITED":"CONFIRMED",mine(a,id).get(exited?"latestAttempt":"currentAttempt").get("state").asText());
            assertEquals("3",mine(a,id).get(exited?"latestAttempt":"currentAttempt").get("version").asText());assertTrue(mine(a,id).get("currentExitRequest").isNull());
            rounds.add(Map.of("approve",approve,"round",round,"httpStatuses",r.stream().map(HttpResponse::statusCode).toList(),"exited",exited));
        }
        Path out=Path.of(System.getenv().getOrDefault("CAMPUS_PROJECT_ROOT",".."),".local/run/story-2-8/races.json");Files.createDirectories(out.getParent());Files.writeString(out,json.writeValueAsString(Map.of("scope","2 concurrent requests x 3 rounds per action; not full NFR budget","rounds",rounds)));
    }
    @Test void duplicateAndOpposingReviewsCommitExactlyOneOutcome() throws Exception {
        Browser owner=account(),a=account();
        for(String variant:List.of("same","different","opposing")){
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","审核竞争"),p=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),q=pending(a,id,p),k=key(),k2=variant.equals("same")?k:key();
            var r=parallel(List.of(()->review(owner,id,q,k,"1",true),()->review(owner,id,q,k2,"1",!variant.equals("opposing"))));
            assertEquals(variant.equals("same")?List.of(200,200):List.of(200,409),r.stream().map(HttpResponse::statusCode).sorted().toList());
            JsonNode own=mine(a,id);assertTrue(own.get("currentExitRequest").isNull());assertEquals("2",own.get("latestExitRequest").get("version").asText());
            assertEquals("3",own.get(own.get("hasParticipation").asBoolean()?"currentAttempt":"latestAttempt").get("version").asText());
        }
    }
    @Test void approvalReleasesOneSeatForNewFirstComeWhilePendingApplicationsStayPending() throws Exception {
        Browser owner=account(),a=account(),b=account();
        for(String mode:List.of("FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED")){
            String id=activity(owner,mode,"APPROVAL_REQUIRED","名额竞争"),p=confirmed(owner,a,id,mode),q=pending(a,id,p);
            if(mode.equals("FIRST_COME_FIRST_SERVED")){
                var r=parallel(List.of(()->review(owner,id,q,key(),"1",true),()->b.join(id,mode)));assertEquals(200,r.get(0).statusCode());
                if(r.get(1).statusCode()==409)assertEquals(201,b.join(id,mode).statusCode());else assertEquals(201,r.get(1).statusCode());
                assertEquals(1,pub(a,id).get("confirmedCount").asInt());
            }else{
                String bp=data(b.join(id,mode)).get("attempt").get("attemptId").asText();assertEquals(200,review(owner,id,q,key(),"1",true).statusCode());
                assertEquals("PENDING",mine(b,id).get("currentAttempt").get("state").asText());assertEquals(0,pub(a,id).get("confirmedCount").asInt());
                assertEquals(200,owner.send("POST",base(id)+"/registrations/"+bp+"/approve",key(),"{\"expectedVersion\":\"1\"}").statusCode());
            }
        }
        String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","截止不重开"),p=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),q=pending(a,id,p);
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",id);
        assertEquals(200,review(owner,id,q,key(),"1",true).statusCode());assertEquals(409,b.join(id,"FIRST_COME_FIRST_SERVED").statusCode());assertEquals(0,pub(a,id).get("confirmedCount").asInt());
    }
    @Test void oldAttemptFixtureCannotReviewOrClearNewParticipation() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","旧报名夹具"),old=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),q=pending(a,id,old);
        String slot=jdbc.queryForObject("SELECT slot_id FROM registration_attempts WHERE attempt_id=?",String.class,old);
        jdbc.update("UPDATE registration_attempts SET state='EXITED',exited_at=UTC_TIMESTAMP(6),pending_exit_request_id=NULL WHERE attempt_id=?",old);
        jdbc.update("INSERT INTO registration_attempts(activity_id,slot_id,state,submitted_at,application_seq) VALUES (?,?,'CONFIRMED',UTC_TIMESTAMP(6),2)",id,slot);
        String fresh=jdbc.queryForObject("SELECT attempt_id FROM registration_attempts WHERE slot_id=? AND application_seq=2",String.class,slot);jdbc.update("UPDATE participation_slots SET current_attempt_id=? WHERE slot_id=?",fresh,slot);
        String newer=pending(a,id,fresh);error(review(owner,id,q,key(),"1",true),409,"STATE_CONFLICT");error(review(owner,id,q,key(),"1",false),409,"STATE_CONFLICT");
        assertEquals(fresh,mine(a,id).get("currentAttempt").get("attemptId").asText());assertEquals(newer,mine(a,id).get("currentExitRequest").get("exitRequestId").asText());assertEquals(1,pub(a,id).get("confirmedCount").asInt());
    }
    @Test void failuresAfterEveryWriteRollBackBothReviewOutcomes() throws Exception {
        Browser owner=account(),a=account();
        for(boolean approve:List.of(true,false))for(String stage:approve?List.of("REQUEST","PARENT","SLOT","RECEIPT"):List.of("REQUEST","PARENT","RECEIPT")){
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","恢复"),p=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),q=pending(a,id,p),k=key();
            var before=snapshot(p,q);jdbc.update("UPDATE activities SET title=? WHERE activity_id=?","ER_REVIEW_"+stage,id);
            error(review(owner,id,q,k,"1",approve),503,"RETRYABLE_FAILURE");assertEquals(before,snapshot(p,q));untouched(a,id,"2",q);assertEquals(0,receipts(owner,k));
            jdbc.update("UPDATE activities SET title='恢复' WHERE activity_id=?",id);assertEquals(200,review(owner,id,q,k,"1",approve).statusCode());
        }
    }
    @Test void lockTimeoutAndTimeBoundaryUseDatabaseTimeAndRollbackSlowFinalReceipts() throws Exception {
        Instant at=Instant.parse("2026-12-06T00:00:00Z");assertDoesNotThrow(()->ExitRequestReviewService.validateTime(at.minusNanos(1),at));
        var exact=assertThrows(io.github.rayalways.campuseventsignup.web.ApiFailure.class,()->ExitRequestReviewService.validateTime(at,at));assertNotNull(exact);
        Browser owner=account(),a=account();
        for(boolean approve:List.of(true,false)){
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","时间"),p=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),q=pending(a,id,p),k=key();
            try(var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection()){
                c.setAutoCommit(false);try(var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){
                    s.setString(1,id);try(var r=s.executeQuery()){assertTrue(r.next());}error(review(owner,id,q,k,"1",approve),503,"RETRYABLE_FAILURE");
                }finally{c.rollback();}
            }
            assertEquals(0,receipts(owner,k));startIn(id,1);
            try(var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
                c.setAutoCommit(false);try(var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){
                    s.setString(1,id);try(var r=s.executeQuery()){assertTrue(r.next());}var waiting=pool.submit(()->review(owner,id,q,k,"1",approve));Thread.sleep(1200);assertFalse(waiting.isDone());c.rollback();error(waiting.get(10,TimeUnit.SECONDS),409,"EXIT_REVIEW_CLOSED");
                }finally{c.rollback();}
            }
            untouched(a,id,"2",q);assertEquals(0,receipts(owner,k));assertTrue(data(owner.get(base(id)+"/exit-requests")).get("processingClosed").asBoolean());
            String slow=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","恢复"),sp=confirmed(owner,a,slow,"FIRST_COME_FIRST_SERVED"),sq=pending(a,slow,sp),sk=key();
            jdbc.update("UPDATE activities SET title='ER_REVIEW_SLOW' WHERE activity_id=?",slow);startIn(slow,2);var before=snapshot(sp,sq);
            error(review(owner,slow,sq,sk,"1",approve),409,"EXIT_REVIEW_CLOSED");assertEquals(before,snapshot(sp,sq));assertEquals(0,receipts(owner,sk));
        }
    }
    @Test void crossActivityOwnerKeyCollisionRollsBackLosingReviewCompletely() throws Exception {
        Browser owner=account(),a=account();String x=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","恢复"),y=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","恢复");
        String px=confirmed(owner,a,x,"FIRST_COME_FIRST_SERVED"),py=confirmed(owner,a,y,"FIRST_COME_FIRST_SERVED"),qx=pending(a,x,px),qy=pending(a,y,py),k=key();
        jdbc.update("UPDATE activities SET title='ER_REVIEW_COLLISION' WHERE activity_id IN (?,?)",x,y);
        var r=parallel(List.of(()->review(owner,x,qx,k,"1",true),()->review(owner,y,qy,k,"1",false)));
        assertEquals(List.of(200,409),r.stream().map(HttpResponse::statusCode).sorted().toList());
        error(r.stream().filter(v->v.statusCode()==409).findFirst().orElseThrow(),409,"IDEMPOTENCY_CONFLICT");
        boolean xWon=r.get(0).statusCode()==200;untouched(a,xWon?y:x,"2",xWon?qy:qx);assertEquals(1,receipts(owner,k));
        var loser=mine(a,xWon?y:x).get("currentExitRequest");assertTrue(loser.get("reviewedAt").isNull());assertEquals("1",loser.get("version").asText());
    }
    String pending(Browser a,String id,String attempt)throws Exception{return data(submit(a,id,attempt,key(),mine(a,id).get("currentAttempt").get("version").asText(),"退出理由")).get("exitRequest").get("exitRequestId").asText();}
    String reviewPath(String id,String q,boolean approve){return base(id)+"/exit-requests/"+q+(approve?"/approve":"/reject");}
    HttpResponse<String> review(Browser owner,String id,String q,String k,String version,boolean approve)throws Exception{return owner.send("POST",reviewPath(id,q,approve),k,json.writeValueAsString(Map.of("expectedVersion",version)));}
    List<Map<String,Object>> snapshot(String p,String q){return List.of(jdbc.queryForMap("SELECT * FROM exit_requests WHERE exit_request_id=?",q),jdbc.queryForMap("SELECT * FROM registration_attempts WHERE attempt_id=?",p),jdbc.queryForMap("SELECT s.* FROM participation_slots s JOIN registration_attempts r ON r.slot_id=s.slot_id WHERE r.attempt_id=?",p));}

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

    @TestConfiguration static class Fixture{
        @Bean CyclicBarrier reviewCollision(){return new CyclicBarrier(2);}
        @Bean @Primary JdbcTemplate reviewJdbc(DataSource source){return new JdbcTemplate(source){
            @Override public int update(String sql,Object...args){int n=super.update(sql,args);
                if(sql.startsWith("UPDATE exit_requests SET state=?"))fail(queryForObject("SELECT a.title FROM activities a JOIN exit_requests e ON e.activity_id=a.activity_id WHERE e.exit_request_id=?",String.class,args[4]),"REQUEST");
                if(sql.startsWith("UPDATE registration_attempts SET state='EXITED',version=version+1,pending_exit_request_id=NULL")||sql.startsWith("UPDATE registration_attempts SET version=version+1,pending_exit_request_id=NULL")){
                    Object p=sql.contains("state='EXITED'")?args[1]:args[0];fail(queryForObject("SELECT a.title FROM activities a JOIN registration_attempts r ON r.activity_id=a.activity_id WHERE r.attempt_id=?",String.class,p),"PARENT");
                }
                if(sql.startsWith("UPDATE participation_slots SET current_attempt_id=NULL"))fail(queryForObject("SELECT a.title FROM activities a JOIN participation_slots s ON s.activity_id=a.activity_id WHERE s.slot_id=?",String.class,args[0]),"SLOT");
                return n;
            }
            void fail(String title,String stage){if(("ER_REVIEW_"+stage).equals(title))execute("INSERT INTO nonexistent_exit_review_failure VALUES (1)");}
        };}
        @Bean @Primary CommandReceipts reviewReceipts(JdbcTemplate jdbc,ObjectMapper json,CyclicBarrier barrier){return new CommandReceipts(jdbc,json){
            @Override public void insert(String actor,String key,String digest,String target,int status,Map<String,Object> data){
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
                if(!(data.get("exitRequest") instanceof Map<?,?> q)||!Set.of("APPROVED","REJECTED").contains(q.get("state"))){super.insert(actor,key,digest,target,status,data);return;}
                String title=jdbc.queryForObject("SELECT title FROM activities WHERE activity_id=?",String.class,target);
                if(title.equals("ER_REVIEW_COLLISION"))try{barrier.await(5,TimeUnit.SECONDS);}catch(Exception e){throw new IllegalStateException(e);}
                super.insert(actor,key,digest,target,status,data);
                if(title.equals("ER_REVIEW_RECEIPT"))jdbc.execute("INSERT INTO nonexistent_exit_review_failure VALUES (1)");
                if(title.equals("ER_REVIEW_SLOW")){long us=jdbc.queryForObject("SELECT TIMESTAMPDIFF(MICROSECOND,UTC_TIMESTAMP(6),starts_at) FROM activities WHERE activity_id=?",Long.class,target);try{Thread.sleep(Math.max(0,us/1000)+150);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
            }
        };}
    }
}
