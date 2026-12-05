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

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="spring.datasource.hikari.connection-init-sql=SET SESSION innodb_lock_wait_timeout=2")
@Import(EnrollmentIntegrationTests.EnrollmentFixture.class)
class EnrollmentIntegrationTests {
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired ObjectMapper json;@Autowired EnrollmentProbe probe;
    @DynamicPropertySource static void database(DynamicPropertyRegistry p){RegistrationIntegrationTests.database(p);}
    @Test void ownerCanManuallyJoinAndCurrentStateComesFromTheDatabaseAfterStart()throws Exception{
        Browser owner=account();String id=publish(owner,"正常报名",2);var before=data(owner.get(privatePath(id)));assertFalse(before.get("hasParticipation").asBoolean());assertTrue(before.get("currentAttempt").isNull());
        String config=jdbc.queryForObject("SELECT config_version FROM activities WHERE activity_id=?",String.class,id);Instant first=now();var response=owner.join(id,key(),body());assertEquals(201,response.statusCode());var mutation=data(response);var attempt=mutation.get("attempt");
        assertEquals("CONFIRMED",attempt.get("state").asText());assertTrue(attempt.get("attemptId").isTextual());assertEquals("1",attempt.get("version").asText());assertEquals("1",attempt.get("applicationSeq").asText());assertTrue(attempt.get("pendingExitRequestId").isNull());
        assertFalse(Instant.parse(attempt.get("submittedAt").asText()).isBefore(first));assertFalse(Instant.parse(attempt.get("submittedAt").asText()).isAfter(now()));
        assertEquals(Set.of("attemptId","activityId","state","submittedAt","applicationSeq","version","pendingExitRequestId","isCurrent"),attempt.propertyNames());
        var current=data(owner.get(privatePath(id)));assertEquals(attempt,current.get("currentAttempt"));assertTrue(current.get("hasParticipation").asBoolean());assertEquals("FREE",current.get("exitPolicy").asText());
        assertEquals(attempt.get("attemptId").asText(),jdbc.queryForObject("SELECT current_attempt_id FROM participation_slots WHERE activity_id=? AND user_id=?",String.class,id,owner.actor));
        var publicData=data(owner.get(publicPath(id)));assertEquals(1,publicData.get("confirmedCount").asInt());assertEquals(1,publicData.get("availableSeats").asInt());assertEquals(config,publicData.get("configVersion").asText());
        jdbc.update("UPDATE activities SET starts_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND,registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 2 SECOND WHERE activity_id=?",id);
        var started=data(owner.get(privatePath(id)));assertTrue(started.get("hasParticipation").asBoolean());assertTrue(started.get("processingClosed").asBoolean());assertEquals(attempt,started.get("currentAttempt"));
    }
    @Test void freshRequestsRespectModeTimeVisibilityAndRejectForgedControlFields()throws Exception{
        Browser owner=account(),actor=account();String id=publish(owner,"条件校验",3);
        jdbc.update("UPDATE activities SET registration_opens_at=UTC_TIMESTAMP(6)+INTERVAL 1 MINUTE WHERE activity_id=?",id);error(actor.join(id,key(),body()),409,"REGISTRATION_NOT_OPEN");
        jdbc.update("UPDATE activities SET registration_opens_at=UTC_TIMESTAMP(6)-INTERVAL 1 MINUTE,registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",id);error(actor.join(id,key(),body()),409,"REGISTRATION_CLOSED");
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)+INTERVAL 1 HOUR,registration_closed_at=UTC_TIMESTAMP(6) WHERE activity_id=?",id);error(actor.join(id,key(),body()),409,"REGISTRATION_CLOSED");
        jdbc.update("UPDATE activities SET registration_closed_at=NULL,enrollment_mode='APPROVAL_REQUIRED' WHERE activity_id=?",id);error(actor.join(id,key(),body()),409,"STATE_CONFLICT");error(actor.join(id,key(),Map.of("expectedEnrollmentMode","APPROVAL_REQUIRED")),409,"STATE_CONFLICT");
        jdbc.update("UPDATE activities SET enrollment_mode='FIRST_COME_FIRST_SERVED' WHERE activity_id=?",id);
        for(String field:List.of("userId","actorId","state","submittedAt","applicationSeq")){var bad=new LinkedHashMap<>(body());bad.put(field,"forged");error(actor.join(id,key(),bad),400,"VALIDATION_ERROR");}
        error(actor.join(id,null,body()),400,"VALIDATION_ERROR");error(actor.join(id,key(),Map.of()),400,"VALIDATION_ERROR");error(actor.join(id,key(),Map.of("expectedEnrollmentMode","OTHER")),400,"VALIDATION_ERROR");
        error(actor.get(privatePath(id)+"?userId="+owner.actor),400,"VALIDATION_ERROR");String draft=createDraft(owner,"私有目标",3);error(actor.join(draft,key(),body()),404,"NOT_FOUND");error(actor.join("9223372036854775807",key(),body()),404,"NOT_FOUND");assertEquals(0,count(id));
    }
    @Test void exactOpeningIsAllowedAndClosingOrStartedInstantIsRejected(){
        Instant open=Instant.parse("2026-12-05T00:00:00Z"),close=open.plusSeconds(10);
        assertDoesNotThrow(()->EnrollmentService.validateTime(open,open,close,close,null));
        assertEquals("REGISTRATION_NOT_OPEN",assertThrows(ApiFailure.class,()->EnrollmentService.validateTime(open.minusNanos(1),open,close,close,null)).code);
        assertEquals("REGISTRATION_CLOSED",assertThrows(ApiFailure.class,()->EnrollmentService.validateTime(close,open,close,close,null)).code);
        assertEquals("REGISTRATION_CLOSED",assertThrows(ApiFailure.class,()->EnrollmentService.validateTime(open,open,close,close,open.minusSeconds(1))).code);
    }
    @Test void samePersonRacesAndIdenticalReceiptReplaysNeverUseTwoSeats()throws Exception{
        Browser owner=account(),actor=account();String id=publish(owner,"同人竞争",3);
        var distinct=parallel(List.of(()->actor.join(id,key(),body()),()->actor.join(id,key(),body())));assertEquals(List.of(201,409),distinct.stream().map(HttpResponse::statusCode).sorted().toList());
        error(distinct.stream().filter(r->r.statusCode()==409).findFirst().orElseThrow(),409,"ALREADY_PARTICIPATING");assertEquals(1,count(id));assertEquals(1,slots(id));
        String next=publish(owner,"原键重试",3),k=key();var same=parallel(List.of(()->actor.join(next,k,body()),()->actor.join(next,k,body())));for(var r:same)assertEquals(201,r.statusCode());assertEquals(data(same.get(0)),data(same.get(1)));assertEquals(1,count(next));
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",next);
        var explicitNull=new LinkedHashMap<>(body());explicitNull.put("expectedPreviousAttemptId",null);var replay=actor.join(next,k,explicitNull);
        assertEquals(201,replay.statusCode());assertEquals(data(same.get(0)),data(replay));assertEquals("true",replay.headers().firstValue("Idempotency-Replayed").orElseThrow());
        error(actor.join(next,k,Map.of("expectedEnrollmentMode","APPROVAL_REQUIRED")),409,"IDEMPOTENCY_CONFLICT");error(actor.join(next,key(),body()),409,"ALREADY_PARTICIPATING");assertTrue(data(actor.get(privatePath(next))).get("hasParticipation").asBoolean());
    }
    @Test void crossActivityKeyCollisionRollsBackAllLosingObjectsAndSequence()throws Exception{
        Browser owner=account(),actor=account();String a=publish(owner,"跨活动一",2),b=publish(owner,"跨活动二",2),k=key();
        var results=parallel(List.of(()->actor.join(a,k,body()),()->actor.join(b,k,body())));assertEquals(List.of(201,409),results.stream().map(HttpResponse::statusCode).sorted().toList());
        String loser=results.get(0).statusCode()==201?b:a;error(results.stream().filter(r->r.statusCode()==409).findFirst().orElseThrow(),409,"IDEMPOTENCY_CONFLICT");
        assertEquals(0,count(loser));assertEquals(0,slots(loser));assertEquals(1,receipt(actor.actor,k));assertFalse(data(actor.get(privatePath(loser))).get("hasParticipation").asBoolean());
        var retry=actor.join(loser,key(),body());assertEquals(201,retry.statusCode());assertEquals("1",data(retry).get("attempt").get("applicationSeq").asText());
    }
    @Test void lastSeatTenUsersAcrossThreeRealHttpRoundsNeverOversells()throws Exception{
        Browser owner=account();List<Browser> actors=new ArrayList<>();for(int i=0;i<10;i++)actors.add(account());List<Map<String,Object>> rounds=new ArrayList<>();
        for(int round=1;round<=3;round++){
            String id=publish(owner,"最后一席_"+round,1);List<Callable<HttpResponse<String>>> calls=new ArrayList<>();for(Browser actor:actors)calls.add(()->actor.join(id,key(),body()));var results=parallel(calls);
            long success=results.stream().filter(r->r.statusCode()==201).count();assertEquals(1,success);for(var r:results)if(r.statusCode()!=201)error(r,409,"CAPACITY_FULL");
            assertEquals(1,count(id));assertEquals(1,slots(id));var pub=data(owner.get(publicPath(id)));assertEquals(0,pub.get("availableSeats").asInt());assertEquals(1,pub.get("confirmedCount").asInt());
            rounds.add(Map.of("round",round,"requests",10,"created",success,"capacityFull",9,"persistedConfirmed",count(id),"persistedSlots",slots(id)));
        }
        Path output=Path.of(Objects.requireNonNull(System.getenv("CAMPUS_LOCAL_ROOT")),"run","story-2-1-races.json");Files.createDirectories(output.getParent());
        Files.writeString(output,json.writeValueAsString(Map.of("database","campus_event_test","engine",jdbc.queryForObject("SELECT VERSION()",String.class),"java",System.getProperty("java.version"),"rounds",rounds,"scope","Story2.1 10 requests x 3 rounds; not A-6 50 x 20 or complete NFR-01")));
    }
    @Test void fullCapacityCreatesNoFailedSlotAttemptOrReceipt()throws Exception{
        Browser owner=account(),actor=account();String id=publish(owner,"满额失败",1);assertEquals(201,owner.join(id,key(),body()).statusCode());String k=key();error(actor.join(id,k,body()),409,"CAPACITY_FULL");
        assertEquals(1,count(id));assertEquals(1,slots(id));assertEquals(0,receipt(actor.actor,k));assertTrue(data(actor.get(privatePath(id))).get("currentAttempt").isNull());
    }
    @Test void sqlFailureAndLockTimeoutRollBackPointersAttemptsAndReceipt()throws Exception{
        Browser owner=account(),actor=account();String id=publish(owner,"ENROLL_FAIL",2),k=key();error(actor.join(id,k,body()),503,"RETRYABLE_FAILURE");assertEquals(0,count(id));assertEquals(0,slots(id));assertEquals(0,receipt(actor.actor,k));
        jdbc.update("UPDATE activities SET title='recovered' WHERE activity_id=?",id);var retry=actor.join(id,k,body());assertEquals(201,retry.statusCode());assertEquals("1",data(retry).get("attempt").get("applicationSeq").asText());
        String locked=publish(owner,"锁超时",2),lockKey=key();try(var connection=Objects.requireNonNull(jdbc.getDataSource()).getConnection()){
            connection.setAutoCommit(false);try(var statement=connection.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){statement.setString(1,locked);try(var r=statement.executeQuery()){assertTrue(r.next());}error(actor.join(locked,lockKey,body()),503,"RETRYABLE_FAILURE");}finally{connection.rollback();}
        }
        assertEquals(0,count(locked));assertEquals(0,slots(locked));assertEquals(0,receipt(actor.actor,lockKey));assertEquals(201,actor.join(locked,lockKey,body()).statusCode());
    }
    @Test void lockWaitAndSlowReceiptCrossingDeadlineRollBackTheWholeCommand()throws Exception{
        Browser owner=account(),actor=account();String id=publish(owner,"等待跨截止",2),k=key();jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)+INTERVAL 1 SECOND WHERE activity_id=?",id);
        try(var connection=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
            connection.setAutoCommit(false);try(var statement=connection.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){statement.setString(1,id);try(var r=statement.executeQuery()){assertTrue(r.next());}
                var pending=pool.submit(()->actor.join(id,k,body()));Thread.sleep(1200);assertFalse(pending.isDone());connection.rollback();error(pending.get(10,TimeUnit.SECONDS),409,"REGISTRATION_CLOSED");}finally{connection.rollback();}
        }
        assertEquals(0,count(id));assertEquals(0,slots(id));assertEquals(0,receipt(actor.actor,k));String slow=publish(owner,"ENROLL_SLOW",2),slowKey=key();
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)+INTERVAL 1 SECOND WHERE activity_id=?",slow);int before=probe.slow.get();
        error(actor.join(slow,slowKey,body()),409,"REGISTRATION_CLOSED");assertEquals(before+1,probe.slow.get());assertEquals(0,count(slow));assertEquals(0,slots(slow));assertEquals(0,receipt(actor.actor,slowKey));
    }
    @Test void sessionIsolationAndCsrfRemainEffectiveForPersonalEndpoints()throws Exception{
        Browser owner=account(),a=account(),b=account(),anon=new Browser();String id=publish(owner,"权限",3);assertEquals(201,a.join(id,key(),body()).statusCode());
        assertTrue(data(b.get(privatePath(id))).get("currentAttempt").isNull());error(anon.get(privatePath(id)),401,"UNAUTHENTICATED");anon.csrf();error(anon.join(id,key(),body()),401,"UNAUTHENTICATED");
        String token=b.token;for(String invalid:Arrays.asList(null,"forged")){b.token=invalid;error(b.join(id,key(),body()),403,"CSRF_INVALID");}b.token=token;
        assertEquals(1,count(id));assertEquals(200,anon.get(publicPath(id)).statusCode());assertFalse(a.get(privatePath(id)).body().contains(owner.username));
    }
    @Test void unsupportedHistoryAndOldQueueCannotBeOverwrittenOrBypassed()throws Exception{
        Browser owner=account(),actor=account();String id=publish(owner,"历史保护",3);long attempt=fixtureAttempt(id,actor.actor,"EXITED",false);
        var state=data(actor.get(privatePath(id)));assertTrue(state.get("currentAttempt").isNull());assertEquals("EXITED",state.get("latestAttempt").get("state").asText());
        error(actor.join(id,key(),body()),409,"STATE_CONFLICT");error(actor.join(id,key(),Map.of("expectedEnrollmentMode","FIRST_COME_FIRST_SERVED","expectedPreviousAttemptId",Long.toString(attempt))),409,"STATE_CONFLICT");
        String queue=publish(owner,"不插队",3);fixtureAttempt(queue,owner.actor,"WAITLISTED",true);error(actor.join(queue,key(),body()),409,"STATE_CONFLICT");assertEquals(0,count(queue));assertEquals(1,slots(queue));
    }
    long fixtureAttempt(String id,String actor,String state,boolean current){jdbc.update("INSERT INTO participation_slots(activity_id,user_id) VALUES (?,?)",id,actor);long slot=jdbc.queryForObject("SELECT slot_id FROM participation_slots WHERE activity_id=? AND user_id=?",Long.class,id,actor);jdbc.update("INSERT INTO registration_attempts(activity_id,slot_id,state,submitted_at,application_seq) VALUES (?,?,?,UTC_TIMESTAMP(6),1)",id,slot,state);long attempt=jdbc.queryForObject("SELECT attempt_id FROM registration_attempts WHERE slot_id=?",Long.class,slot);if(current)jdbc.update("UPDATE participation_slots SET current_attempt_id=? WHERE slot_id=?",attempt,slot);return attempt;}
    List<HttpResponse<String>> parallel(List<Callable<HttpResponse<String>>> calls)throws Exception{try(var pool=Executors.newFixedThreadPool(calls.size())){CountDownLatch start=new CountDownLatch(1);List<Future<HttpResponse<String>>> tasks=new ArrayList<>();for(var call:calls)tasks.add(pool.submit(()->{start.await();return call.call();}));start.countDown();List<HttpResponse<String>> results=new ArrayList<>();for(var task:tasks)results.add(task.get(15,TimeUnit.SECONDS));return results;}}
    Map<String,Object> body(){return Map.of("expectedEnrollmentMode","FIRST_COME_FIRST_SERVED");}
    String key(){return UUID.randomUUID().toString();}String publicPath(String id){return "/api/activities/"+id;}String privatePath(String id){return publicPath(id)+"/my-participation";}
    int count(String id){return jdbc.queryForObject("SELECT COUNT(*) FROM registration_attempts WHERE activity_id=? AND state='CONFIRMED'",Integer.class,id);}int slots(String id){return jdbc.queryForObject("SELECT COUNT(*) FROM participation_slots WHERE activity_id=?",Integer.class,id);}int receipt(String actor,String key){return jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE actor_id=? AND command_key=?",Integer.class,actor,key);}
    Instant now(){return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));}
    JsonNode data(HttpResponse<String> r){return json.readTree(r.body()).get("data");}void error(HttpResponse<String> r,int status,String code){assertEquals(status,r.statusCode());assertEquals(code,json.readTree(r.body()).get("error").get("code").asText());}
    String createDraft(Browser owner,String title,int capacity)throws Exception{Instant t=now();var f=new LinkedHashMap<String,Object>();f.put("title",title);f.put("description","报名真实验证");f.put("location","校园教室");f.put("capacity",capacity);f.put("enrollmentMode","FIRST_COME_FIRST_SERVED");f.put("exitPolicy","FREE");f.put("registrationOpensAt",t.minusSeconds(60).toString());f.put("registrationClosesAt",t.plusSeconds(3600).toString());f.put("startsAt",t.plusSeconds(7200).toString());var r=owner.send("POST","/api/activities/drafts",key(),json.writeValueAsString(f));assertEquals(201,r.statusCode());return data(r).get("activityId").asText();}
    String publish(Browser owner,String title,int capacity)throws Exception{String id=createDraft(owner,title,capacity);var r=owner.send("POST",publicPath(id)+"/publish",key(),json.writeValueAsString(Map.of("expectedConfigVersion","1")));assertEquals(200,r.statusCode());return id;}
    Browser account()throws Exception{Browser b=new Browser();b.csrf();b.username="enroll_"+key().replace("-","").substring(0,16);var r=b.send("POST","/api/auth/register",null,json.writeValueAsString(Map.of("username",b.username,"nickname","报名测试同学","password","enrollment-test-password")));assertEquals(201,r.statusCode());b.actor=data(r).get("userId").asText();assertEquals(200,b.send("POST","/api/auth/login",null,"username="+b.username+"&password=enrollment-test-password").statusCode());b.csrf();return b;}
    class Browser{String token,actor,username;HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build();HttpResponse<String> get(String path)throws Exception{return send("GET",path,null,null);}void csrf()throws Exception{var r=get("/api/auth/csrf");assertEquals(200,r.statusCode());token=data(r).get("token").asText();}HttpResponse<String> join(String id,String key,Map<String,Object> body)throws Exception{return send("POST",publicPath(id)+"/registrations",key,json.writeValueAsString(body));}
        HttpResponse<String> send(String method,String path,String key,String body)throws Exception{var r=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));if(!method.equals("GET")){if(token!=null)r.header("X-CSRF-TOKEN",token);r.header("Content-Type",path.equals("/api/auth/login")?"application/x-www-form-urlencoded":"application/json");}if(key!=null)r.header("Idempotency-Key",key);return client.send(r.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());}}
    static class EnrollmentProbe{final AtomicInteger slow=new AtomicInteger();}
    @TestConfiguration static class EnrollmentFixture{
        @Bean EnrollmentProbe enrollmentProbe(){return new EnrollmentProbe();}
        @Bean @Primary CommandReceipts enrollmentReceipts(JdbcTemplate jdbc,ObjectMapper json,EnrollmentProbe probe){return new CommandReceipts(jdbc,json){
            @Override public void insert(String actor,String key,String digest,String target,int status,Map<String,Object> data){assertTrue(TransactionSynchronizationManager.isActualTransactionActive());super.insert(actor,key,digest,target,status,data);if(!data.containsKey("attempt"))return;String title=jdbc.queryForObject("SELECT title FROM activities WHERE activity_id=?",String.class,target);
                if("ENROLL_FAIL".equals(title))jdbc.execute("INSERT INTO nonexistent_enrollment_failure VALUES (1)");if("ENROLL_SLOW".equals(title)){probe.slow.incrementAndGet();long remaining=jdbc.queryForObject("SELECT TIMESTAMPDIFF(MICROSECOND,UTC_TIMESTAMP(6),registration_closes_at) FROM activities WHERE activity_id=?",Long.class,target);try{Thread.sleep(Math.max(0,remaining/1000)+150);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}
            }};}
    }
}
