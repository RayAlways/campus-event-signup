package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.activity.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(ParticipationManagementIntegrationTests.ManagementFixture.class)
class ParticipationManagementIntegrationTests {
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired ObjectMapper json;@Autowired ManagementProbe probe;
    @DynamicPropertySource static void database(DynamicPropertyRegistry p){RegistrationIntegrationTests.database(p);}
    @Test void ownerReadsEmptyPublishedActivityAndPrivateCapabilityWithoutLeakingOwnerId()throws Exception{
        Browser owner=account(),other=account();String id=publish(owner,"空参加管理",3);
        var response=owner.get(management(id));assertEquals(200,response.statusCode());assertEquals("no-store",response.headers().firstValue("Cache-Control").orElseThrow());var d=data(response);
        assertEquals(Set.of("activity","summary","applications","roster"),d.propertyNames());assertEquals("空参加管理",d.get("activity").get("title").asText());assertEquals(0,d.get("applications").size());assertEquals(0,d.get("roster").size());assertEquals(0,d.get("summary").get("pendingCount").asInt());assertEquals(3,d.get("summary").get("availableSeats").asInt());
        assertTrue(data(owner.get(privatePath(id))).get("canManage").asBoolean());assertFalse(data(other.get(privatePath(id))).get("canManage").asBoolean());assertFalse(d.get("activity").has("ownerId"));
        var page=owner.get("/activities/"+id+"/participation-management");assertEquals(200,page.statusCode());assertTrue(page.body().contains("id="+(char)34+"app"+(char)34));assertTrue(page.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
    }
    @Test void realDirectRegistrationsAndPendingApplicationsProduceTheCorrectViews()throws Exception{
        Browser owner=account(),a=account(),b=account();
        for(String mode:List.of("FIRST_COME_FIRST_SERVED","APPROVAL_REQUIRED")){
            String id=publish(owner,"真实报名与申请",3,mode,"FREE");for(Browser actor:List.of(a,b))assertEquals(201,actor.join(id,key(),Map.of("expectedEnrollmentMode",mode)).statusCode());
            var d=data(owner.get(management(id)));boolean direct=mode.equals("FIRST_COME_FIRST_SERVED");assertEquals(2,d.get("applications").size());assertEquals(direct?2:0,d.get("roster").size());assertEquals(direct?0:2,d.get("summary").get("pendingCount").asInt());consistent(d);
            assertEquals(a.username,d.get("applications").get(0).get("username").asText());assertEquals(b.username,d.get("applications").get(1).get("username").asText());
            for(JsonNode item:d.get("applications")){assertTrue(item.get("isCurrent").asBoolean());assertEquals(direct?"CONFIRMED":"PENDING",item.get("state").asText());assertTrue(item.get("attemptId").isTextual());assertTrue(item.get("version").isTextual());assertTrue(item.get("applicationSeq").isTextual());}
            if(direct)for(JsonNode row:d.get("roster"))assertEquals(Set.of("attemptId","username","nickname","state","version","exitRequest"),row.propertyNames());
        }
    }
    @Test void testOnlyHistoryFixturesStayDistinctAndNumericallyOrderedWithPrivateFieldsExcluded()throws Exception{
        Browser owner=account(),a=account(),b=account(),c=account(),e=account();String id=publish(owner,"历史读取夹具",3,"APPROVAL_REQUIRED","FREE");
        fixtureAttempt(id,a.actor,"REJECTED",2,false);fixtureAttempt(id,b.actor,"PENDING",3,true);fixtureAttempt(id,a.actor,"CONFIRMED",10,true);fixtureAttempt(id,c.actor,"EXITED",11,false);fixtureAttempt(id,e.actor,"WAITLISTED",12,true);
        jdbc.update("UPDATE registration_attempts SET version=9007199254740993 WHERE activity_id=? AND application_seq=10",id);
        var response=owner.get(management(id));var d=data(response);List<String> order=new ArrayList<>();for(JsonNode item:d.get("applications"))order.add(item.get("applicationSeq").asText());assertEquals(List.of("2","3","10","11","12"),order);
        assertEquals(a.username,d.get("applications").get(0).get("username").asText());assertFalse(d.get("applications").get(0).get("isCurrent").asBoolean());assertTrue(d.get("applications").get(2).get("isCurrent").asBoolean());assertEquals("9007199254740993",d.get("applications").get(2).get("version").asText());
        assertEquals(1,d.get("roster").size());assertEquals(a.username,d.get("roster").get(0).get("username").asText());assertEquals(1,d.get("summary").get("pendingCount").asInt());assertEquals(1,d.get("summary").get("waitlistedCount").asInt());consistent(d);
        assertFalse(response.body().contains("password"));assertFalse(response.body().contains("JSESSIONID"));assertFalse(response.body().contains(a.token));assertFalse(response.body().contains("enrollment-test-password"));
        for(JsonNode row:d.get("applications")){assertFalse(row.has("userId"));assertTrue(row.get("participationReviewReason").isNull());assertTrue(row.get("exitRequest").isNull());}
    }
    @Test void authenticationOwnershipDraftVisibilityAndForgedQueryControlsAreEnforced()throws Exception{
        Browser owner=account(),other=account(),anon=new Browser();String id=publish(owner,"仅发起者可读",3);assertEquals(201,other.join(id,key(),Map.of("expectedEnrollmentMode","FIRST_COME_FIRST_SERVED")).statusCode());
        error(anon.get(management(id)),401,"UNAUTHENTICATED");error(other.get(management(id)),403,"FORBIDDEN");String otherActivity=publish(other,"另一个发起者",2);error(owner.get(management(otherActivity)),403,"FORBIDDEN");
        String draft=createDraft(owner,"私有草稿",2);error(other.get(management(draft)),404,"NOT_FOUND");error(owner.get(management(draft)),409,"ACTIVITY_NOT_PUBLISHED");error(owner.get(management("9223372036854775807")),404,"NOT_FOUND");
        for(String query:List.of("ownerId="+owner.actor,"userId="+owner.actor,"sort=desc"))error(owner.get(management(id)+"?"+query),400,"VALIDATION_ERROR");
        error(owner.get(management("0")),400,"VALIDATION_ERROR");assertFalse(other.get(management(id)).body().contains(owner.username));
    }
    @Test void closingAndStartingOnlyAffectDerivedHintsAndAllReadsLeaveBusinessRowsUntouched()throws Exception{
        Browser owner=account(),actor=account();String id=publish(owner,"只读时间推进",2,"APPROVAL_REQUIRED","FREE");assertEquals(201,actor.join(id,key(),Map.of("expectedEnrollmentMode","APPROVAL_REQUIRED")).statusCode());
        JsonNode original=data(owner.get(management(id))).get("applications");
        for(int phase=0;phase<3;phase++){
            if(phase==1)jdbc.update("UPDATE activities SET registration_closes_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",id);
            if(phase==2)jdbc.update("UPDATE activities SET starts_at=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND WHERE activity_id=?",id);
            var before=business(id);for(int i=0;i<2;i++){var d=data(owner.get(management(id)));assertEquals(original,d.get("applications"));assertEquals(phase==2,d.get("activity").get("hasStarted").asBoolean());assertEquals(1,d.get("summary").get("pendingCount").asInt());consistent(d);}assertEquals(before,business(id));
        }
    }
    @Test void oneStatementSnapshotStaysConsistentWhileTestOnlyTransactionsChangeCapacityAndState()throws Exception{
        Browser owner=account(),actor=account();String id=publish(owner,"并发快照夹具",1,"APPROVAL_REQUIRED","FREE");fixtureAttempt(id,actor.actor,"CONFIRMED",1,true);
        AtomicBoolean stop=new AtomicBoolean();AtomicInteger commits=new AtomicInteger();CountDownLatch ready=new CountDownLatch(1);
        try(var pool=Executors.newSingleThreadExecutor()){
            var writer=pool.submit(()->{try(var connection=Objects.requireNonNull(jdbc.getDataSource()).getConnection()){
                connection.setAutoCommit(false);ready.countDown();while(!stop.get()){
                    boolean pending=commits.get()%2==0;
                    try(var lock=connection.prepareStatement("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE")){lock.setString(1,id);try(var r=lock.executeQuery()){assertTrue(r.next());}}
                    try(var a=connection.prepareStatement("UPDATE activities SET capacity=? WHERE activity_id=?");var r=connection.prepareStatement("UPDATE registration_attempts SET state=? WHERE activity_id=?")){a.setInt(1,pending?2:1);a.setString(2,id);a.executeUpdate();r.setString(1,pending?"PENDING":"CONFIRMED");r.setString(2,id);r.executeUpdate();}connection.commit();commits.incrementAndGet();Thread.sleep(2);
                }
            }return null;});
            try{
                assertTrue(ready.await(5,TimeUnit.SECONDS));int first=commits.get();
                for(int i=0;i<30;i++){var d=data(owner.get(management(id)));consistent(d);int capacity=d.get("summary").get("capacity").asInt(),confirmed=d.get("summary").get("confirmedCount").asInt(),pending=d.get("summary").get("pendingCount").asInt();assertTrue(capacity==1&&confirmed==1&&pending==0 || capacity==2&&confirmed==0&&pending==1);assertEquals(1,d.get("applications").size());}
                assertTrue(commits.get()>first+1,"Fixture writes must overlap HTTP reads");
            }finally{stop.set(true);writer.get(10,TimeUnit.SECONDS);}
        }
        Path output=Path.of(Objects.requireNonNull(System.getenv("CAMPUS_LOCAL_ROOT")),"run","story-2-3-snapshot.json");Files.createDirectories(output.getParent());Files.writeString(output,json.writeValueAsString(Map.of("database","campus_event_test","engine",jdbc.queryForObject("SELECT VERSION()",String.class),"httpReads",30,"concurrentFixtureCommits",commits.get(),"inconsistentResponses",0,"scope","SQL test fixtures atomically change capacity and attempt state; not an implemented review or capacity-edit endpoint")));
    }
    @Test void managementReadsTheCommittedSnapshotWithoutWaitingForAnUncommittedActivityWrite()throws Exception{
        Browser owner=account(),actor=account();String id=publish(owner,"未提交快照",2);assertEquals(201,actor.join(id,key(),Map.of("expectedEnrollmentMode","FIRST_COME_FIRST_SERVED")).statusCode());
        try(var connection=Objects.requireNonNull(jdbc.getDataSource()).getConnection()){
            connection.setAutoCommit(false);try(var statement=connection.prepareStatement("UPDATE activities SET capacity=4 WHERE activity_id=?")){statement.setString(1,id);statement.executeUpdate();var d=data(owner.get(management(id)));assertEquals(2,d.get("summary").get("capacity").asInt());assertEquals(1,d.get("summary").get("availableSeats").asInt());consistent(d);}finally{connection.rollback();}
        }
    }
    @Test void aRealSqlFailureReturnsRetryableErrorWithoutPrivateRowsAndCanBeReadAgain()throws Exception{
        Browser owner=account();String id=publish(owner,"查询故障",2);probe.fail.set(true);var response=owner.get(management(id));error(response,503,"RETRYABLE_FAILURE");assertFalse(response.body().contains("nonexistent_management_failure"));assertFalse(response.body().contains("SELECT"));assertFalse(response.body().contains(owner.username));assertEquals(200,owner.get(management(id)).statusCode());
    }
    void consistent(JsonNode d){var s=d.get("summary");assertEquals(d.get("roster").size(),s.get("confirmedCount").asInt());assertEquals(s.get("capacity").asInt()-s.get("confirmedCount").asInt(),s.get("availableSeats").asInt());assertEquals(s.get("confirmedCount"),d.get("activity").get("confirmedCount"));assertEquals(s.get("availableSeats"),d.get("activity").get("availableSeats"));int pending=0,waiting=0;for(JsonNode r:d.get("applications"))if(r.get("isCurrent").asBoolean()){if(r.get("state").asText().equals("PENDING"))pending++;if(r.get("state").asText().equals("WAITLISTED"))waiting++;}assertEquals(pending,s.get("pendingCount").asInt());assertEquals(waiting,s.get("waitlistedCount").asInt());}
    Map<String,Object> business(String id){return Map.of("activity",jdbc.queryForMap("SELECT * FROM activities WHERE activity_id=?",id),"slots",jdbc.queryForList("SELECT * FROM participation_slots WHERE activity_id=? ORDER BY slot_id",id),"attempts",jdbc.queryForList("SELECT * FROM registration_attempts WHERE activity_id=? ORDER BY attempt_id",id),"receipts",jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts",Long.class));}
    void fixtureAttempt(String id,String actor,String state,long seq,boolean current){
        var slots=jdbc.queryForList("SELECT slot_id FROM participation_slots WHERE activity_id=? AND user_id=?",id,actor);if(slots.isEmpty())jdbc.update("INSERT INTO participation_slots(activity_id,user_id) VALUES (?,?)",id,actor);
        String slot=jdbc.queryForObject("SELECT slot_id FROM participation_slots WHERE activity_id=? AND user_id=?",String.class,id,actor);jdbc.update("INSERT INTO registration_attempts(activity_id,slot_id,state,submitted_at,application_seq) VALUES (?,?,?,'2026-12-01 00:00:00',?)",id,slot,state,seq);if(current){String attempt=jdbc.queryForObject("SELECT attempt_id FROM registration_attempts WHERE activity_id=? AND application_seq=?",String.class,id,seq);jdbc.update("UPDATE participation_slots SET current_attempt_id=? WHERE slot_id=?",attempt,slot);}
    }
    String key(){return UUID.randomUUID().toString();}String publicPath(String id){return "/api/activities/"+id;}String privatePath(String id){return publicPath(id)+"/my-participation";}String management(String id){return publicPath(id)+"/participation-management";}
    Instant now(){return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));}
    JsonNode data(HttpResponse<String> r){assertTrue(r.statusCode()==200||r.statusCode()==201,r.body());return json.readTree(r.body()).get("data");}
    void error(HttpResponse<String> r,int status,String code){assertEquals(status,r.statusCode());assertEquals(code,json.readTree(r.body()).get("error").get("code").asText());}
    String createDraft(Browser owner,String title,int capacity)throws Exception{return createDraft(owner,title,capacity,"FIRST_COME_FIRST_SERVED","FREE");}
    String createDraft(Browser owner,String title,int capacity,String mode,String policy)throws Exception{Instant t=now();var f=new LinkedHashMap<String,Object>();f.put("title",title);f.put("description","报名真实验证");f.put("location","校园教室");f.put("capacity",capacity);f.put("enrollmentMode",mode);f.put("exitPolicy",policy);f.put("registrationOpensAt",t.minusSeconds(60).toString());f.put("registrationClosesAt",t.plusSeconds(3600).toString());f.put("startsAt",t.plusSeconds(7200).toString());var r=owner.send("POST","/api/activities/drafts",key(),json.writeValueAsString(f));assertEquals(201,r.statusCode());return data(r).get("activityId").asText();}
    String publish(Browser owner,String title,int capacity)throws Exception{String id=createDraft(owner,title,capacity);var r=owner.send("POST",publicPath(id)+"/publish",key(),json.writeValueAsString(Map.of("expectedConfigVersion","1")));assertEquals(200,r.statusCode());return id;}
    String publish(Browser owner,String title,int capacity,String mode,String policy)throws Exception{String id=createDraft(owner,title,capacity,mode,policy);var r=owner.send("POST",publicPath(id)+"/publish",key(),json.writeValueAsString(Map.of("expectedConfigVersion","1")));assertEquals(200,r.statusCode());return id;}
    Browser account()throws Exception{Browser b=new Browser();b.csrf();b.username="enroll_"+key().replace("-","").substring(0,16);var r=b.send("POST","/api/auth/register",null,json.writeValueAsString(Map.of("username",b.username,"nickname","报名测试同学","password","enrollment-test-password")));assertEquals(201,r.statusCode());b.actor=data(r).get("userId").asText();assertEquals(200,b.send("POST","/api/auth/login",null,"username="+b.username+"&password=enrollment-test-password").statusCode());b.csrf();return b;}
    class Browser{String token,actor,username;HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).connectTimeout(Duration.ofSeconds(5)).build();HttpResponse<String> get(String path)throws Exception{return send("GET",path,null,null);}void csrf()throws Exception{var r=get("/api/auth/csrf");assertEquals(200,r.statusCode());token=data(r).get("token").asText();}HttpResponse<String> join(String id,String key,Map<String,Object> body)throws Exception{return send("POST",publicPath(id)+"/registrations",key,json.writeValueAsString(body));}
        HttpResponse<String> send(String method,String path,String key,String body)throws Exception{var r=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));if(!method.equals("GET")){if(token!=null)r.header("X-CSRF-TOKEN",token);r.header("Content-Type",path.equals("/api/auth/login")?"application/x-www-form-urlencoded":"application/json");}if(key!=null)r.header("Idempotency-Key",key);return client.send(r.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());}}
    static class ManagementProbe{final AtomicBoolean fail=new AtomicBoolean();}
    @TestConfiguration static class ManagementFixture{
        @Bean ManagementProbe managementProbe(){return new ManagementProbe();}
        @Bean @Primary ParticipationManagementReader failingManagementReader(JdbcTemplate jdbc,PublicActivityReader reader,ManagementProbe probe){return new ParticipationManagementReader(jdbc,reader){
            @Override public Map<String,Object> read(String actor,String id){if(probe.fail.getAndSet(false))jdbc.queryForList("SELECT * FROM nonexistent_management_failure");return super.read(actor,id);}
        };}
    }
}
