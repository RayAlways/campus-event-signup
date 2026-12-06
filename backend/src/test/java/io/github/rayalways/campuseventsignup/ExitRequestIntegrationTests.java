package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.activity.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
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
@Import(ExitRequestIntegrationTests.Fixture.class)
class ExitRequestIntegrationTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired Probe probe;
    @DynamicPropertySource static void database(DynamicPropertyRegistry p){RegistrationIntegrationTests.database(p);}

    @Test void bothEnrollmentSourcesKeepTheirSeatAfterCutoffAndExposeReasonsOnlyInPrivateViews() throws Exception {
        Browser owner=account(),a=account(),other=account();
        for(String mode:List.of("FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED")){
            String id=activity(owner,mode,"APPROVAL_REQUIRED","受限申请"),attempt=confirmed(owner,a,id,mode);
            JsonNode before=mine(a,id).get("currentAttempt"),publicBefore=pub(a,id);
            jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",id);
            String secret="<script>PRIVATE-EXIT</script>";var r=submit(a,id,attempt,key(),before.get("version").asText()," \u3000"+secret+"\u3000 ");
            assertEquals(201,r.statusCode(),r.body());assertEquals("no-store",r.headers().firstValue("Cache-Control").orElseThrow());
            var own=mine(a,id);var request=own.get("currentExitRequest");
            assertEquals(secret,request.get("reason").asText());assertEquals("PENDING",request.get("state").asText());assertEquals("1",request.get("version").asText());
            assertEquals(data(r).get("attempt"),own.get("currentAttempt"));assertEquals(data(r).get("exitRequest"),request);assertEquals(request,own.get("latestExitRequest"));
            assertEquals("CONFIRMED",own.get("currentAttempt").get("state").asText());assertTrue(own.get("hasParticipation").asBoolean());
            assertEquals(before.get("version").asLong()+1,own.get("currentAttempt").get("version").asLong());
            for(String field:List.of("submittedAt","applicationSeq","participationReviewedAt","participationReviewReason"))assertEquals(before.get(field),own.get("currentAttempt").get(field));
            assertEquals(request.get("exitRequestId"),own.get("currentAttempt").get("pendingExitRequestId"));
            Instant.parse(request.get("submittedAt").asText());assertTrue(request.get("resolvedAt").isNull());
            var managed=data(owner.get(base(id)+"/participation-management"));assertEquals(1,managed.get("roster").size());assertEquals(0,managed.get("summary").get("pendingCount").asInt());
            assertFalse(managed.toString().contains(secret));assertEquals(publicBefore.get("confirmedCount"),pub(a,id).get("confirmedCount"));assertEquals(publicBefore.get("availableSeats"),pub(a,id).get("availableSeats"));
            assertFalse(pub(a,id).toString().contains(secret));assertTrue(mine(other,id).get("latestExitRequest").isNull());
            var items=data(owner.get(base(id)+"/exit-requests")).get("items");assertEquals(1,items.size());assertEquals(secret,items.get(0).get("reason").asText());assertTrue(items.get(0).get("isCurrent").asBoolean());
        }
    }
    @Test void reasonIsRequiredUnicodeCodePointsAreBoundedAndClientFieldsCannotOverrideState() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","理由校验"),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED");
        for(Object reason:List.of(""," \u00a0\u3000\t",42,Map.of("text","bad"),"😀".repeat(501))){
            String k=key();error(a.send("POST",createPath(id,attempt),k,json.writeValueAsString(Map.of("expectedVersion","1","reason",reason))),400,"VALIDATION_ERROR");assertEquals(0,receipts(a,k));untouched(a,id,"1",null);
        }
        for(String body:List.of("{}","null","[]","{\"expectedVersion\":\"1\",\"reason\":null}","{\"expectedVersion\":\"1\",\"reason\":\"\\uD800\"}","{\"expectedVersion\":1,\"reason\":\"ok\"}"))
            error(a.send("POST",createPath(id,attempt),key(),body),400,"VALIDATION_ERROR");
        for(String field:List.of("userId","actorId","state","submittedAt","exitRequestId")){
            error(a.send("POST",createPath(id,attempt),key(),json.writeValueAsString(Map.of("expectedVersion","1","reason","ok",field,"forged"))),400,"VALIDATION_ERROR");
        }
        error(a.send("POST",createPath(id,attempt)+"?userId="+owner.actor,key(),"{\"expectedVersion\":\"1\",\"reason\":\"ok\"}"),400,"VALIDATION_ERROR");
        assertEquals(0,requestCount(id));var accepted=submit(a,id,attempt,key(),"1","😀".repeat(500));assertEquals(201,accepted.statusCode(),accepted.body());
        assertEquals(500,mine(a,id).get("currentExitRequest").get("reason").asText().codePointCount(0,1000));
    }
    @Test void sessionCsrfOwnershipAndDedicatedOwnerReadingCannotBeBypassed() throws Exception {
        Browser owner=account(),a=account(),other=account(),anon=new Browser();
        String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","权限"),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED");
        anon.csrf();error(submit(anon,id,attempt,key(),"1","r"),401,"UNAUTHENTICATED");
        String token=a.token;a.token=null;error(submit(a,id,attempt,key(),"1","r"),403,"CSRF_INVALID");a.token="bad";error(submit(a,id,attempt,key(),"1","r"),403,"CSRF_INVALID");a.token=token;
        for(Browser foreign:List.of(owner,other))error(submit(foreign,id,attempt,key(),"1","r"),404,"NOT_FOUND");
        var created=data(submit(a,id,attempt,key(),"1","PRIVATE"));String q=created.get("exitRequest").get("exitRequestId").asText();
        for(Browser foreign:List.of(owner,other))error(withdraw(foreign,id,q,key(),"1"),404,"NOT_FOUND");
        error(anon.get(base(id)+"/exit-requests"),401,"UNAUTHENTICATED");error(other.get(base(id)+"/exit-requests"),403,"FORBIDDEN");
        String another=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","另活动");
        error(withdraw(a,another,q,key(),"1"),404,"NOT_FOUND");error(withdraw(a,id,"9223372036854775807",key(),"1"),404,"NOT_FOUND");
        error(owner.get(base(id)+"/exit-requests?userId="+a.actor),400,"VALIDATION_ERROR");
        error(a.send("POST",withdrawPath(id,q),key(),"{\"expectedVersion\":\"1\",\"reason\":\"edit\"}"),400,"VALIDATION_ERROR");
        String own=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","本人发起");String ownAttempt=confirmed(owner,owner,own,"FIRST_COME_FIRST_SERVED");
        assertEquals(201,submit(owner,own,ownAttempt,key(),"1","own").statusCode());
    }
    @Test void actualQualificationPolicyAndVersionGuardNewExecution() throws Exception {
        Browser owner=account(),a=account();
        String free=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","自由退出"),f=confirmed(owner,a,free,"FIRST_COME_FIRST_SERVED");
        error(submit(a,free,f,key(),"1","r"),409,"STATE_CONFLICT");
        String waiting=activity(owner,"APPROVAL_REQUIRED","APPROVAL_REQUIRED","未成功"),w=data(a.join(waiting,"APPROVAL_REQUIRED")).get("attempt").get("attemptId").asText();
        error(submit(a,waiting,w,key(),"1","r"),409,"STATE_CONFLICT");
        String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","版本"),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED");
        error(submit(a,id,attempt,key(),"2","r"),409,"STATE_CONFLICT");untouched(a,id,"1",null);
        assertEquals(201,submit(a,id,attempt,key(),"1","r").statusCode());
        error(submit(a,id,attempt,key(),"1","r"),409,"EXIT_REQUEST_PENDING");
    }
    @Test void concurrentCreateHasOnePendingRequestAndSameKeyOnlyReplays() throws Exception {
        Browser owner=account(),a=account();List<Map<String,Object>> rounds=new ArrayList<>();
        for(boolean same:List.of(false,true))for(int round=1;round<=3;round++){
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","并发申请"),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),k=key(),k2=same?k:key();
            var r=parallel(List.of(()->submit(a,id,attempt,k,"1","r"),()->submit(a,id,attempt,k2,"1","r")));
            assertEquals(same?List.of(201,201):List.of(201,409),r.stream().map(HttpResponse::statusCode).sorted().toList());
            if(!same)error(r.stream().filter(x->x.statusCode()==409).findFirst().orElseThrow(),409,"EXIT_REQUEST_PENDING");
            assertEquals(1,requestCount(id));assertEquals("2",mine(a,id).get("currentAttempt").get("version").asText());assertEquals(0,pub(a,id).get("availableSeats").asInt());
            rounds.add(Map.of("sameKey",same,"round",round,"requests",2,"statuses",r.stream().map(HttpResponse::statusCode).toList(),"pendingRequests",1));
        }
        Path out=Path.of(System.getenv("CAMPUS_LOCAL_ROOT"),"run","story-2-7","request-races.json");Files.createDirectories(out.getParent());Files.writeString(out,json.writeValueAsString(Map.of("scope","2 requests x 3 rounds for same/different keys; not full NFR budget","rounds",rounds)));
    }
    @Test void concurrentWithdrawalDoesNotReleaseTheSeatTwiceOrChangeParentTwice() throws Exception {
        Browser owner=account(),a=account();
        for(boolean same:List.of(false,true)){
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","并发撤回"),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED");
            String q=data(submit(a,id,attempt,key(),"1","r")).get("exitRequest").get("exitRequestId").asText(),k=key(),k2=same?k:key();
            var r=parallel(List.of(()->withdraw(a,id,q,k,"1"),()->withdraw(a,id,q,k2,"1")));
            assertEquals(same?List.of(200,200):List.of(200,409),r.stream().map(HttpResponse::statusCode).sorted().toList());
            untouched(a,id,"3",null);assertEquals("WITHDRAWN",mine(a,id).get("latestExitRequest").get("state").asText());
        }
    }
    @Test void withdrawalResubmissionAndHistoricalReceiptsNeverClearTheNewRequest() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","重提"),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),createKey=key(),withdrawKey=key();
        var first=submit(a,id,attempt,createKey,"1","first");String q=data(first).get("exitRequest").get("exitRequestId").asText();
        jdbc.update("UPDATE activities SET exit_policy='FREE' WHERE activity_id=?",id);assertEquals(200,withdraw(a,id,q,withdrawKey,"1").statusCode());
        jdbc.update("UPDATE activities SET exit_policy='APPROVAL_REQUIRED' WHERE activity_id=?",id);
        var again=submit(a,id,attempt,key(),"3","new");assertEquals(201,again.statusCode());String newer=data(again).get("exitRequest").get("exitRequestId").asText();assertNotEquals(q,newer);
        assertEquals(data(first),data(submit(a,id,attempt,createKey,"1","first")));
        assertEquals(200,withdraw(a,id,q,withdrawKey,"1").statusCode());error(withdraw(a,id,q,key(),"2"),409,"STATE_CONFLICT");
        assertEquals(newer,mine(a,id).get("currentExitRequest").get("exitRequestId").asText());assertEquals("4",mine(a,id).get("currentAttempt").get("version").asText());
        error(submit(a,id,attempt,createKey,"1","changed"),409,"IDEMPOTENCY_CONFLICT");
        assertEquals(2,data(owner.get(base(id)+"/exit-requests")).get("items").size());
    }
    @Test void oldAttemptFixtureAndOldReceiptCannotOperateOnALaterParticipation() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","旧报名夹具"),old=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),k=key();
        String q=data(submit(a,id,old,key(),"1","old")).get("exitRequest").get("exitRequestId").asText();assertEquals(200,withdraw(a,id,q,k,"1").statusCode());
        String slot=jdbc.queryForObject("SELECT slot_id FROM registration_attempts WHERE attempt_id=?",String.class,old);
        jdbc.update("UPDATE registration_attempts SET state='EXITED',exited_at=UTC_TIMESTAMP(6) WHERE attempt_id=?",old);
        jdbc.update("INSERT INTO registration_attempts(activity_id,slot_id,state,submitted_at,application_seq) VALUES (?,?,'CONFIRMED',UTC_TIMESTAMP(6),2)",id,slot);
        String fresh=jdbc.queryForObject("SELECT attempt_id FROM registration_attempts WHERE slot_id=? AND application_seq=2",String.class,slot);
        jdbc.update("UPDATE participation_slots SET current_attempt_id=? WHERE slot_id=?",fresh,slot);
        String newQ=data(submit(a,id,fresh,key(),"1","new")).get("exitRequest").get("exitRequestId").asText();
        error(submit(a,id,old,key(),"3","bad"),409,"STATE_CONFLICT");error(withdraw(a,id,q,key(),"2"),409,"STATE_CONFLICT");assertEquals(200,withdraw(a,id,q,k,"1").statusCode());
        assertEquals(fresh,mine(a,id).get("currentAttempt").get("attemptId").asText());assertEquals(newQ,mine(a,id).get("currentExitRequest").get("exitRequestId").asText());
    }
    @Test void crossActivityActorKeyCollisionRollsBackTheWholeLosingRequest() throws Exception {
        Browser owner=account(),a=account();String x=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","ER_COLLISION"),y=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","ER_COLLISION");
        String ax=confirmed(owner,a,x,"FIRST_COME_FIRST_SERVED"),ay=confirmed(owner,a,y,"FIRST_COME_FIRST_SERVED"),k=key();
        var r=parallel(List.of(()->submit(a,x,ax,k,"1","x"),()->submit(a,y,ay,k,"1","y")));
        assertEquals(List.of(201,409),r.stream().map(HttpResponse::statusCode).sorted().toList());
        error(r.stream().filter(v->v.statusCode()==409).findFirst().orElseThrow(),409,"IDEMPOTENCY_CONFLICT");
        String loser=r.get(0).statusCode()==201?y:x;untouched(a,loser,"1",null);assertEquals(0,requestCount(loser));assertEquals(1,receipts(a,k));
    }
    @Test void sqlFailuresAfterRequestParentAndReceiptWritesRollBackSubmitAndWithdraw() throws Exception {
        Browser owner=account(),a=account();
        for(String stage:List.of("REQUEST","PARENT","RECEIPT")){
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","ER_CREATE_"+stage),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),k=key();
            error(submit(a,id,attempt,k,"1","PRIVATE-FAULT"),503,"RETRYABLE_FAILURE");untouched(a,id,"1",null);assertEquals(0,requestCount(id));assertEquals(0,receipts(a,k));
            jdbc.update("UPDATE activities SET title='恢复' WHERE activity_id=?",id);String q=data(submit(a,id,attempt,k,"1","PRIVATE-FAULT")).get("exitRequest").get("exitRequestId").asText();
            jdbc.update("UPDATE activities SET title=? WHERE activity_id=?","ER_WITHDRAW_"+stage,id);String wk=key();
            error(withdraw(a,id,q,wk,"1"),503,"RETRYABLE_FAILURE");untouched(a,id,"2",q);assertEquals(0,receipts(a,wk));assertEquals("PENDING",mine(a,id).get("currentExitRequest").get("state").asText());
            jdbc.update("UPDATE activities SET title='恢复' WHERE activity_id=?",id);assertEquals(200,withdraw(a,id,q,wk,"1").statusCode());
        }
    }
    @Test void lockTimeoutIsRetryableAndOldReceiptReplaysAfterStart() throws Exception {
        Browser owner=account(),a=account();String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","锁超时"),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED"),k=key();
        try(var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection()){
            c.setAutoCommit(false);try(var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){
                s.setString(1,id);try(var r=s.executeQuery()){assertTrue(r.next());}error(submit(a,id,attempt,k,"1","r"),503,"RETRYABLE_FAILURE");
            }finally{c.rollback();}
        }
        assertEquals(0,receipts(a,k));var created=submit(a,id,attempt,k,"1","r");assertEquals(201,created.statusCode());String q=data(created).get("exitRequest").get("exitRequestId").asText(),wk=key();
        assertEquals(200,withdraw(a,id,q,wk,"1").statusCode());startIn(id,-1);
        assertEquals(data(created),data(submit(a,id,attempt,k,"1","r")));assertEquals(200,withdraw(a,id,q,wk,"1").statusCode());
        error(submit(a,id,attempt,key(),"3","new"),409,"EXIT_CLOSED");
    }
    @Test void lockWaitAndSlowReceiptCrossingStartRollBackBothOperations() throws Exception {
        Browser owner=account(),a=account();
        for(boolean withdraw:List.of(false,true)){
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","等待跨开始"),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED");
            String target=withdraw?data(submit(a,id,attempt,key(),"1","r")).get("exitRequest").get("exitRequestId").asText():attempt,k=key();startIn(id,1);
            try(var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
                c.setAutoCommit(false);try(var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){
                    s.setString(1,id);try(var r=s.executeQuery()){assertTrue(r.next());}var waiting=pool.submit(()->withdraw?withdraw(a,id,target,k,"1"):submit(a,id,target,k,"1","r"));
                    Thread.sleep(1200);assertFalse(waiting.isDone());c.rollback();error(waiting.get(10,TimeUnit.SECONDS),409,"EXIT_CLOSED");
                }finally{c.rollback();}
            }
            untouched(a,id,withdraw?"2":"1",withdraw?target:null);assertEquals(0,receipts(a,k));
            String slow=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","恢复"),p=confirmed(owner,a,slow,"FIRST_COME_FIRST_SERVED");
            String q=withdraw?data(submit(a,slow,p,key(),"1","r")).get("exitRequest").get("exitRequestId").asText():p;
            jdbc.update("UPDATE activities SET title='ER_SLOW' WHERE activity_id=?",slow);startIn(slow,2);String sk=key();
            error(withdraw?withdraw(a,slow,q,sk,"1"):submit(a,slow,q,sk,"1","r"),409,"EXIT_CLOSED");untouched(a,slow,withdraw?"2":"1",withdraw?q:null);assertEquals(0,receipts(a,sk));
        }
    }
    @Test void exactStartClosesWritesButPrivateReadsRemainReadonlyAndPending() throws Exception {
        Instant at=Instant.parse("2026-12-06T00:00:00Z");assertDoesNotThrow(()->ExitRequestService.validateTime(at.minusNanos(1),at));assertThrows(io.github.rayalways.campuseventsignup.web.ApiFailure.class,()->ExitRequestService.validateTime(at,at));
        Browser owner=account(),a=account();String id=activity(owner,"FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED","开始只读"),attempt=confirmed(owner,a,id,"FIRST_COME_FIRST_SERVED");
        String q=data(submit(a,id,attempt,key(),"1","r")).get("exitRequest").get("exitRequestId").asText();startIn(id,-1);
        var before=mine(a,id);assertTrue(before.get("processingClosed").asBoolean());error(withdraw(a,id,q,key(),"1"),409,"EXIT_CLOSED");
        var requests=data(owner.get(base(id)+"/exit-requests"));assertTrue(requests.get("processingClosed").asBoolean());assertEquals(before,mine(a,id));assertEquals(1,requestCount(id));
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
    static class Probe{final CyclicBarrier collision=new CyclicBarrier(2);final AtomicInteger collisions=new AtomicInteger();}
    @TestConfiguration static class Fixture{
        @Bean Probe probe(){return new Probe();}
        @Bean @Primary JdbcTemplate requestJdbc(DataSource source){return new JdbcTemplate(source){
            @Override public int update(String sql,Object...args){int n=super.update(sql,args);
                if(sql.startsWith("INSERT INTO exit_requests"))fail(queryForObject("SELECT title FROM activities WHERE activity_id=?",String.class,args[0]),"ER_CREATE_REQUEST");
                if(sql.startsWith("UPDATE exit_requests SET state='WITHDRAWN'"))fail(queryForObject("SELECT a.title FROM activities a JOIN exit_requests e ON e.activity_id=a.activity_id WHERE e.exit_request_id=?",String.class,args[1]),"ER_WITHDRAW_REQUEST");
                if(sql.startsWith("UPDATE registration_attempts SET pending_exit_request_id=")){
                    boolean withdrawal=sql.startsWith("UPDATE registration_attempts SET pending_exit_request_id=NULL");
                    Object attempt=withdrawal?args[0]:args[1];fail(queryForObject("SELECT a.title FROM activities a JOIN registration_attempts r ON r.activity_id=a.activity_id WHERE r.attempt_id=?",String.class,attempt),withdrawal?"ER_WITHDRAW_PARENT":"ER_CREATE_PARENT");
                }return n;}
            void fail(String title,String marker){if(marker.equals(title))execute("INSERT INTO nonexistent_exit_request_failure VALUES (1)");}
        };}
        @Bean @Primary CommandReceipts requestReceipts(JdbcTemplate jdbc,ObjectMapper json,Probe probe){return new CommandReceipts(jdbc,json){
            @Override public void insert(String actor,String key,String digest,String target,int status,Map<String,Object> data){
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
                if(!(data.get("exitRequest") instanceof Map<?,?> q)){super.insert(actor,key,digest,target,status,data);return;}
                String title=jdbc.queryForObject("SELECT title FROM activities WHERE activity_id=?",String.class,target);
                if("ER_COLLISION".equals(title)){probe.collisions.incrementAndGet();try{probe.collision.await(5,TimeUnit.SECONDS);}catch(Exception e){throw new IllegalStateException(e);}}
                super.insert(actor,key,digest,target,status,data);
                if(title.equals("PENDING".equals(q.get("state"))?"ER_CREATE_RECEIPT":"ER_WITHDRAW_RECEIPT"))jdbc.execute("INSERT INTO nonexistent_exit_request_failure VALUES (1)");
                if("ER_SLOW".equals(title)){long us=jdbc.queryForObject("SELECT TIMESTAMPDIFF(MICROSECOND,UTC_TIMESTAMP(6),starts_at) FROM activities WHERE activity_id=?",Long.class,target);try{Thread.sleep(Math.max(0,us/1000)+150);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
            }
        };}
    }
}
