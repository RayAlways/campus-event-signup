package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.activity.*;
import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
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
@Import(ParticipationExitIntegrationTests.ExitFixture.class)
class ParticipationExitIntegrationTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @DynamicPropertySource static void database(DynamicPropertyRegistry p) { RegistrationIntegrationTests.database(p); }

    @Test void withdrawalAndExitShareReceiptNamespaceWithoutMixingTerminalTimestamps() throws Exception {
        Browser owner=account(), a=account();
        String waiting=activity(owner,"APPROVAL_REQUIRED","FREE","集成撤回"), pending=join(a,waiting,"APPROVAL_REQUIRED");
        String full=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","集成退出"), confirmed=join(a,full,"FIRST_COME_FIRST_SERVED"), shared=key();
        String withdrawal=path(waiting)+"/registrations/"+pending+"/withdraw", body="{\"expectedVersion\":\"1\"}";
        var withdrawn=a.send("POST",withdrawal,shared,body);
        assertEquals(200,withdrawn.statusCode(),withdrawn.body());
        error(exit(a,full,confirmed,shared,"1"),409,"IDEMPOTENCY_CONFLICT");
        unchanged(a,full,confirmed,shared+"-unused");
        assertEquals(1,receipts(a,shared));
        assertEquals(200,exit(a,full,confirmed,key(),"1").statusCode());
        var w=mine(a,waiting); var e=mine(a,full);
        assertTrue(w.get("currentAttempt").isNull()); assertTrue(e.get("currentAttempt").isNull());
        assertFalse(w.get("latestAttempt").get("withdrawnAt").isNull()); assertTrue(w.get("latestAttempt").get("exitedAt").isNull());
        assertFalse(e.get("latestAttempt").get("exitedAt").isNull()); assertTrue(e.get("latestAttempt").get("withdrawnAt").isNull());
        assertEquals(200,a.send("POST",withdrawal,shared,body).statusCode());
        assertEquals(1,pub(a,full).get("availableSeats").asInt());
        assertEquals(1,pub(a,waiting).get("availableSeats").asInt());
    }

    @Test void bothSuccessSourcesExitAfterCutoffAndPreserveHistoryOrderAuditAndConfiguration() throws Exception {
        Browser owner=account(), a=account();
        for(String mode:List.of("FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED")) {
            String id=activity(owner,mode,"FREE","退出保留记录"), attempt=join(a,id,mode);
            if(mode.equals("APPROVAL_REQUIRED")) approve(owner,id,attempt);
            var before=mine(a,id).get("currentAttempt"); var config=pub(a,id);
            jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,registration_closed_at=UTC_TIMESTAMP(6) WHERE activity_id=?",id);
            assertTrue(mine(a,id).get("canExit").asBoolean());
            Instant start=now(); var r=exit(a,id,attempt,key(),before.get("version").asText());
            assertEquals(200,r.statusCode(),r.body()); assertEquals("no-store",r.headers().firstValue("Cache-Control").orElseThrow());
            var after=mine(a,id); assertTrue(after.get("currentAttempt").isNull()); assertFalse(after.get("hasParticipation").asBoolean()); assertFalse(after.get("canExit").asBoolean());
            var latest=after.get("latestAttempt"); assertEquals(data(r).get("attempt"),latest); assertEquals("EXITED",latest.get("state").asText());
            for(String field:List.of("attemptId","submittedAt","applicationSeq","participationReviewedAt","participationReviewReason")) assertEquals(before.get(field),latest.get(field));
            Instant actual=Instant.parse(latest.get("exitedAt").asText()); assertFalse(actual.isBefore(start)); assertFalse(actual.isAfter(now()));
            assertEquals(before.get("version").asLong()+1,latest.get("version").asLong()); assertFalse(latest.get("isCurrent").asBoolean());
            var management=data(owner.get(path(id)+"/participation-management")); assertEquals(0,management.get("roster").size()); assertEquals(1,management.get("applications").size()); assertEquals(latest.get("exitedAt"),management.get("applications").get(0).get("exitedAt"));
            assertEquals(1,pub(a,id).get("availableSeats").asInt()); assertEquals(0,pub(a,id).get("confirmedCount").asInt());
            for(String field:List.of("capacity","enrollmentMode","exitPolicy","configVersion","startsAt")) assertEquals(config.get(field),pub(a,id).get(field));
            error(a.join(id,mode),409,"STATE_CONFLICT"); // This feature never enables re-enrollment.
        }
    }

    @Test void restrictionsAndNonSuccessfulStatesDoNotChangeRecordsOrCreateRequests() throws Exception {
        Browser owner=account(),a=account();
        for(String mode:List.of("FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED")) {
            String id=activity(owner,mode,"APPROVAL_REQUIRED","需审核退出"),attempt=join(a,id,mode);
            if(mode.equals("APPROVAL_REQUIRED")) approve(owner,id,attempt);
            var before=mine(a,id); assertFalse(before.get("canExit").asBoolean()); String k=key();
            error(exit(a,id,attempt,k,before.get("currentAttempt").get("version").asText()),409,"EXIT_REVIEW_REQUIRED");
            assertEquals(before,mine(a,id)); assertEquals(0,receipts(a,k));
        }
        String id=activity(owner,"APPROVAL_REQUIRED","FREE","待审核不能退出"),attempt=join(a,id,"APPROVAL_REQUIRED");
        error(exit(a,id,attempt,key(),"1"),409,"STATE_CONFLICT"); assertFalse(mine(a,id).get("canExit").asBoolean());
        for(String state:List.of("REJECTED","WAITLISTED","WITHDRAWN","CLOSED_ACTIVITY_CANCELLED")) {
            jdbc.update("UPDATE registration_attempts SET state=? WHERE attempt_id=?",state,attempt);
            error(exit(a,id,attempt,key(),"1"),409,"STATE_CONFLICT");
        }
        assertTrue(mine(a,id).get("currentExitRequest").isNull()); assertTrue(mine(a,id).get("latestExitRequest").isNull());
    }

    @Test void onlySelfAuthenticatedCsrfProtectedAndStrictTargetInputsAreAccepted() throws Exception {
        Browser owner=account(),a=account(),other=account(),anon=new Browser();
        String id=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","退出权限"),attempt=join(a,id,"FIRST_COME_FIRST_SERVED");
        anon.csrf(); error(exit(anon,id,attempt,key(),"1"),401,"UNAUTHENTICATED");
        for(Browser foreign:List.of(owner,other)) error(exit(foreign,id,attempt,key(),"1"),404,"NOT_FOUND");
        String token=a.token; a.token=null; error(exit(a,id,attempt,key(),"1"),403,"CSRF_INVALID"); a.token="bad"; error(exit(a,id,attempt,key(),"1"),403,"CSRF_INVALID"); a.token=token;
        for(String field:List.of("actorId","userId","state","exitedAt","exitPolicy")) error(a.send("POST",exitPath(id,attempt),key(),json.writeValueAsString(Map.of("expectedVersion","1",field,owner.actor))),400,"VALIDATION_ERROR");
        error(a.send("POST",exitPath(id,attempt)+"?userId="+owner.actor,key(),"{\"expectedVersion\":\"1\"}"),400,"VALIDATION_ERROR");
        error(exit(a,id,attempt,null,"1"),400,"VALIDATION_ERROR"); error(exit(a,id,attempt,key(),"2"),409,"STATE_CONFLICT");
        error(a.send("POST",exitPath(id,attempt),key(),"{\"expectedVersion\":1}"),400,"VALIDATION_ERROR");
        error(exit(a,id,"9223372036854775807",key(),"1"),404,"NOT_FOUND");
        String foreign=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","其他活动"); error(exit(a,foreign,attempt,key(),"1"),404,"NOT_FOUND");
        assertTrue(mine(a,id).get("hasParticipation").asBoolean()); assertTrue(mine(other,id).get("latestAttempt").isNull()); assertFalse(pub(a,id).toString().contains("exitedAt"));
        String own=join(owner,foreign,"FIRST_COME_FIRST_SERVED"); assertEquals(200,exit(owner,foreign,own,key(),"1").statusCode());
    }

    @Test void twoPagesWithDifferentKeysReleaseOneSeatAndSameKeyReplaysAcrossStart() throws Exception {
        Browser owner=account(),a=account();
        for(boolean sameKey:List.of(false,true)) {
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","双页退出"),attempt=join(a,id,"FIRST_COME_FIRST_SERVED"),k=key(),k2=sameKey?k:key();
            var results=parallel(List.of(()->exit(a,id,attempt,k,"1"),()->exit(a,id,attempt,k2,"1")));
            assertEquals(sameKey?List.of(200,200):List.of(200,409),results.stream().map(HttpResponse::statusCode).sorted().toList());
            assertEquals(1,pub(a,id).get("availableSeats").asInt()); assertEquals("2",mine(a,id).get("latestAttempt").get("version").asText());
            var original=results.stream().filter(r->r.statusCode()==200).findFirst().orElseThrow(); String winning=results.get(0).statusCode()==200?k:k2;
            jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 2 SECOND,starts_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",id);
            var replay=exit(a,id,attempt,winning,"1"); assertEquals(data(original),data(replay)); assertEquals("true",replay.headers().firstValue("Idempotency-Replayed").orElseThrow());
            error(exit(a,id,attempt,winning,"2"),409,"IDEMPOTENCY_CONFLICT"); assertEquals(1,receipts(a,winning));
        }
    }

    @Test void releasedFirstComeSeatOnlyAcceptsNewRegistrationsWhileOpen() throws Exception {
        Browser owner=account(),a=account(),b=account(),c=account();
        for(boolean closed:List.of(false,true)) {
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","释放后报名"),attempt=join(a,id,"FIRST_COME_FIRST_SERVED");
            if(closed) jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",id);
            assertEquals(200,exit(a,id,attempt,key(),"1").statusCode());
            if(closed) error(b.join(id,"FIRST_COME_FIRST_SERVED"),409,"REGISTRATION_CLOSED");
            else {
                var racing=parallel(List.of(()->b.join(id,"FIRST_COME_FIRST_SERVED"),()->c.join(id,"FIRST_COME_FIRST_SERVED")));
                assertEquals(List.of(201,409),racing.stream().map(HttpResponse::statusCode).sorted().toList()); assertEquals(1,pub(a,id).get("confirmedCount").asInt());
            }
        }
    }

    @Test void exitRacingNewRegistrationKeepsCapacityAndApprovalStillNeedsOwner() throws Exception {
        Browser owner=account(),a=account(),b=account();
        for(int round=0;round<3;round++) {
            String id=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","报名退出竞争"),attempt=join(a,id,"FIRST_COME_FIRST_SERVED");
            var r=parallel(List.of(()->exit(a,id,attempt,key(),"1"),()->b.join(id,"FIRST_COME_FIRST_SERVED")));
            assertEquals(200,r.get(0).statusCode()); assertTrue(Set.of(201,409).contains(r.get(1).statusCode()));
            if(r.get(1).statusCode()==409) assertEquals(201,b.join(id,"FIRST_COME_FIRST_SERVED").statusCode());
            assertEquals(1,pub(a,id).get("confirmedCount").asInt()); assertEquals(0,pub(a,id).get("availableSeats").asInt());
        }
        String id=activity(owner,"APPROVAL_REQUIRED","FREE","待审不自动通过"),attempt=join(a,id,"APPROVAL_REQUIRED"),pending=join(b,id,"APPROVAL_REQUIRED");
        approve(owner,id,attempt); assertEquals(200,exit(a,id,attempt,key(),"2").statusCode());
        assertEquals("PENDING",mine(b,id).get("currentAttempt").get("state").asText()); assertEquals(1,pub(b,id).get("availableSeats").asInt());
        approve(owner,id,pending); assertTrue(mine(b,id).get("hasParticipation").asBoolean());
    }

    @Test void oldPageAndOldReceiptCannotTouchLaterRoundFixture() throws Exception {
        Browser owner=account(),a=account(); String id=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","旧页隔离"),old=join(a,id,"FIRST_COME_FIRST_SERVED"),k=key();
        assertEquals(200,exit(a,id,old,k,"1").statusCode());
        // A later round is a database fixture only; there is deliberately no re-enrollment endpoint.
        String slot=jdbc.queryForObject("SELECT slot_id FROM registration_attempts WHERE attempt_id=?",String.class,old);
        jdbc.update("INSERT INTO registration_attempts(activity_id,slot_id,state,submitted_at,application_seq) VALUES (?,?,'CONFIRMED',UTC_TIMESTAMP(6),2)",id,slot);
        String fresh=jdbc.queryForObject("SELECT attempt_id FROM registration_attempts WHERE activity_id=? AND application_seq=2",String.class,id);
        jdbc.update("UPDATE participation_slots SET current_attempt_id=? WHERE slot_id=?",fresh,slot);
        error(exit(a,id,old,key(),"1"),409,"STATE_CONFLICT"); assertEquals(200,exit(a,id,old,k,"1").statusCode());
        assertEquals(fresh,mine(a,id).get("currentAttempt").get("attemptId").asText()); assertEquals(1,pub(a,id).get("confirmedCount").asInt());
    }

    @Test void sqlFailureAndLockTimeoutRollBackSeatPointerTimestampVersionAndReceipt() throws Exception {
        Browser owner=account(),a=account(); String id=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","EXIT_FAIL"),attempt=join(a,id,"FIRST_COME_FIRST_SERVED"),k=key();
        error(exit(a,id,attempt,k,"1"),503,"RETRYABLE_FAILURE"); unchanged(a,id,attempt,k);
        jdbc.update("UPDATE activities SET title='恢复退出' WHERE activity_id=?",id);
        try(var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection()) {
            c.setAutoCommit(false); try(var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")) {
                s.setString(1,id); try(var r=s.executeQuery()){assertTrue(r.next());}
                error(exit(a,id,attempt,k,"1"),503,"RETRYABLE_FAILURE");
            } finally { c.rollback(); }
        }
        unchanged(a,id,attempt,k); assertEquals(200,exit(a,id,attempt,k,"1").statusCode());
    }

    @Test void startedLockWaitAndSlowReceiptCrossingStartNeverCommitExit() throws Exception {
        Browser owner=account(),a=account();
        String started=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","已开始"),first=join(a,started,"FIRST_COME_FIRST_SERVED"); nearStart(started,-1);
        error(exit(a,started,first,key(),"1"),409,"EXIT_CLOSED"); assertFalse(mine(a,started).get("canExit").asBoolean());
        String id=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","等待跨开始"),attempt=join(a,id,"FIRST_COME_FIRST_SERVED"),k=key(); nearStart(id,1);
        try(var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()) {
            c.setAutoCommit(false); try(var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")) {
                s.setString(1,id); try(var r=s.executeQuery()){assertTrue(r.next());}
                var waiting=pool.submit(()->exit(a,id,attempt,k,"1")); Thread.sleep(1200); assertFalse(waiting.isDone()); c.rollback();
                error(waiting.get(10,TimeUnit.SECONDS),409,"EXIT_CLOSED");
            } finally { c.rollback(); }
        }
        unchanged(a,id,attempt,k);
        String slow=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","EXIT_SLOW"),target=join(a,slow,"FIRST_COME_FIRST_SERVED"),slowKey=key(); nearStart(slow,2);
        error(exit(a,slow,target,slowKey,"1"),409,"EXIT_CLOSED"); unchanged(a,slow,target,slowKey);
    }

    @Test void crossActivityKeyCollisionRollsBackLosingExit() throws Exception {
        Browser owner=account(),a=account(); String x=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","键竞争一"),y=activity(owner,"FIRST_COME_FIRST_SERVED","FREE","键竞争二");
        String first=join(a,x,"FIRST_COME_FIRST_SERVED"),second=join(a,y,"FIRST_COME_FIRST_SERVED"),k=key();
        var r=parallel(List.of(()->exit(a,x,first,k,"1"),()->exit(a,y,second,k,"1")));
        assertEquals(List.of(200,409),r.stream().map(HttpResponse::statusCode).sorted().toList());
        error(r.stream().filter(v->v.statusCode()==409).findFirst().orElseThrow(),409,"IDEMPOTENCY_CONFLICT");
        String loser=r.get(0).statusCode()==200?y:x; assertTrue(mine(a,loser).get("hasParticipation").asBoolean()); assertEquals(1,pub(a,loser).get("confirmedCount").asInt()); assertEquals(1,receipts(a,k));
    }

    @Test void exactStartIsClosed() {
        Instant start=Instant.parse("2026-12-06T00:00:00Z"); assertDoesNotThrow(()->ParticipationExitService.validateTime(start.minusNanos(1),start));
        assertEquals("EXIT_CLOSED",assertThrows(ApiFailure.class,()->ParticipationExitService.validateTime(start,start)).code);
    }

    void unchanged(Browser a,String id,String attempt,String k) throws Exception { var current=mine(a,id).get("currentAttempt"); assertEquals(attempt,current.get("attemptId").asText()); assertEquals("CONFIRMED",current.get("state").asText()); assertEquals("1",current.get("version").asText()); assertTrue(current.get("exitedAt").isNull()); assertEquals(0,receipts(a,k)); assertEquals(0,pub(a,id).get("availableSeats").asInt()); }
    void nearStart(String id,int seconds) { jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 3 SECOND,starts_at=TIMESTAMPADD(SECOND,?,UTC_TIMESTAMP(6)) WHERE activity_id=?",seconds,id); }
    void approve(Browser owner,String id,String attempt) throws Exception { assertEquals(200,owner.send("POST",path(id)+"/registrations/"+attempt+"/approve",key(),"{\"expectedVersion\":\"1\"}").statusCode()); }
    String join(Browser a,String id,String mode) throws Exception { return data(a.join(id,mode)).get("attempt").get("attemptId").asText(); }
    HttpResponse<String> exit(Browser a,String id,String attempt,String k,String version) throws Exception { return a.send("POST",exitPath(id,attempt),k,json.writeValueAsString(Map.of("expectedVersion",version))); }
    String exitPath(String id,String attempt) { return path(id)+"/registrations/"+attempt+"/exit"; }
    String path(String id) { return "/api/activities/"+id; }
    String key() { return UUID.randomUUID().toString(); }
    JsonNode mine(Browser a,String id) throws Exception { return data(a.get(path(id)+"/my-participation")); }
    JsonNode pub(Browser a,String id) throws Exception { return data(a.get(path(id))); }
    JsonNode data(HttpResponse<String> r) { assertTrue(r.statusCode()==200||r.statusCode()==201,r.body()); return json.readTree(r.body()).get("data"); }
    void error(HttpResponse<String> r,int status,String code) { assertEquals(status,r.statusCode(),r.body()); assertEquals(code,json.readTree(r.body()).get("error").get("code").asText()); }
    int receipts(Browser a,String key) { return jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE actor_id=? AND command_key=?",Integer.class,a.actor,key); }
    Instant now() { return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC)); }
    List<HttpResponse<String>> parallel(List<Callable<HttpResponse<String>>> calls) throws Exception { try(var pool=Executors.newFixedThreadPool(calls.size())) { CountDownLatch start=new CountDownLatch(1); List<Future<HttpResponse<String>>> tasks=new ArrayList<>(); for(var c:calls) tasks.add(pool.submit(()->{start.await();return c.call();})); start.countDown(); List<HttpResponse<String>> results=new ArrayList<>(); for(var t:tasks) results.add(t.get(15,TimeUnit.SECONDS)); return results; } }
    String activity(Browser owner,String mode,String policy,String title) throws Exception { Instant t=now(); var f=new LinkedHashMap<String,Object>(); f.put("title",title);f.put("description","真实退出验证");f.put("location","校园");f.put("capacity",1);f.put("enrollmentMode",mode);f.put("exitPolicy",policy);f.put("registrationOpensAt",t.minusSeconds(60).toString());f.put("registrationClosesAt",t.plusSeconds(3600).toString());f.put("startsAt",t.plusSeconds(7200).toString());String id=data(owner.send("POST","/api/activities/drafts",key(),json.writeValueAsString(f))).get("activityId").asText();assertEquals(200,owner.send("POST",path(id)+"/publish",key(),"{\"expectedConfigVersion\":\"1\"}").statusCode());return id; }
    Browser account() throws Exception { Browser a=new Browser(); a.csrf();a.username="exit_"+key().replace("-","").substring(0,16);a.actor=data(a.send("POST","/api/auth/register",null,json.writeValueAsString(Map.of("username",a.username,"nickname","退出验证同学","password","exit-integration-password")))).get("userId").asText();assertEquals(200,a.send("POST","/api/auth/login",null,"username="+a.username+"&password=exit-integration-password").statusCode());a.csrf();return a; }
    class Browser { String token,actor,username; HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build(); void csrf() throws Exception { token=data(get("/api/auth/csrf")).get("token").asText(); } HttpResponse<String> get(String p) throws Exception { return send("GET",p,null,null); } HttpResponse<String> join(String id,String mode) throws Exception { return send("POST",path(id)+"/registrations",key(),json.writeValueAsString(Map.of("expectedEnrollmentMode",mode))); } HttpResponse<String> send(String method,String p,String k,String body) throws Exception { var r=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+p)).timeout(Duration.ofSeconds(10));if(!method.equals("GET")){if(token!=null)r.header("X-CSRF-TOKEN",token);r.header("Content-Type",p.equals("/api/auth/login")?"application/x-www-form-urlencoded":"application/json");}if(k!=null)r.header("Idempotency-Key",k);return client.send(r.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString()); } }
    @TestConfiguration static class ExitFixture {
        @Bean @Primary CommandReceipts exitReceipts(JdbcTemplate jdbc,ObjectMapper json) { return new CommandReceipts(jdbc,json) {
            @Override public void insert(String actor,String key,String digest,String target,int status,Map<String,Object> data) {
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive()); super.insert(actor,key,digest,target,status,data);
                if(!(data.get("attempt") instanceof Map<?,?> a)||!"EXITED".equals(a.get("state"))) return;
                String title=jdbc.queryForObject("SELECT title FROM activities WHERE activity_id=?",String.class,target);
                if("EXIT_FAIL".equals(title)) jdbc.execute("INSERT INTO nonexistent_exit_failure VALUES (1)");
                if("EXIT_SLOW".equals(title)) { long remaining=jdbc.queryForObject("SELECT TIMESTAMPDIFF(MICROSECOND,UTC_TIMESTAMP(6),starts_at) FROM activities WHERE activity_id=?",Long.class,target);try{Thread.sleep(Math.max(0,remaining/1000)+150);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);} }
            }
        }; }
    }
}
