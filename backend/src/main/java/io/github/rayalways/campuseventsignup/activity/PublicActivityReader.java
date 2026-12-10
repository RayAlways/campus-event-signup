package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class PublicActivityReader {
    private final JdbcTemplate jdbc;
    // A single InnoDB SELECT supplies fields, count, and statement time from one read view.
    private static final String SELECT = """
        SELECT a.*,u.nickname,UTC_TIMESTAMP(6) AS read_time,
          (SELECT COUNT(*) FROM registration_attempts r WHERE r.activity_id=a.activity_id AND r.state='CONFIRMED') AS confirmed_count
        FROM activities a JOIN users u ON u.user_id=a.owner_id
        WHERE a.status IN ('PUBLISHED','CANCELLED') AND a.published_at IS NOT NULL
        """;
    public PublicActivityReader(JdbcTemplate jdbc){this.jdbc=jdbc;}
    public Map<String,Object> list(){
        return Map.of("items",jdbc.query(SELECT+" ORDER BY (a.status='CANCELLED'),a.published_at DESC,a.activity_id DESC",this::project));
    }
    public Map<String,Object> detail(String rawId){
        String id=DraftFields.positiveId(rawId,"activityId");
        return jdbc.query(SELECT+" AND a.activity_id=?",this::project,id).stream().findFirst()
            .orElseThrow(()->new ApiFailure(404,"NOT_FOUND","未找到已发布活动",Map.of()));
    }
    Map<String,Object> project(ResultSet row,int index)throws SQLException{
        Map<String,Object> data=new LinkedHashMap<>();
        data.put("activityId",row.getString("activity_id"));data.put("status",row.getString("status"));
        boolean cancelled="CANCELLED".equals(row.getString("status"));
        data.put("title",row.getString("title"));data.put("description",row.getString("description"));data.put("location",row.getString("location"));
        int capacity=row.getInt("capacity");long count=row.getLong("confirmed_count");
        if(capacity<1 || count>capacity)throw new ApiFailure(500,"INTERNAL_ERROR","活动名额数据异常，请稍后重试",Map.of());
        data.put("capacity",capacity);data.put("confirmedCount",(int)count);data.put("availableSeats",cancelled?null:capacity-(int)count);
        data.put("enrollmentMode",row.getString("enrollment_mode"));data.put("exitPolicy",row.getString("exit_policy"));
        for(String[] field:List.of(new String[]{"registrationOpensAt","registration_opens_at"},new String[]{"registrationClosesAt","registration_closes_at"},
            new String[]{"startsAt","starts_at"},new String[]{"endsAt","ends_at"},new String[]{"publishedAt","published_at"})){
            Instant value=time(row,field[1]);data.put(field[0],value==null?null:value.toString());
        }
        Instant now=time(row,"read_time"),opens=time(row,"registration_opens_at"),closes=time(row,"registration_closes_at");
        Instant starts=time(row,"starts_at"),ends=time(row,"ends_at");
        data.put("organizer",Map.of("displayName",row.getString("nickname")));data.put("configVersion",row.getString("config_version"));
        data.put("announcement", Announcement.read(row));
        data.putAll(temporalState(now,opens,closes,starts,ends,time(row,"registration_closed_at")));
        if(cancelled){
            data.put("registrationPhase","CANCELLED");
            data.put("cancellationReason",row.getString("cancellation_reason"));
            data.put("cancelledAt",time(row,"cancelled_at").toString());
        }
        data.put("serverTime",now.toString());data.put("detailUrl","/activities/"+row.getString("activity_id"));return data;
    }
    public static Map<String,Object> temporalState(Instant now,Instant opens,Instant closes,Instant starts,Instant ends,Instant closedAt){
        Map<String,Object> result=new LinkedHashMap<>();result.put("registrationPhase",registrationPhase(now,opens,closes,closedAt));
        result.put("hasStarted",!now.isBefore(starts));result.put("hasEnded",ends==null?null:!now.isBefore(ends));return result;
    }
    public static String registrationPhase(Instant now,Instant opens,Instant closes,Instant closedAt){
        return closedAt!=null || !now.isBefore(closes)?"CLOSED":now.isBefore(opens)?"NOT_OPEN":"OPEN";
    }
    private static Instant time(ResultSet row,String name)throws SQLException{
        LocalDateTime value=row.getObject(name,LocalDateTime.class);return value==null?null:value.toInstant(ZoneOffset.UTC);
    }
}
