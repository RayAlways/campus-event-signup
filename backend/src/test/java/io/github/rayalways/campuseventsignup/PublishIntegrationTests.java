package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.activity.*;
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
@Import(PublishIntegrationTests.PublicationFixture.class)
class PublishIntegrationTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired PublicationProbe probe;
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties){RegistrationIntegrationTests.database(properties);}

    @Test void allFourIndependentCombinationsPublishSameIdAndExposeOnlyPublicFields()throws Exception {
        Browser actor=account(), anonymous=new Browser();
        for(String mode:List.of("FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED"))for(String policy:List.of("FREE","APPROVAL_REQUIRED")){
            var f=fields();f.put("enrollmentMode",mode);f.put("exitPolicy",policy);var draft=data(actor.save(null,key(),f));String id=id(draft);
            error(anonymous.get(publicPath(id)),404,"NOT_FOUND");
            Instant before=now();var response=actor.publish(id,key(),version(draft));assertEquals(200,response.statusCode());var published=data(response);
            assertEquals(id,id(published));assertEquals("PUBLISHED",published.get("status").asText());assertEquals("2",published.get("configVersion").asText());
            assertEquals(mode,published.get("enrollmentMode").asText());assertEquals(policy,published.get("exitPolicy").asText());
            assertFalse(Instant.parse(published.get("publishedAt").asText()).isBefore(before));assertFalse(Instant.parse(published.get("publishedAt").asText()).isAfter(now()));
            var publicData=data(anonymous.get(publicPath(id)));assertEquals(withoutReadTime(published),withoutReadTime(publicData));
            Set<String> allowed=new HashSet<>(DraftFields.NAMES);allowed.addAll(List.of("activityId","status","configVersion","publishedAt","organizer","registrationPhase","hasStarted","hasEnded","detailUrl","serverTime","confirmedCount","availableSeats","announcement"));
            assertEquals(allowed,publicData.propertyNames());assertEquals(Set.of("displayName"),publicData.get("organizer").propertyNames());
            assertTrue(publicData.get("announcement").isNull());
            assertEquals("公开昵称",publicData.get("organizer").get("displayName").asText());assertFalse(publicData.toString().contains(actor.username));
            assertEquals("/activities/"+id,publicData.get("detailUrl").asText());assertTrue(publicData.get("hasEnded").isNull());
            error(actor.get(draftPath(id)),404,"NOT_FOUND");error(actor.save(id,key(),edit(draft)),409,"STATE_CONFLICT");
        }
        assertEquals(0,data(actor.get("/api/me/activity-drafts")).get("items").size());
        assertEquals(Set.of("users","activities","command_receipts","participation_slots","registration_attempts",
            "flyway_schema_history","exit_requests","activity_changes","notifications"),new HashSet<>(jdbc.queryForList("SHOW TABLES",String.class)));
    }
    @Test void everyMissingRequiredFieldIsAFieldErrorAndLeavesTheDraftUntouched()throws Exception {
        Browser actor=account();
        for(String field:DraftFields.NAMES){if(field.equals("endsAt"))continue;
            var f=fields();f.put(field,null);var draft=data(actor.save(null,key(),f));String id=id(draft), k=key();
            var response=actor.publish(id,k,version(draft));error(response,400,"VALIDATION_ERROR");
            assertTrue(json.readTree(response.body()).get("error").get("details").get("fields").has(field));
            assertEquals(draft,data(actor.get(draftPath(id))));assertNull(publishedAt(id));assertEquals(0,receiptCount(actor.actor,k));
        }
    }
    @Test void expiredDraftsStayEditableAndOpenOrFutureRegistrationCanPublish()throws Exception {
        Browser actor=account();Instant time=now();
        for(boolean alreadyStarted:List.of(false,true)){
            var f=fields();f.put("registrationOpensAt",time.minusSeconds(7200).toString());f.put("registrationClosesAt",time.minusSeconds(1).toString());
            f.put("startsAt",alreadyStarted?time.minusMillis(100).toString():time.plusSeconds(60).toString());
            var draft=data(actor.save(null,key(),f));String id=id(draft);error(actor.publish(id,key(),version(draft)),409,"REGISTRATION_CLOSED");
            var recovered=edit(draft);recovered.putAll(fields());assertEquals(200,actor.save(id,key(),recovered).statusCode());
        }
        var future=fields();future.put("registrationOpensAt",time.plusSeconds(600).toString());future.put("startsAt",future.get("registrationClosesAt"));
        var draft=data(actor.save(null,key(),future));assertEquals("NOT_OPEN",data(actor.publish(id(draft),key(),version(draft))).get("registrationPhase").asText());
        var open=data(actor.save(null,key(),fields()));assertEquals("OPEN",data(actor.publish(id(open),key(),version(open))).get("registrationPhase").asText());
    }
    @Test void publicationRequiresOwnerSessionAndCsrfAndAcceptsOnlyControlFields()throws Exception {
        Browser actor=account(), other=account(), anonymous=new Browser();var draft=data(actor.save(null,key(),fields()));String id=id(draft);
        error(other.publish(id,key(),version(draft)),404,"NOT_FOUND");anonymous.csrf();error(anonymous.publish(id,key(),version(draft)),401,"UNAUTHENTICATED");
        for(String token:Arrays.asList(null,"forged")){actor.token=token;error(actor.publish(id,key(),version(draft)),403,"CSRF_INVALID");}
        actor.csrf();for(String field:List.of("ownerId","status","title","enrollmentMode")){
            var input=new LinkedHashMap<>(version(draft));input.put(field,"forged");error(actor.publish(id,key(),input),400,"VALIDATION_ERROR");
        }
        error(actor.publish(id,null,version(draft)),400,"VALIDATION_ERROR");error(actor.publish(id,key(),Map.of("expectedConfigVersion",1)),400,"VALIDATION_ERROR");
        assertEquals(draft,data(actor.get(draftPath(id))));error(anonymous.get(publicPath("9223372036854775807")),404,"NOT_FOUND");
    }
    @Test void successfulReceiptReplaysBeforeNewStateAndDeadlineChecks()throws Exception {
        Browser actor=account();var draft=data(actor.save(null,key(),fields()));String id=id(draft), k=key();var payload=version(draft);
        var first=actor.publish(id,k,payload);assertEquals(200,first.statusCode());
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",id);
        var again=actor.publish(id,k,payload);assertEquals(200,again.statusCode());assertEquals(data(first),data(again));assertEquals("true",again.headers().firstValue("Idempotency-Replayed").orElseThrow());
        error(actor.publish(id,k,Map.of("expectedConfigVersion","2")),409,"IDEMPOTENCY_CONFLICT");error(actor.publish(id,key(),payload),409,"STATE_CONFLICT");
        assertEquals(1,receiptCount(actor.actor,k));assertEquals("2",jdbc.queryForObject("SELECT config_version FROM activities WHERE activity_id=?",String.class,id));
    }
    @Test void savedVersionAndCommandKindArePartOfThePublicationIntent()throws Exception {
        Browser actor=account();String createKey=key();var draft=data(actor.save(null,createKey,fields()));String id=id(draft);
        error(actor.publish(id,createKey,version(draft)),409,"IDEMPOTENCY_CONFLICT");var update=edit(draft);update.put("title","已修改");
        assertEquals(200,actor.save(id,key(),update).statusCode());error(actor.publish(id,key(),version(draft)),409,"STATE_CONFLICT");
        assertEquals(200,actor.publish(id,key(),Map.of("expectedConfigVersion","2")).statusCode());
    }
    @Test void concurrentPublishRetriesAndDifferentKeysCannotPublishTwice()throws Exception {
        Browser actor=account();var first=data(actor.save(null,key(),fields()));String k=key();
        var same=parallel(()->actor.publish(id(first),k,version(first)),()->actor.publish(id(first),k,version(first)));
        assertEquals(List.of(200,200),same.stream().map(HttpResponse::statusCode).sorted().toList());assertEquals(data(same.get(0)),data(same.get(1)));
        var next=data(actor.save(null,key(),fields()));var distinct=parallel(()->actor.publish(id(next),key(),version(next)),()->actor.publish(id(next),key(),version(next)));
        assertEquals(List.of(200,409),distinct.stream().map(HttpResponse::statusCode).sorted().toList());
        assertEquals("2",data(actor.get(publicPath(id(next)))).get("configVersion").asText());
    }
    @Test void savingAndPublishingShareOneRootLockAndCannotOverwriteEachOther()throws Exception {
        Browser actor=account();var draft=data(actor.save(null,key(),fields()));String id=id(draft);var edit=edit(draft);edit.put("title","并发保存");
        var results=parallel(()->actor.publish(id,key(),version(draft)),()->actor.save(id,key(),edit));
        assertEquals(List.of(200,409),results.stream().map(HttpResponse::statusCode).sorted().toList());
        var row=jdbc.queryForMap("SELECT status,config_version FROM activities WHERE activity_id=?",id);assertEquals(2L,((Number)row.get("config_version")).longValue());
        assertEquals(results.get(0).statusCode()==200?"PUBLISHED":"DRAFT",row.get("status"));
    }
    @Test void crossActivitySameKeyCollisionRollsBackTheLosingPublication()throws Exception {
        Browser actor=account();var a=data(actor.save(null,key(),fields()));var b=data(actor.save(null,key(),fields()));String k=key();
        var results=parallel(()->actor.publish(id(a),k,version(a)),()->actor.publish(id(b),k,version(b)));
        assertEquals(List.of(200,409),results.stream().map(HttpResponse::statusCode).sorted().toList());
        String loser=results.get(0).statusCode()==200?id(b):id(a);
        assertEquals("1",data(actor.get(draftPath(loser))).get("configVersion").asText());assertNull(publishedAt(loser));assertEquals(1,receiptCount(actor.actor,k));
    }
    @Test void waitingForTheRootAcrossDeadlineRechecksRealDatabaseTime()throws Exception {
        Browser actor=account();var draft=data(actor.save(null,key(),fields()));String id=id(draft), k=key();
        // Set the boundary before acquiring the lock so the publishing connection observes the committed time.
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)+INTERVAL 1 SECOND WHERE activity_id=?",id);
        try(var connection=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
            connection.setAutoCommit(false);
            try(var lock=connection.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){
                lock.setString(1,id);try(var rows=lock.executeQuery()){assertTrue(rows.next());}
                var pending=pool.submit(()->actor.publish(id,k,version(draft)));Thread.sleep(1200);assertFalse(pending.isDone());connection.rollback();
                error(pending.get(10,TimeUnit.SECONDS),409,"REGISTRATION_CLOSED");
            }finally{connection.rollback();}
        }
        assertEquals("DRAFT",data(actor.get(draftPath(id))).get("status").asText());assertNull(publishedAt(id));assertEquals(0,receiptCount(actor.actor,k));
    }
    @Test void finalDeadlineCheckRollsBackAWriteThatCrossedDuringReceiptInsert()throws Exception {
        Browser actor=account();var f=fields();f.put("title","SLOW_PUBLISH");var draft=data(actor.save(null,key(),f));String id=id(draft),k=key();
        jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)+INTERVAL 1 SECOND WHERE activity_id=?",id);
        int expectedDelays=probe.delays.get()+1;
        error(actor.publish(id,k,version(draft)),409,"REGISTRATION_CLOSED");assertEquals(expectedDelays,probe.delays.get());assertNull(publishedAt(id));assertEquals(0,receiptCount(actor.actor,k));
        assertEquals("1",data(actor.get(draftPath(id))).get("configVersion").asText());
    }
    @Test void sqlFailureAndActualLockTimeoutLeaveNoPartialPublicationAndOriginalKeyCanRetry()throws Exception {
        Browser actor=account();var f=fields();f.put("title","FAIL_PUBLISH");var draft=data(actor.save(null,key(),f));String id=id(draft),k=key();
        error(actor.publish(id,k,version(draft)),503,"RETRYABLE_FAILURE");assertEquals(draft,data(actor.get(draftPath(id))));assertNull(publishedAt(id));assertEquals(0,receiptCount(actor.actor,k));
        var edit=edit(draft);edit.put("title","已恢复");var recovered=data(actor.save(id,key(),edit));
        try(var connection=Objects.requireNonNull(jdbc.getDataSource()).getConnection()){
            connection.setAutoCommit(false);try(var lock=connection.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){
                lock.setString(1,id);try(var rows=lock.executeQuery()){assertTrue(rows.next());}
                error(actor.publish(id,k,version(recovered)),503,"RETRYABLE_FAILURE");
            }finally{connection.rollback();}
        }
        assertNull(publishedAt(id));assertEquals(0,receiptCount(actor.actor,k));assertEquals(200,actor.publish(id,k,version(recovered)).statusCode());
    }
    JsonNode withoutReadTime(JsonNode node){var copy=(tools.jackson.databind.node.ObjectNode)node.deepCopy();copy.remove("serverTime");return copy;}
    Instant now(){return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));}
    String publishedAt(String id){return jdbc.queryForObject("SELECT published_at FROM activities WHERE activity_id=?",String.class,id);}
    int receiptCount(String actor,String k){return jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE actor_id=? AND command_key=?",Integer.class,actor,k);}
    String key(){return UUID.randomUUID().toString();}String id(JsonNode d){return d.get("activityId").asText();}
    String publicPath(String id){return "/api/activities/"+id;}String draftPath(String id){return publicPath(id)+"/draft";}
    Map<String,Object> version(JsonNode d){return Map.of("expectedConfigVersion",d.get("configVersion").asText());}
    Map<String,Object> fields(){Instant t=now();Map<String,Object> f=new LinkedHashMap<>();f.put("title","中文活动🌱");f.put("description","纯文本<script>window.bad=1</script>");f.put("location","教室一");f.put("capacity",20);f.put("enrollmentMode","FIRST_COME_FIRST_SERVED");f.put("exitPolicy","APPROVAL_REQUIRED");f.put("registrationOpensAt",t.minusSeconds(60).toString());f.put("registrationClosesAt",t.plusSeconds(3600).toString());f.put("startsAt",t.plusSeconds(7200).toString());f.put("endsAt",null);return f;}
    Map<String,Object> edit(JsonNode d){Map<String,Object> f=new LinkedHashMap<>();for(String name:DraftFields.NAMES)f.put(name,json.convertValue(d.get(name),Object.class));f.putAll(version(d));return f;}
    JsonNode data(HttpResponse<String> response){return json.readTree(response.body()).get("data");}
    void error(HttpResponse<String> r,int status,String code){assertEquals(status,r.statusCode());assertEquals(code,json.readTree(r.body()).get("error").get("code").asText());}
    List<HttpResponse<String>> parallel(Callable<HttpResponse<String>> a,Callable<HttpResponse<String>> b)throws Exception{
        try(var pool=Executors.newFixedThreadPool(2)){CountDownLatch start=new CountDownLatch(1);var one=pool.submit(()->{start.await();return a.call();});var two=pool.submit(()->{start.await();return b.call();});start.countDown();return List.of(one.get(15,TimeUnit.SECONDS),two.get(15,TimeUnit.SECONDS));}
    }
    Browser account()throws Exception{Browser b=new Browser();b.csrf();b.username="publish_"+key().replace("-","").substring(0,16);var response=b.send("POST","/api/auth/register",null,json.writeValueAsString(Map.of("username",b.username,"nickname","公开昵称","password","publication-test-password")));assertEquals(201,response.statusCode());b.actor=data(response).get("userId").asText();assertEquals(200,b.send("POST","/api/auth/login",null,"username="+b.username+"&password=publication-test-password").statusCode());b.csrf();return b;}
    class Browser{
        String token,actor,username;HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build();
        HttpResponse<String> get(String path)throws Exception{return send("GET",path,null,null);}void csrf()throws Exception{var response=get("/api/auth/csrf");assertEquals(200,response.statusCode());token=data(response).get("token").asText();}
        HttpResponse<String> save(String id,String key,Map<String,Object> body)throws Exception{return send(id==null?"POST":"PUT",id==null?"/api/activities/drafts":draftPath(id),key,json.writeValueAsString(body));}
        HttpResponse<String> publish(String id,String key,Map<String,Object> body)throws Exception{return send("POST",publicPath(id)+"/publish",key,json.writeValueAsString(body));}
        HttpResponse<String> send(String method,String path,String key,String body)throws Exception{var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));if(!method.equals("GET")){if(token!=null)request.header("X-CSRF-TOKEN",token);request.header("Content-Type",path.equals("/api/auth/login")?"application/x-www-form-urlencoded":"application/json");}if(key!=null)request.header("Idempotency-Key",key);return client.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());}
    }
    static class PublicationProbe { final java.util.concurrent.atomic.AtomicInteger delays=new java.util.concurrent.atomic.AtomicInteger(); }
    @TestConfiguration static class PublicationFixture{
        @Bean PublicationProbe publicationProbe(){return new PublicationProbe();}
        @Bean @Primary CommandReceipts publicationReceipts(JdbcTemplate jdbc,ObjectMapper json,PublicationProbe probe){return new CommandReceipts(jdbc,json){
            @Override public void insert(String actor,String key,String digest,String target,int status,Map<String,Object> data){
                assertTrue(TransactionSynchronizationManager.isActualTransactionActive());super.insert(actor,key,digest,target,status,data);
                if(!"PUBLISHED".equals(data.get("status")))return;
                if("FAIL_PUBLISH".equals(data.get("title")))jdbc.execute("INSERT INTO nonexistent_story_1_4_failure VALUES (1)");
                if("SLOW_PUBLISH".equals(data.get("title"))){
                    probe.delays.incrementAndGet();
                    long remaining=jdbc.queryForObject("SELECT TIMESTAMPDIFF(MICROSECOND,UTC_TIMESTAMP(6),registration_closes_at) FROM activities WHERE activity_id=?",Long.class,target);
                    try{Thread.sleep(Math.max(0,remaining/1000)+150);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
                }
            }
        };}
    }
}
