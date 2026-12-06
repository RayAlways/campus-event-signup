package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.activity.*;
import io.github.rayalways.campuseventsignup.web.ApiFailure;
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

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="spring.datasource.hikari.connection-init-sql=SET SESSION innodb_lock_wait_timeout=2")
@Import(ParticipationWithdrawalIntegrationTests.WithdrawalFixture.class)
class ParticipationWithdrawalIntegrationTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired WithdrawalProbe probe;
    @DynamicPropertySource static void database(DynamicPropertyRegistry p) { RegistrationIntegrationTests.database(p); }

    @Test void bothExitPoliciesAllowSelfWithdrawalAfterRegistrationClosesWithoutChangingSeatsOrOrder() throws Exception {
        Browser owner=account(), applicant=account();
        for (String policy : List.of("FREE","APPROVAL_REQUIRED")) {
            String id=activity(owner,"截止后本人撤回",policy), attempt=apply(applicant,id), other=apply(owner,id);
            JsonNode before=mine(applicant,id).get("currentAttempt"), activity=pub(owner,id);
            jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,registration_closed_at=UTC_TIMESTAMP(6) WHERE activity_id=?",id);
            String k=key(); var r=withdraw(applicant,id,attempt,k,"1");
            assertEquals(200,r.statusCode(),r.body()); assertEquals("no-store",r.headers().firstValue("Cache-Control").orElseThrow());
            JsonNode result=data(r).get("attempt"), own=mine(applicant,id);
            assertEquals("WITHDRAWN",result.get("state").asText()); assertEquals("2",result.get("version").asText());
            assertFalse(result.get("isCurrent").asBoolean()); assertFalse(data(r).get("hasParticipation").asBoolean());
            assertTrue(own.get("currentAttempt").isNull()); assertEquals(result,own.get("latestAttempt"));
            assertEquals(before.get("submittedAt"),result.get("submittedAt")); assertEquals(before.get("applicationSeq"),result.get("applicationSeq"));
            Instant.parse(result.get("withdrawnAt").asText());
            assertEquals(result.get("withdrawnAt").asText(),jdbc.queryForObject("SELECT withdrawn_at FROM registration_attempts WHERE attempt_id=?",LocalDateTime.class,attempt).toInstant(ZoneOffset.UTC).toString());
            var managed=data(owner.get(publicPath(id)+"/participation-management"));
            assertEquals(1,managed.get("summary").get("pendingCount").asInt()); assertEquals(0,managed.get("roster").size());
            assertEquals(result.get("withdrawnAt"),managed.get("applications").get(0).get("withdrawnAt"));
            assertEquals(attempt,managed.get("applications").get(0).get("attemptId").asText());
            assertEquals(activity.get("confirmedCount"),pub(owner,id).get("confirmedCount")); assertEquals(activity.get("availableSeats"),pub(owner,id).get("availableSeats"));
            assertEquals(activity.get("configVersion"),pub(owner,id).get("configVersion"));
            assertFalse(pub(owner,id).toString().contains("withdrawnAt")); assertFalse(pub(owner,id).toString().contains(applicant.username));
            for (String action : List.of("approve","reject")) error(review(owner,id,attempt,action,"1"),409,"STATE_CONFLICT");
            assertEquals("PENDING",mine(owner,id).get("currentAttempt").get("state").asText());
            assertEquals(200,withdraw(owner,id,other,key(),"1").statusCode()); // Organizer acts only on their own attempt.
        }
    }

    @Test void csrfSessionOwnershipAndStrictFieldsCannotBeBypassedByOrganizerOrClientIdentity() throws Exception {
        Browser owner=account(), applicant=account(), stranger=account(), anon=new Browser();
        String id=activity(owner,"撤回权限","FREE"), attempt=apply(applicant,id), foreign=activity(owner,"另一活动","FREE");
        anon.csrf(); error(withdraw(anon,id,attempt,key(),"1"),401,"UNAUTHENTICATED");
        for (String bad : Arrays.asList(null,"forged")) { String saved=applicant.token; applicant.token=bad; error(withdraw(applicant,id,attempt,key(),"1"),403,"CSRF_INVALID"); applicant.token=saved; }
        for (Browser other : List.of(owner,stranger)) error(withdraw(other,id,attempt,key(),"1"),404,"NOT_FOUND");
        error(withdraw(applicant,foreign,attempt,key(),"1"),404,"NOT_FOUND");
        error(withdraw(applicant,id,"9223372036854775807",key(),"1"),404,"NOT_FOUND");
        error(withdraw(applicant,"9223372036854775807",attempt,key(),"1"),404,"NOT_FOUND");
        String draft=createDraft(owner,"私人草稿","FREE"); error(withdraw(applicant,draft,attempt,key(),"1"),404,"NOT_FOUND");
        for (String field : List.of("actorId","userId","state","withdrawnAt","reason","submittedAt")) {
            String k=key(); error(applicant.send("POST",path(id,attempt),k,json.writeValueAsString(Map.of("expectedVersion","1",field,"forged"))),400,"VALIDATION_ERROR"); assertEquals(0,receiptCount(applicant,k));
        }
        for (String body : List.of("{}","null","[]","{\"expectedVersion\":1}","{\"expectedVersion\":\"0\"}")) error(applicant.send("POST",path(id,attempt),key(),body),400,"VALIDATION_ERROR");
        error(withdraw(applicant,id,attempt,null,"1"),400,"VALIDATION_ERROR");
        error(applicant.send("POST",path(id,attempt)+"?userId="+owner.actor,key(),"{\"expectedVersion\":\"1\"}"),400,"VALIDATION_ERROR");
        pending(applicant,id); assertTrue(mine(stranger,id).get("latestAttempt").isNull());
    }

    @Test void staleVersionAndConfirmedOrRejectedAttemptsNeverBecomeWithdrawn() throws Exception {
        Browser owner=account(), a=account();
        String stale=activity(owner,"旧版本","FREE"), target=apply(a,stale);
        error(withdraw(a,stale,target,key(),"2"),409,"STATE_CONFLICT"); pending(a,stale);
        for (String action : List.of("approve","reject")) {
            String id=activity(owner,"审核先成功","APPROVAL_REQUIRED"), attempt=apply(a,id);
            assertEquals(200,review(owner,id,attempt,action,"1").statusCode());
            error(withdraw(a,id,attempt,key(),"1"),409,"STATE_CONFLICT"); error(withdraw(a,id,attempt,key(),"2"),409,"STATE_CONFLICT");
            assertEquals(action.equals("approve")?"CONFIRMED":"REJECTED",mine(a,id).get("latestAttempt").get("state").asText());
            assertTrue(jdbc.queryForObject("SELECT withdrawn_at IS NULL FROM registration_attempts WHERE attempt_id=?",Boolean.class,attempt));
        }
    }

    @Test void identicalConcurrentCommandsReplayBeforeTimeAndNewKeysCannotRewriteHistory() throws Exception {
        Browser owner=account(), a=account(); String id=activity(owner,"同键重试","FREE"), attempt=apply(a,id), k=key();
        var results=parallel(List.of(()->withdraw(a,id,attempt,k,"1"),()->withdraw(a,id,attempt,k,"1")));
        for (var r : results) assertEquals(200,r.statusCode(),r.body()); assertEquals(data(results.get(0)),data(results.get(1))); assertEquals(1,receiptCount(a,k));
        var original=mine(a,id); startIn(id,-1);
        var replay=withdraw(a,id,attempt,k,"1"); assertEquals(200,replay.statusCode()); assertEquals("true",replay.headers().firstValue("Idempotency-Replayed").orElseThrow()); assertEquals(data(results.get(0)),data(replay));
        error(withdraw(a,id,attempt,k,"2"),409,"IDEMPOTENCY_CONFLICT"); error(withdraw(a,id,attempt,key(),"2"),409,"STATE_CONFLICT");
        assertEquals(original.get("latestAttempt"),mine(a,id).get("latestAttempt"));
    }

    @Test void oldAttemptAndOriginalReceiptNeverClearFixtureNewPointer() throws Exception {
        Browser owner=account(), a=account(); String id=activity(owner,"未来重报指针夹具","FREE"), old=apply(a,id), k=key();
        assertEquals(200,withdraw(a,id,old,k,"1").statusCode());
        // Explicit test-database fixture, not an implemented re-enrollment flow.
        String slot=jdbc.queryForObject("SELECT slot_id FROM participation_slots WHERE activity_id=? AND user_id=?",String.class,id,a.actor);
        jdbc.update("INSERT INTO registration_attempts(activity_id,slot_id,state,submitted_at,application_seq) VALUES (?,?,'PENDING',UTC_TIMESTAMP(6),2)",id,slot);
        String fresh=jdbc.queryForObject("SELECT attempt_id FROM registration_attempts WHERE slot_id=? AND application_seq=2",String.class,slot);
        jdbc.update("UPDATE participation_slots SET current_attempt_id=? WHERE slot_id=?",fresh,slot);
        assertEquals(200,withdraw(a,id,old,k,"1").statusCode()); error(withdraw(a,id,old,key(),"2"),409,"STATE_CONFLICT");
        error(withdraw(a,id,fresh,k,"1"),409,"IDEMPOTENCY_CONFLICT"); assertEquals(fresh,mine(a,id).get("currentAttempt").get("attemptId").asText());
        assertEquals("1",mine(a,id).get("currentAttempt").get("version").asText());
    }

    @Test void withdrawalVersusApproveAndRejectAcrossThreeRoundsEachHasExactlyOneWinner() throws Exception {
        Browser owner=account(), a=account(); List<Map<String,Object>> rounds=new ArrayList<>();
        for (String action : List.of("approve","reject")) for (int round=1; round<=3; round++) {
            String id=activity(owner,"审核撤回真实竞争","FREE"), attempt=apply(a,id); String command=action;
            var results=parallel(List.of(()->withdraw(a,id,attempt,key(),"1"),()->review(owner,id,attempt,command,"1")));
            assertEquals(List.of(200,409),results.stream().map(HttpResponse::statusCode).sorted().toList());
            error(results.stream().filter(r->r.statusCode()==409).findFirst().orElseThrow(),409,"STATE_CONFLICT");
            var latest=mine(a,id).get("latestAttempt"); assertEquals("2",latest.get("version").asText());
            String state=latest.get("state").asText(); assertTrue(Set.of("WITHDRAWN",action.equals("approve")?"CONFIRMED":"REJECTED").contains(state));
            assertEquals(state.equals("CONFIRMED")?1:0,pub(owner,id).get("confirmedCount").asInt());
            assertEquals(state.equals("CONFIRMED"),!mine(a,id).get("currentAttempt").isNull());
            rounds.add(Map.of("action",action,"round",round,"requests",2,"withdrawStatus",results.get(0).statusCode(),"reviewStatus",results.get(1).statusCode(),"state",state));
        }
        Path output=Path.of(System.getenv("CAMPUS_LOCAL_ROOT"),"run","story-2-5","withdrawal-races.json");
        Files.createDirectories(output.getParent());
        Files.writeString(output,json.writeValueAsString(Map.of("database","campus_event_test","engine",jdbc.queryForObject("SELECT VERSION()",String.class),"rounds",rounds,"scope","2 requests per round, 3 rounds per approve/reject; not full NFR budget")));
    }

    @Test void crossActivitySameKeyCollisionRollsBackTheEntireLosingWithdrawal() throws Exception {
        Browser owner=account(), a=account(); String first=activity(owner,"WD_COLLISION","FREE"), second=activity(owner,"WD_COLLISION","FREE"), x=apply(a,first), y=apply(a,second), k=key();
        var results=parallel(List.of(()->withdraw(a,first,x,k,"1"),()->withdraw(a,second,y,k,"1")));
        assertEquals(List.of(200,409),results.stream().map(HttpResponse::statusCode).sorted().toList()); error(results.stream().filter(r->r.statusCode()==409).findFirst().orElseThrow(),409,"IDEMPOTENCY_CONFLICT");
        String loser=results.get(0).statusCode()==200?second:first; pending(a,loser); assertEquals(1,receiptCount(a,k)); assertEquals(2,probe.collisions.get());
    }

    @Test void actualSqlFailureAfterStatePointerAndReceiptWritesRollsBackEveryStage() throws Exception {
        Browser owner=account(), a=account();
        for (String stage : List.of("STATE","POINTER","RECEIPT")) {
            String id=activity(owner,"WD_FAIL_"+stage,"FREE"), attempt=apply(a,id), k=key(); JsonNode before=mine(a,id);
            error(withdraw(a,id,attempt,k,"1"),503,"RETRYABLE_FAILURE"); assertEquals(before,mine(a,id)); assertEquals(0,receiptCount(a,k)); pending(a,id);
            jdbc.update("UPDATE activities SET title='故障恢复' WHERE activity_id=?",id); assertEquals(200,withdraw(a,id,attempt,k,"1").statusCode());
        }
    }

    @Test void lockTimeoutReturnsRetryable503AndRetryTakesTheLockAgain() throws Exception {
        Browser owner=account(), a=account(); String id=activity(owner,"锁超时","FREE"), attempt=apply(a,id), k=key();
        try (var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection()) {
            c.setAutoCommit(false); try (var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")) {
                s.setString(1,id); try (var r=s.executeQuery()) { assertTrue(r.next()); }
                error(withdraw(a,id,attempt,k,"1"),503,"RETRYABLE_FAILURE");
            } finally { c.rollback(); }
        }
        pending(a,id); assertEquals(0,receiptCount(a,k)); assertEquals(200,withdraw(a,id,attempt,k,"1").statusCode());
    }

    @Test void waitingForActivityLockAcrossStartRejectsWithoutAnyWrite() throws Exception {
        Browser owner=account(), a=account(); String id=activity(owner,"锁等待跨开始","FREE"), attempt=apply(a,id), k=key(); startIn(id,1);
        try (var c=Objects.requireNonNull(jdbc.getDataSource()).getConnection(); var pool=Executors.newSingleThreadExecutor()) {
            c.setAutoCommit(false); try (var s=c.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")) {
                s.setString(1,id); try (var r=s.executeQuery()) { assertTrue(r.next()); }
                var waiting=pool.submit(()->withdraw(a,id,attempt,k,"1")); Thread.sleep(1200); assertFalse(waiting.isDone()); c.rollback();
                error(waiting.get(10,TimeUnit.SECONDS),409,"WITHDRAWAL_CLOSED");
            } finally { c.rollback(); }
        }
        pending(a,id); assertEquals(0,receiptCount(a,k));
    }

    @Test void processingAcrossStartRollsBackStatePointerTimestampAndReceipt() throws Exception {
        Browser owner=account(), a=account(); String id=activity(owner,"WD_SLOW","FREE"), attempt=apply(a,id), k=key(); startIn(id,2);
        error(withdraw(a,id,attempt,k,"1"),409,"WITHDRAWAL_CLOSED"); assertEquals(1,probe.slow.get()); pending(a,id); assertEquals(0,receiptCount(a,k));
        error(withdraw(a,id,attempt,k,"1"),409,"WITHDRAWAL_CLOSED"); assertEquals(0,receiptCount(a,k));
    }

    @Test void exactStartAndServerReadRetainPendingWithoutAutomaticRejection() throws Exception {
        Instant start=Instant.parse("2026-12-06T00:00:00Z");
        assertDoesNotThrow(()->ParticipationWithdrawalService.validateTime(start.minusNanos(1),start));
        assertEquals("WITHDRAWAL_CLOSED",assertThrows(ApiFailure.class,()->ParticipationWithdrawalService.validateTime(start,start)).code);
        Browser owner=account(), a=account(); String id=activity(owner,"已开始仍保留待审","FREE"), attempt=apply(a,id); startIn(id,-1);
        error(withdraw(a,id,attempt,key(),"1"),409,"WITHDRAWAL_CLOSED"); pending(a,id); assertTrue(mine(a,id).get("processingClosed").asBoolean());
    }

    void startIn(String id,int seconds) { jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 2 SECOND,starts_at=TIMESTAMPADD(SECOND,?,UTC_TIMESTAMP(6)) WHERE activity_id=?",seconds,id); }
    void pending(Browser a,String id) throws Exception { var attempt=mine(a,id).get("currentAttempt"); assertEquals("PENDING",attempt.get("state").asText()); assertEquals("1",attempt.get("version").asText()); assertTrue(attempt.get("withdrawnAt").isNull()); }
    List<HttpResponse<String>> parallel(List<Callable<HttpResponse<String>>> calls) throws Exception {
        try (var pool=Executors.newFixedThreadPool(calls.size())) { CountDownLatch start=new CountDownLatch(1); List<Future<HttpResponse<String>>> tasks=new ArrayList<>(); for (var call:calls) tasks.add(pool.submit(()->{start.await();return call.call();})); start.countDown(); List<HttpResponse<String>> results=new ArrayList<>(); for (var task:tasks) results.add(task.get(15,TimeUnit.SECONDS)); return results; }
    }
    String key() { return UUID.randomUUID().toString(); }
    String publicPath(String id) { return "/api/activities/"+id; }
    String path(String id,String attempt) { return publicPath(id)+"/registrations/"+attempt+"/withdraw"; }
    HttpResponse<String> withdraw(Browser a,String id,String attempt,String k,String version) throws Exception { return a.send("POST",path(id,attempt),k,json.writeValueAsString(Map.of("expectedVersion",version))); }
    HttpResponse<String> review(Browser a,String id,String attempt,String action,String version) throws Exception { return a.send("POST",publicPath(id)+"/registrations/"+attempt+"/"+action,key(),json.writeValueAsString(Map.of("expectedVersion",version))); }
    int receiptCount(Browser a,String k) { return jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE actor_id=? AND command_key=?",Integer.class,a.actor,k); }
    JsonNode mine(Browser a,String id) throws Exception { return data(a.get(publicPath(id)+"/my-participation")); }
    JsonNode pub(Browser a,String id) throws Exception { return data(a.get(publicPath(id))); }
    JsonNode data(HttpResponse<String> r) { assertTrue(r.statusCode()==200||r.statusCode()==201,r.body()); return json.readTree(r.body()).get("data"); }
    void error(HttpResponse<String> r,int status,String code) { assertEquals(status,r.statusCode(),r.body()); assertEquals(code,json.readTree(r.body()).get("error").get("code").asText()); assertEquals("no-store",r.headers().firstValue("Cache-Control").orElseThrow()); assertFalse(r.body().contains("SQL")); }
    String apply(Browser a,String id) throws Exception { var r=a.send("POST",publicPath(id)+"/registrations",key(),"{\"expectedEnrollmentMode\":\"APPROVAL_REQUIRED\"}"); assertEquals(201,r.statusCode(),r.body()); return data(r).get("attempt").get("attemptId").asText(); }
    String activity(Browser owner,String title,String policy) throws Exception { String id=createDraft(owner,title,policy); assertEquals(200,owner.send("POST",publicPath(id)+"/publish",key(),"{\"expectedConfigVersion\":\"1\"}").statusCode()); return id; }
    String createDraft(Browser owner,String title,String policy) throws Exception {
        Instant now=jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));
        var fields=new LinkedHashMap<String,Object>(); fields.put("title",title); fields.put("description","撤回真实验证"); fields.put("location","校园教室"); fields.put("capacity",2); fields.put("enrollmentMode","APPROVAL_REQUIRED"); fields.put("exitPolicy",policy); fields.put("registrationOpensAt",now.minusSeconds(60).toString()); fields.put("registrationClosesAt",now.plusSeconds(3600).toString()); fields.put("startsAt",now.plusSeconds(7200).toString());
        return data(owner.send("POST","/api/activities/drafts",key(),json.writeValueAsString(fields))).get("activityId").asText();
    }
    Browser account() throws Exception {
        Browser b=new Browser(); b.csrf(); b.username="withdraw_"+key().replace("-","").substring(0,16);
        var r=b.send("POST","/api/auth/register",null,json.writeValueAsString(Map.of("username",b.username,"nickname","撤回测试同学","password","withdrawal-test-password"))); assertEquals(201,r.statusCode()); b.actor=data(r).get("userId").asText();
        assertEquals(200,b.send("POST","/api/auth/login",null,"username="+b.username+"&password=withdrawal-test-password").statusCode()); b.csrf(); return b;
    }
    class Browser {
        String token,actor,username;
        HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build();
        HttpResponse<String> get(String path) throws Exception { return send("GET",path,null,null); }
        void csrf() throws Exception { token=data(get("/api/auth/csrf")).get("token").asText(); }
        HttpResponse<String> send(String method,String path,String key,String body) throws Exception {
            var r=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));
            if (!method.equals("GET")) { if (token!=null) r.header("X-CSRF-TOKEN",token); r.header("Content-Type",path.equals("/api/auth/login")?"application/x-www-form-urlencoded":"application/json"); }
            if (key!=null) r.header("Idempotency-Key",key);
            return client.send(r.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        }
    }
    static class WithdrawalProbe { final AtomicInteger slow=new AtomicInteger(),collisions=new AtomicInteger(); final CyclicBarrier collision=new CyclicBarrier(2); }
    @TestConfiguration static class WithdrawalFixture {
        @Bean WithdrawalProbe withdrawalProbe() { return new WithdrawalProbe(); }
        @Bean @Primary JdbcTemplate withdrawalJdbc(DataSource ds) {
            return new JdbcTemplate(ds) {
                @Override public int update(String sql,Object... args) {
                    int changed=super.update(sql,args);
                    if (sql.startsWith("UPDATE registration_attempts SET state='WITHDRAWN'")) {
                        String title=queryForObject("SELECT a.title FROM activities a JOIN registration_attempts r ON a.activity_id=r.activity_id WHERE r.attempt_id=?",String.class,args[1]);
                        if ("WD_FAIL_STATE".equals(title)) execute("INSERT INTO nonexistent_withdrawal_failure VALUES (1)");
                    }
                    if (sql.startsWith("UPDATE participation_slots SET current_attempt_id=NULL WHERE slot_id=? AND current_attempt_id=?")) {
                        String title=queryForObject("SELECT a.title FROM activities a JOIN participation_slots s ON a.activity_id=s.activity_id WHERE s.slot_id=?",String.class,args[0]);
                        if ("WD_FAIL_POINTER".equals(title)) execute("INSERT INTO nonexistent_withdrawal_failure VALUES (1)");
                    }
                    return changed;
                }
            };
        }
        @Bean @Primary CommandReceipts withdrawalReceipts(JdbcTemplate jdbc,ObjectMapper json,WithdrawalProbe probe) {
            return new CommandReceipts(jdbc,json) {
                @Override public void insert(String actor,String key,String digest,String target,int status,Map<String,Object> data) {
                    assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
                    if (!(data.get("attempt") instanceof Map<?,?> a)||!"WITHDRAWN".equals(a.get("state"))) { super.insert(actor,key,digest,target,status,data); return; }
                    String title=jdbc.queryForObject("SELECT title FROM activities WHERE activity_id=?",String.class,target);
                    if ("WD_COLLISION".equals(title)) { probe.collisions.incrementAndGet(); try { probe.collision.await(5,TimeUnit.SECONDS); } catch (Exception e) { throw new IllegalStateException(e); } }
                    super.insert(actor,key,digest,target,status,data);
                    if ("WD_FAIL_RECEIPT".equals(title)) jdbc.execute("INSERT INTO nonexistent_withdrawal_failure VALUES (1)");
                    if ("WD_SLOW".equals(title)) {
                        probe.slow.incrementAndGet(); long remaining=jdbc.queryForObject("SELECT TIMESTAMPDIFF(MICROSECOND,UTC_TIMESTAMP(6),starts_at) FROM activities WHERE activity_id=?",Long.class,target);
                        try { Thread.sleep(Math.max(0,remaining/1000)+150); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
                    }
                }
            };
        }
    }
}
