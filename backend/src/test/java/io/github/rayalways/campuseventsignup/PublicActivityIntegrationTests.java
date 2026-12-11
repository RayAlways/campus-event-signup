package io.github.rayalways.campuseventsignup;

import io.github.rayalways.campuseventsignup.activity.*;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.test.context.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class PublicActivityIntegrationTests {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired PlatformTransactionManager manager;
    HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties){RegistrationIntegrationTests.database(properties);}

    @Test void anonymousListUsesNumericStableOrderAndNeverExposesDraftsOrAccountFields()throws Exception{
        long owner=user();String a=activity(owner,"排序一",10),b=activity(owner,"排序二",10),draft=activity(owner,"私密草稿",10);
        jdbc.update("UPDATE activities SET status='DRAFT',published_at=NULL WHERE activity_id=?",draft);
        Instant same=now().plusSeconds(3600);jdbc.update("UPDATE activities SET published_at=? WHERE activity_id IN (?,?)",utc(same),a,b);
        var response=get("/api/activities");assertEquals(200,response.statusCode());assertTrue(response.headers().firstValue("Cache-Control").orElseThrow().contains("no-store"));
        var items=data(response).get("items");List<String> ids=new ArrayList<>();String readTime=null;
        for(JsonNode item:items){ids.add(item.get("activityId").asText());assertTrue(item.get("activityId").isTextual());
            assertFalse(item.has("ownerId"));assertFalse(item.has("username"));assertFalse(item.has("commandReceipts"));assertEquals(Set.of("displayName"),item.get("organizer").propertyNames());
            if(readTime==null)readTime=item.get("serverTime").asText();else assertEquals(readTime,item.get("serverTime").asText());
        }
        assertTrue(ids.indexOf(b)<ids.indexOf(a));assertFalse(ids.contains(draft));
        error(get("/api/activities/"+draft),404,"NOT_FOUND");assertFalse(response.body().contains("私密草稿"));
        var detail=data(get("/api/activities/"+a));Set<String> allowed=new HashSet<>(DraftFields.NAMES);
        allowed.addAll(List.of("activityId","status","configVersion","publishedAt","organizer","registrationPhase","hasStarted","hasEnded","detailUrl","serverTime","confirmedCount","availableSeats","announcement"));
        assertEquals(allowed,detail.propertyNames());assertFalse(response.body().contains("read-fixture-not-a-login-credential"));
        assertTrue(detail.get("announcement").isNull());
    }
    @Test void confirmedIsTheOnlySeatTruthAndSlotsEnforceActivityUserOwnership()throws Exception{
        String id=activity(user(),"真实计数",8);
        List<Long> attempts=new ArrayList<>();for(String state:List.of("CONFIRMED","CONFIRMED","PENDING","WAITLISTED","REJECTED","WITHDRAWN","EXITED"))attempts.add(attempt(id,state));
        var d=data(get("/api/activities/"+id));assertEquals(2,d.get("confirmedCount").asInt());assertEquals(6,d.get("availableSeats").asInt());
        long foreignSlot=jdbc.queryForObject("SELECT slot_id FROM registration_attempts WHERE attempt_id=?",Long.class,attempts.get(2));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("UPDATE participation_slots SET current_attempt_id=? WHERE slot_id=?",attempts.get(0),foreignSlot));
        var invalidState=assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("UPDATE registration_attempts SET state='EXIT_PENDING' WHERE attempt_id=?",attempts.get(0)));
        assertTrue(invalidState.getMostSpecificCause().getMessage().contains("ck_attempt_state"));
        String other=activity(user(),"其他活动",3);
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("INSERT INTO registration_attempts(activity_id,slot_id,state,submitted_at,application_seq) VALUES (?,?,'PENDING',UTC_TIMESTAMP(6),999)",other,foreignSlot));
        String empty=activity(user(),"无记录",5);var e=data(get("/api/activities/"+empty));assertEquals(0,e.get("confirmedCount").asInt());assertEquals(5,e.get("availableSeats").asInt());
    }
    @Test void bothModesReadActualFullCapacityWithoutCreatingApplicationFlows()throws Exception{
        String first=activity(user(),"先到先得满额",2),approval=activity(user(),"审核模式满额",2);
        jdbc.update("UPDATE activities SET enrollment_mode='APPROVAL_REQUIRED' WHERE activity_id=?",approval);
        for(String id:List.of(first,approval)){attempt(id,"CONFIRMED");attempt(id,"CONFIRMED");var d=data(get("/api/activities/"+id));assertEquals(2,d.get("confirmedCount").asInt());assertEquals(0,d.get("availableSeats").asInt());}
        assertEquals("FIRST_COME_FIRST_SERVED",data(get("/api/activities/"+first)).get("enrollmentMode").asText());
        assertEquals("APPROVAL_REQUIRED",data(get("/api/activities/"+approval)).get("enrollmentMode").asText());
    }
    @Test void exactBoundaryFunctionUsesServerInstantAndPersistentClosureWinsBeforeStart(){
        Instant open=Instant.parse("2026-12-05T00:00:00Z"),close=open.plusSeconds(10),end=close.plusSeconds(10);
        assertEquals("NOT_OPEN",PublicActivityReader.registrationPhase(open.minusNanos(1),open,close,null));
        assertEquals("OPEN",PublicActivityReader.registrationPhase(open,open,close,null));
        assertEquals("CLOSED",PublicActivityReader.registrationPhase(close,open,close,null));
        var start=PublicActivityReader.temporalState(close,open,close,close,end,null);assertEquals(true,start.get("hasStarted"));assertEquals(false,start.get("hasEnded"));
        assertEquals(true,PublicActivityReader.temporalState(end,open,close,close,end,null).get("hasEnded"));
        assertNull(PublicActivityReader.temporalState(end,open,close,close,null,null).get("hasEnded"));
        assertEquals("CLOSED",PublicActivityReader.registrationPhase(open.minusSeconds(20),open,close,open.minusSeconds(30)));
    }
    @Test void allPublishedTimePhasesStayVisibleAndServerTimeIsFromDatabase()throws Exception{
        long owner=user();String closed=activity(owner,"已截止",4),started=activity(owner,"已开始",4),ended=activity(owner,"已结束",4),notOpen=activity(owner,"尚未开始",4);
        Instant t=now();jdbc.update("UPDATE activities SET registration_closes_at=? WHERE activity_id=?",utc(t.minusSeconds(10)),closed);
        jdbc.update("UPDATE activities SET registration_closes_at=?,starts_at=? WHERE activity_id=?",utc(t.minusSeconds(20)),utc(t.minusSeconds(10)),started);
        jdbc.update("UPDATE activities SET registration_closes_at=?,starts_at=?,ends_at=? WHERE activity_id=?",utc(t.minusSeconds(30)),utc(t.minusSeconds(20)),utc(t.minusSeconds(10)),ended);
        jdbc.update("UPDATE activities SET registration_opens_at=? WHERE activity_id=?",utc(t.plusSeconds(600)),notOpen);
        var a=data(get("/api/activities/"+closed));assertEquals("CLOSED",a.get("registrationPhase").asText());assertFalse(a.get("hasStarted").asBoolean());
        var b=data(get("/api/activities/"+started));assertTrue(b.get("hasStarted").asBoolean());assertTrue(b.get("hasEnded").isNull());
        var c=data(get("/api/activities/"+ended));assertTrue(c.get("hasEnded").asBoolean());
        Instant before=now();var d=data(get("/api/activities/"+notOpen));Instant after=now(),used=Instant.parse(d.get("serverTime").asText());
        assertFalse(used.isBefore(before));assertFalse(used.isAfter(after));assertEquals("NOT_OPEN",d.get("registrationPhase").asText());
        Set<String> ids=new HashSet<>();for(JsonNode item:data(get("/api/activities")).get("items"))ids.add(item.get("activityId").asText());assertTrue(ids.containsAll(List.of(closed,started,ended,notOpen)));
        jdbc.update("UPDATE activities SET registration_closed_at=? WHERE activity_id=?",utc(t.minusSeconds(60)),notOpen);
        assertEquals("CLOSED",data(get("/api/activities/"+notOpen)).get("registrationPhase").asText());
    }
    @Test void readsDoNotChangeBusinessRowsVersionsOrClosureFacts()throws Exception{
        String id=activity(user(),"只读活动",4);attempt(id,"CONFIRMED");
        var before=jdbc.queryForMap("SELECT * FROM activities WHERE activity_id=?",id);long receipts=jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts",Long.class);
        long attempts=jdbc.queryForObject("SELECT COUNT(*) FROM registration_attempts",Long.class);
        for(int i=0;i<3;i++){assertEquals(200,get("/api/activities").statusCode());assertEquals(200,get("/api/activities/"+id).statusCode());}
        assertEquals(before,jdbc.queryForMap("SELECT * FROM activities WHERE activity_id=?",id));assertEquals(receipts,jdbc.queryForObject("SELECT COUNT(*) FROM command_receipts",Long.class));assertEquals(attempts,jdbc.queryForObject("SELECT COUNT(*) FROM registration_attempts",Long.class));
    }
    @Test void publicReadsWorkWithAnExpiredCookieWhilePrivateRoutesRemainProtected()throws Exception{
        String id=activity(user(),"权限边界",4);
        var expired=client.send(HttpRequest.newBuilder(uri("/api/activities")).timeout(Duration.ofSeconds(10)).header("Cookie","JSESSIONID=expired-public-read-test").GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(200,expired.statusCode());
        error(get("/api/auth/me"),401,"UNAUTHENTICATED");error(get("/api/me/activity-drafts"),401,"UNAUTHENTICATED");error(get("/api/activities/"+id+"/draft"),401,"UNAUTHENTICATED");
        CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);var anonymous=HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(5)).build();
        var token=anonymous.send(HttpRequest.newBuilder(uri("/api/auth/csrf")).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofString());String csrf=data(token).get("token").asText();
        for(String path:List.of("/api/activities/drafts","/api/activities/"+id+"/publish")){
            var r=anonymous.send(HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(10)).header("Content-Type","application/json").header("X-CSRF-TOKEN",csrf).POST(HttpRequest.BodyPublishers.ofString("{}")).build(),HttpResponse.BodyHandlers.ofString());error(r,401,"UNAUTHENTICATED");
        }
        error(get("/api/activities/invalid-id"),400,"VALIDATION_ERROR");error(get("/api/activities/9223372036854775807"),404,"NOT_FOUND");error(get("/api/not-an-endpoint"),404,"NOT_FOUND");
    }
    @Test void emptyReadModelUsesRealMysqlTemporaryIsolationWithoutClearingStoredData()throws Exception{
        long count=jdbc.queryForObject("SELECT COUNT(*) FROM activities",Long.class);
        try(var connection=Objects.requireNonNull(jdbc.getDataSource()).getConnection()){
            JdbcTemplate isolated=new JdbcTemplate(new SingleConnectionDataSource(connection,true));
            try{isolated.execute("CREATE TEMPORARY TABLE activities AS SELECT source.* FROM campus_event_test.activities AS source WHERE 1=0");var empty=new PublicActivityReader(isolated).list();assertEquals(List.of(),empty.get("items"));}
            finally{isolated.execute("DROP TEMPORARY TABLE IF EXISTS activities");}
        }
        assertEquals(count,jdbc.queryForObject("SELECT COUNT(*) FROM activities",Long.class));
    }
    @Test void capacityAndCountAlwaysShareOneSqlSnapshotDuringAtomicFixtureChanges()throws Exception{
        String id=activity(user(),"快照读取",2);attempt(id,"CONFIRMED");long b=attempt(id,"PENDING"),c=attempt(id,"PENDING");
        AtomicBoolean running=new AtomicBoolean(true);AtomicInteger commits=new AtomicInteger();TransactionTemplate tx=new TransactionTemplate(manager);
        try(var pool=Executors.newSingleThreadExecutor()){
            var writer=pool.submit(()->{while(running.get()){
                boolean full=commits.get()%2==0;tx.execute(status->{jdbc.queryForObject("SELECT activity_id FROM activities WHERE activity_id=? FOR UPDATE",String.class,id);
                    jdbc.update("UPDATE activities SET capacity=? WHERE activity_id=?",full?4:2,id);jdbc.update("UPDATE registration_attempts SET state=? WHERE attempt_id IN (?,?)",full?"CONFIRMED":"PENDING",b,c);return null;});commits.incrementAndGet();
            }});
            try{for(int i=0;i<30;i++){var d=data(get("/api/activities/"+id));int cap=d.get("capacity").asInt(),occupied=d.get("confirmedCount").asInt();assertTrue((cap==2 && occupied==1)||(cap==4 && occupied==3),"Mixed snapshot");assertEquals(cap-occupied,d.get("availableSeats").asInt());}}
            finally{running.set(false);writer.get(10,TimeUnit.SECONDS);}
        }
        assertTrue(commits.get()>0);
    }
    @Test void inconsistentOverCapacityDataFailsExplicitlyAndFixtureIsRestored()throws Exception{
        String id=activity(user(),"异常名额",1);attempt(id,"CONFIRMED");attempt(id,"CONFIRMED");
        try{error(get("/api/activities/"+id),500,"INTERNAL_ERROR");}
        finally{jdbc.update("UPDATE activities SET capacity=2 WHERE activity_id=?",id);}
        assertEquals(0,data(get("/api/activities/"+id)).get("availableSeats").asInt());
    }
    long user(){String name="read_"+UUID.randomUUID().toString().replace("-","").substring(0,16);jdbc.update("INSERT INTO users(username,nickname,password_hash) VALUES (?,?,'read-fixture-not-a-login-credential')",name,"公开发起者");return jdbc.queryForObject("SELECT user_id FROM users WHERE username=?",Long.class,name);}
    String activity(long owner,String title,int capacity){Instant t=now();String unique=title+"_"+UUID.randomUUID().toString().substring(0,8);
        jdbc.update("INSERT INTO activities(owner_id,status,title,description,location,capacity,enrollment_mode,exit_policy,registration_opens_at,registration_closes_at,starts_at,created_at,updated_at,published_at) VALUES (?,'PUBLISHED',?,'<script>notExecutable()</script>','校园教室',?,'FIRST_COME_FIRST_SERVED','FREE',?,?,?,?,?,?)",owner,unique,capacity,utc(t.minusSeconds(60)),utc(t.plusSeconds(3600)),utc(t.plusSeconds(7200)),utc(t),utc(t),utc(t));
        return jdbc.queryForObject("SELECT activity_id FROM activities WHERE owner_id=? AND title=?",String.class,owner,unique);
    }
    long attempt(String id,String state){long user=user();jdbc.update("INSERT INTO participation_slots(activity_id,user_id) VALUES (?,?)",id,user);long slot=jdbc.queryForObject("SELECT slot_id FROM participation_slots WHERE activity_id=? AND user_id=?",Long.class,id,user);
        long seq=jdbc.queryForObject("SELECT COALESCE(MAX(application_seq),0)+1 FROM registration_attempts WHERE activity_id=?",Long.class,id);
        jdbc.update("INSERT INTO registration_attempts(activity_id,slot_id,state,submitted_at,application_seq) VALUES (?,?,?,UTC_TIMESTAMP(6),?)",id,slot,state,seq);long attempt=jdbc.queryForObject("SELECT attempt_id FROM registration_attempts WHERE slot_id=?",Long.class,slot);
        if(List.of("CONFIRMED","PENDING","WAITLISTED").contains(state))jdbc.update("UPDATE participation_slots SET current_attempt_id=? WHERE slot_id=?",attempt,slot);return attempt;
    }
    Instant now(){return jdbc.queryForObject("SELECT UTC_TIMESTAMP(6)",(r,n)->r.getObject(1,LocalDateTime.class).toInstant(ZoneOffset.UTC));}
    static LocalDateTime utc(Instant value){return LocalDateTime.ofInstant(value,ZoneOffset.UTC);}
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+path);}
    HttpResponse<String> get(String path)throws Exception{return client.send(HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofString());}
    JsonNode data(HttpResponse<String> r){return json.readTree(r.body()).get("data");}
    void error(HttpResponse<String> r,int status,String code){assertEquals(status,r.statusCode());assertEquals(code,json.readTree(r.body()).get("error").get("code").asText());assertFalse(r.headers().firstValue("Content-Type").orElse("").contains("text/html"));}
}
