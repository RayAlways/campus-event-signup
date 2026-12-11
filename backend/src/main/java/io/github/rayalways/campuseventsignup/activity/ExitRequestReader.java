package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;

@Service
public class ExitRequestReader {
    private final JdbcTemplate jdbc;
    public ExitRequestReader(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    static String columns(String alias,String prefix) {
        StringJoiner fields=new StringJoiner(",");
        for(String name:List.of("exit_request_id","attempt_id","state","reason","version","submitted_at","resolved_at","reviewed_at"))
            fields.add(alias+"."+name+" AS "+prefix+"_"+name);
        return fields.toString();
    }
    static Map<String,Object> read(ResultSet r,String prefix) throws SQLException {
        String id=r.getString(prefix+"_exit_request_id");
        if(id==null)return null;
        Map<String,Object> data=dto(id,r.getString(prefix+"_attempt_id"),r.getString(prefix+"_state"),r.getString(prefix+"_reason"),
            r.getString(prefix+"_version"),time(r,prefix+"_submitted_at"),time(r,prefix+"_resolved_at"));
        Instant reviewed=time(r,prefix+"_reviewed_at");data.put("reviewedAt",reviewed==null?null:reviewed.toString());return data;
    }
    static Map<String,Object> dto(String id,String attempt,String state,String reason,String version,Instant submitted,Instant resolved) {
        Map<String,Object> data=new LinkedHashMap<>();
        data.put("exitRequestId",id);data.put("attemptId",attempt);data.put("state",state);data.put("reason",reason);
        data.put("reviewedAt",null);data.put("version",version);data.put("submittedAt",submitted.toString());data.put("resolvedAt",resolved==null?null:resolved.toString());
        return data;
    }
    public Map<String,Object> owned(String actor,String rawId) {
        String id=DraftFields.positiveId(rawId,"activityId");
        return jdbc.query("""
            SELECT a.owner_id,a.status,a.published_at,a.starts_at,UTC_TIMESTAMP(6) AS read_time,
              s.current_attempt_id,r.state AS participation_state,r.pending_exit_request_id,r.version AS attempt_version,
            """+columns("e","request")+"""
            ,u.username,u.nickname
            FROM activities a LEFT JOIN exit_requests e ON e.activity_id=a.activity_id AND a.owner_id=?
              LEFT JOIN registration_attempts r ON r.attempt_id=e.attempt_id
              LEFT JOIN participation_slots s ON s.slot_id=r.slot_id
              LEFT JOIN users u ON u.user_id=s.user_id
            WHERE a.activity_id=? ORDER BY e.submitted_at DESC,e.exit_request_id DESC
            """,(ResultSetExtractor<Map<String,Object>>) r->{
                if(!r.next())throw missing();
                boolean owner=actor.equals(r.getString("owner_id"));
                if("DRAFT".equals(r.getString("status"))) {
                    if(!owner)throw missing();
                    throw new ApiFailure(409,"ACTIVITY_NOT_PUBLISHED","活动尚未发布",Map.of());
                }
                if(!Set.of("PUBLISHED","CANCELLED").contains(r.getString("status"))||r.getObject("published_at")==null)throw missing();
                if(!owner)throw new ApiFailure(403,"FORBIDDEN","只有活动发起者可查看退出申请",Map.of());
                boolean cancelled="CANCELLED".equals(r.getString("status"));
                boolean closed=cancelled||!time(r,"read_time").isBefore(time(r,"starts_at"));
                List<Map<String,Object>> items=new ArrayList<>();
                do {
                    Map<String,Object> item=read(r,"request");if(item==null)continue;
                    boolean participation=!cancelled&&item.get("attemptId").equals(r.getString("current_attempt_id"))&&"CONFIRMED".equals(r.getString("participation_state"));
                    item.put("username",r.getString("username"));item.put("nickname",r.getString("nickname"));
                    item.put("attemptVersion",r.getString("attempt_version"));item.put("hasParticipation",participation);
                    item.put("isCurrent",participation&&"PENDING".equals(item.get("state"))&&item.get("exitRequestId").equals(r.getString("pending_exit_request_id")));
                    items.add(item);
                } while(r.next());
                return Map.of("activityId",id,"processingClosed",closed,"items",items);
            },actor,id);
    }
    static Instant time(ResultSet r,String name) throws SQLException {
        LocalDateTime value=r.getObject(name,LocalDateTime.class);return value==null?null:value.toInstant(ZoneOffset.UTC);
    }
    static ApiFailure missing() { return new ApiFailure(404,"NOT_FOUND","未找到活动或本人的退出申请",Map.of()); }
}
