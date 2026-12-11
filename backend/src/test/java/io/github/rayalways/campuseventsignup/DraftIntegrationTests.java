package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.activity.CommandReceipts;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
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
    properties="spring.datasource.hikari.connection-init-sql=SET SESSION innodb_lock_wait_timeout=1")
@Import(DraftIntegrationTests.RollbackFixture.class)
class DraftIntegrationTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) { RegistrationIntegrationTests.database(properties); }

    @Test void emptyDraftIsPrivateNullableAndSameTitleDoesNotImposeUniqueness() throws Exception {
        Browser a=account(), b=account();
        assertEquals(0,data(a.get("/api/me/activity-drafts")).get("items").size());
        var first=a.save(null,key(),Map.of()); assertEquals(201,first.statusCode());
        var draft=data(first); String id=draft.get("activityId").asText();
        assertTrue(draft.get("activityId").isTextual()); assertEquals("1",draft.get("configVersion").asText());
        assertEquals("DRAFT",draft.get("status").asText());
        for(String field:fields().keySet()) assertTrue(draft.get(field).isNull(),field);
        assertEquals(draft,data(a.get(path(id))));
        assertTrue(first.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        var items=data(a.get("/api/me/activity-drafts")).get("items");assertEquals(1,items.size());assertTrue(items.get(0).get("title").isNull());
        assertEquals(0,data(b.get("/api/me/activity-drafts")).get("items").size());
        error(b.get(path(id)),404,"NOT_FOUND"); error(b.save(id,key(),edit(draft)),404,"NOT_FOUND");
        error(a.save(null,key(),Map.of("ownerId",b.actor)),400,"VALIDATION_ERROR");
        error(a.save(null,key(),Map.of("status","PUBLISHED")),400,"VALIDATION_ERROR");
        assertNotEquals(id,data(a.save(null,key(),Map.of())).get("activityId").asText());
        assertEquals(a.actor,jdbc.queryForObject("SELECT owner_id FROM activities WHERE activity_id=?",String.class,id));
    }
    @Test void anonymousAndCsrfCannotReadOrMutateDrafts() throws Exception {
        Browser a=account();var d=data(a.save(null,key(),Map.of("title","私密内容")));String id=d.get("activityId").asText();
        Browser anonymous=new Browser(); anonymous.csrf();
        error(anonymous.get(path(id)),401,"UNAUTHENTICATED");error(anonymous.get("/api/me/activity-drafts"),401,"UNAUTHENTICATED");
        error(anonymous.save(null,key(),Map.of()),401,"UNAUTHENTICATED");
        for(String bad:Arrays.asList(null,"forged")) {
            a.token=bad;error(a.save(id,key(),edit(d)),403,"CSRF_INVALID");
        }
        assertEquals(d,data(a.get(path(id))));
        a.csrf();assertEquals(200,a.send("POST","/api/auth/logout",null,"").statusCode());
        error(a.get(path(id)),401,"UNAUTHENTICATED");a.csrf();error(a.save(id,key(),edit(d)),401,"UNAUTHENTICATED");
    }
    @Test void fullFieldsUnicodeBeijingAndPastTimesRoundTripWithoutClosingDraft() throws Exception {
        Browser a=account();Map<String,Object> f=fields();
        f.put("title"," 　中文🌱活动  ");f.put("description","说明\n<script>window.bad=1</script>");f.put("location"," 教室一 ");f.put("capacity",2147483647);
        f.put("enrollmentMode","FIRST_COME_FIRST_SERVED");f.put("exitPolicy","APPROVAL_REQUIRED");
        f.put("registrationOpensAt","2020-01-01T08:00:00.123456+08:00");f.put("registrationClosesAt","2020-01-02T00:00:00Z");
        f.put("startsAt","2020-01-02T00:00:00Z");f.put("endsAt","2020-01-02T01:00:00Z");
        var d=data(a.save(null,key(),f));assertEquals("中文🌱活动",d.get("title").asText());assertEquals("教室一",d.get("location").asText());
        assertEquals(f.get("description"),d.get("description").asText());assertEquals("2020-01-01T00:00:00.123456Z",d.get("registrationOpensAt").asText());
        var update=edit(d);update.put("title","🌱".repeat(100));var saved=a.save(d.get("activityId").asText(),key(),update);assertEquals(200,saved.statusCode());
        assertEquals("2",data(saved).get("configVersion").asText());assertEquals("DRAFT",data(saved).get("status").asText());
    }
    @Test void invalidFieldsAndTimeCombinationsRejectEntireEditAndKeepVersion() throws Exception {
        Browser a=account();var d=data(a.save(null,key(),Map.of("title","原内容")));String id=d.get("activityId").asText();
        Map<String,List<Object>> bad=new LinkedHashMap<>();
        bad.put("title",List.of("🌱".repeat(101),42));bad.put("description",List.of("x".repeat(5001)));bad.put("location",List.of("地".repeat(201)));
        bad.put("capacity",List.of(0,-1,1.5,2147483648L,"2"));bad.put("enrollmentMode",List.of("OTHER"));bad.put("exitPolicy",List.of("OTHER"));
        bad.put("startsAt",List.of("2026-12-08T10:00","bad","0999-01-01T00:00:00Z"));
        for(var e:bad.entrySet()) for(var value:e.getValue()) { var f=edit(d);f.put(e.getKey(),value);error(a.save(id,key(),f),400,"VALIDATION_ERROR"); }
        for(var times:List.of(
            Map.of("registrationOpensAt","2020-01-02T00:00:00Z","registrationClosesAt","2020-01-02T00:00:00Z"),
            Map.of("registrationClosesAt","2020-01-03T00:00:00Z","startsAt","2020-01-02T00:00:00Z"),
            Map.of("startsAt","2020-01-02T00:00:00Z","endsAt","2020-01-02T00:00:00Z"))) {
            var f=edit(d);f.putAll(times);error(a.save(id,key(),f),400,"VALIDATION_ERROR");
        }
        error(a.save(id,key(),Map.of("title","partial","expectedConfigVersion","1")),400,"VALIDATION_ERROR");
        var numeric=edit(d);numeric.put("expectedConfigVersion",1);error(a.save(id,key(),numeric),400,"VALIDATION_ERROR");
        assertEquals(d,data(a.get(path(id))));
    }
    @Test void receiptsReplayOriginalResultsBeforeVersionChecksAndCanonicalizeTimes() throws Exception {
        Browser a=account();String createKey=key();var initial=Map.<String,Object>of("title"," 草稿 ","startsAt","2020-01-01T08:00:00+08:00");
        var created=a.save(null,createKey,initial);var draft=data(created);String id=draft.get("activityId").asText();
        var replay=a.save(null,createKey,Map.of("title","草稿","startsAt","2020-01-01T00:00:00Z"));
        assertEquals(201,replay.statusCode());assertEquals("true",replay.headers().firstValue("Idempotency-Replayed").orElseThrow());assertEquals(draft,data(replay));
        error(a.save(null,createKey,Map.of("title","different")),409,"IDEMPOTENCY_CONFLICT");
        var body=edit(draft);body.put("title","更新");String updateKey=key();var updated=a.save(id,updateKey,body);assertEquals(200,updated.statusCode());
        assertEquals(data(updated),data(a.save(id,updateKey,body)));error(a.save(id,key(),body),409,"STATE_CONFLICT");
        error(a.save(id,createKey,edit(data(updated))),409,"IDEMPOTENCY_CONFLICT");
        var noChange=a.save(id,key(),edit(data(updated)));assertFalse(data(noChange).get("changed").asBoolean());assertEquals("2",data(noChange).get("configVersion").asText());
        jdbc.update("UPDATE activities SET status='PUBLISHED' WHERE activity_id=?",id);
        assertEquals(data(updated),data(a.save(id,updateKey,body))); // Permission and receipt precede new-state checks.
        error(a.save(id,key(),edit(data(updated))),409,"STATE_CONFLICT");error(a.get(path(id)),404,"NOT_FOUND");
    }
    @Test void concurrentSameKeyCreationAndStaleEditsCommitOnlyOnce() throws Exception {
        Browser a=account();String k=key();
        List<HttpResponse<String>> creates=parallel(() -> a.save(null,k,Map.of("title","并发")),() -> a.save(null,k,Map.of("title","并发")));
        for(var response:creates)assertEquals(201,response.statusCode());assertEquals(data(creates.get(0)),data(creates.get(1)));
        var d=data(creates.get(0));String id=d.get("activityId").asText();
        var one=edit(d);one.put("title","一");var two=edit(d);two.put("title","二");
        var edits=parallel(() -> a.save(id,key(),one),() -> a.save(id,key(),two));
        assertEquals(List.of(200,409),edits.stream().map(HttpResponse::statusCode).sorted().toList());
        assertEquals("2",data(a.get(path(id))).get("configVersion").asText());
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE actor_id=? AND command_key=?",Integer.class,a.actor,k));
    }
    @Test void duplicateKeyAcrossActivityTransactionsRollsBackTheLosingEdit() throws Exception {
        Browser a=account();var first=data(a.save(null,key(),Map.of()));var second=data(a.save(null,key(),Map.of()));
        var f=edit(first);f.put("title","first");var s=edit(second);s.put("title","second");String k=key();
        var results=parallel(() -> a.save(first.get("activityId").asText(),k,f),() -> a.save(second.get("activityId").asText(),k,s));
        assertEquals(List.of(200,409),results.stream().map(HttpResponse::statusCode).sorted().toList());
        var versions=List.of(data(a.get(path(first.get("activityId").asText()))).get("configVersion").asText(),data(a.get(path(second.get("activityId").asText()))).get("configVersion").asText());
        assertEquals(1,versions.stream().filter("1"::equals).count());assertEquals(1,versions.stream().filter("2"::equals).count());
    }
    @Test void failureAfterReceiptInsertRollsBackBothBusinessAndReceipt() throws Exception {
        Browser a=account();String k=key();int before=count(a.actor);
        error(a.save(null,k,Map.of("title","ROLLBACK_TEST_CREATE")),503,"RETRYABLE_FAILURE");assertEquals(before,count(a.actor));assertEquals(0,receipts(a.actor,k));
        var d=data(a.save(null,k,Map.of("title","good")));String id=d.get("activityId").asText();String updateKey=key();var f=edit(d);f.put("title","ROLLBACK_TEST_EDIT");
        error(a.save(id,updateKey,f),503,"RETRYABLE_FAILURE");assertEquals(d,data(a.get(path(id))));assertEquals(0,receipts(a.actor,updateKey));
        f.put("title","recovered");assertEquals(200,a.save(id,updateKey,f).statusCode());
    }
    @Test void realLockTimeoutReturnsRetryableFailureWithoutPartialWrite() throws Exception {
        Browser a=account();var d=data(a.save(null,key(),Map.of("title","locked")));String id=d.get("activityId").asText();String k=key();
        var body=edit(d);body.put("title","after lock");
        try(var connection=Objects.requireNonNull(jdbc.getDataSource()).getConnection()) {
            connection.setAutoCommit(false);
            try(var lock=connection.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")) {
                lock.setString(1,id);try(var rows=lock.executeQuery()){assertTrue(rows.next());}
                error(a.save(id,k,body),503,"RETRYABLE_FAILURE");
            } finally { connection.rollback(); }
        }
        assertEquals(d,data(a.get(path(id))));assertEquals(0,receipts(a.actor,k));
        assertEquals(200,a.save(id,k,body).statusCode());
    }
    @Test void onlyCurrentTablesExistAndMissingKeyIsRejected() throws Exception {
        Browser a=account();error(a.save(null,null,Map.of()),400,"VALIDATION_ERROR");
        assertEquals(Set.of("users","activities","command_receipts","participation_slots","registration_attempts",
            "flyway_schema_history","exit_requests","activity_changes","notifications"),new HashSet<>(jdbc.queryForList("SHOW TABLES",String.class)));
        assertEquals(404,a.get("/api/not-an-endpoint").statusCode());
    }
    List<HttpResponse<String>> parallel(Callable<HttpResponse<String>> one,Callable<HttpResponse<String>> two) throws Exception {
        try(var pool=Executors.newFixedThreadPool(2)) {
            CountDownLatch start=new CountDownLatch(1);
            var a=pool.submit(() -> {start.await();return one.call();});var b=pool.submit(() -> {start.await();return two.call();});start.countDown();
            return List.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS));
        }
    }
    int count(String actor){return jdbc.queryForObject("SELECT COUNT(*) FROM activities WHERE owner_id=?",Integer.class,actor);}
    int receipts(String actor,String key){return jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts WHERE actor_id=? AND command_key=?",Integer.class,actor,key);}
    String path(String id){return "/api/activities/"+id+"/draft";}
    String key(){return UUID.randomUUID().toString();}
    Map<String,Object> fields(){Map<String,Object> f=new LinkedHashMap<>();for(String name:io.github.rayalways.campuseventsignup.activity.DraftFields.NAMES)f.put(name,null);return f;}
    Map<String,Object> edit(JsonNode d){var f=fields();for(String name:f.keySet())f.put(name,json.convertValue(d.get(name),Object.class));f.put("expectedConfigVersion",d.get("configVersion").asText());return f;}
    JsonNode data(HttpResponse<String> r){return json.readTree(r.body()).get("data");}
    void error(HttpResponse<String> r,int status,String code){assertEquals(status,r.statusCode());assertEquals(code,json.readTree(r.body()).get("error").get("code").asText());}
    Browser account() throws Exception {
        Browser b=new Browser();b.csrf();String name="draft_"+UUID.randomUUID().toString().replace("-","").substring(0,16);
        var registered=b.send("POST","/api/auth/register",null,json.writeValueAsString(Map.of("username",name,"nickname","草稿测试","password","draft-test-password")));
        assertEquals(201,registered.statusCode());b.actor=data(registered).get("userId").asText();
        var login=b.send("POST","/api/auth/login",null,"username="+name+"&password=draft-test-password");assertEquals(200,login.statusCode());b.csrf();return b;
    }
    class Browser {
        String token,actor;
        HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build();
        HttpResponse<String> get(String path)throws Exception{return send("GET",path,null,null);}
        void csrf()throws Exception{var r=get("/api/auth/csrf");assertEquals(200,r.statusCode());token=data(r).get("token").asText();}
        HttpResponse<String> save(String id,String key,Map<String,Object> fields)throws Exception{return send(id==null?"POST":"PUT",id==null?"/api/activities/drafts":path(id),key,json.writeValueAsString(fields));}
        HttpResponse<String> send(String method,String path,String key,String body)throws Exception{
            var r=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));
            if(!method.equals("GET")) {if(token!=null)r.header("X-CSRF-TOKEN",token);r.header("Content-Type",path.equals("/api/auth/login")?"application/x-www-form-urlencoded":"application/json");}
            if(key!=null)r.header("Idempotency-Key",key);
            return client.send(r.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        }
    }
    @TestConfiguration static class RollbackFixture {
        @Bean @Primary CommandReceipts rollbackReceipts(JdbcTemplate jdbc,ObjectMapper json) {
            return new CommandReceipts(jdbc,json) {
                @Override public void insert(String actor,String key,String digest,String target,int status,Map<String,Object> data) {
                    assertTrue(TransactionSynchronizationManager.isActualTransactionActive());super.insert(actor,key,digest,target,status,data);
                    if(String.valueOf(data.get("title")).startsWith("ROLLBACK_TEST_")) jdbc.execute("INSERT INTO nonexistent_story_1_3_failure VALUES (1)");
                }
            };
        }
    }
}
