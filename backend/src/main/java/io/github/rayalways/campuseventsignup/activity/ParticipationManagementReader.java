package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;

@Service
public class ParticipationManagementReader {
    private final JdbcTemplate jdbc;
    private final PublicActivityReader publicReader;
    public ParticipationManagementReader(JdbcTemplate jdbc,PublicActivityReader publicReader){this.jdbc=jdbc;this.publicReader=publicReader;}
    public Map<String,Object> read(String actor,String rawId){
        String id=DraftFields.positiveId(rawId,"activityId");
        // One InnoDB statement supplies ownership, activity, counts, history and current pointers.
        return jdbc.query("""
            SELECT a.*,o.nickname,UTC_TIMESTAMP(6) AS read_time,
              (SELECT COUNT(*) FROM registration_attempts x WHERE x.activity_id=a.activity_id AND x.state='CONFIRMED') AS confirmed_count,
              s.current_attempt_id,r.attempt_id,r.state AS attempt_state,r.submitted_at,r.application_seq,r.version AS attempt_version,r.participation_reviewed_at,r.participation_review_reason,r.withdrawn_at,r.exited_at,r.pending_exit_request_id,
              u.username,u.nickname AS participant_nickname
            FROM activities a JOIN users o ON o.user_id=a.owner_id
              LEFT JOIN participation_slots s ON s.activity_id=a.activity_id AND a.owner_id=?
              LEFT JOIN registration_attempts r ON r.slot_id=s.slot_id
              LEFT JOIN users u ON u.user_id=s.user_id
            WHERE a.activity_id=? ORDER BY r.submitted_at ASC,r.application_seq ASC
            """,(ResultSetExtractor<Map<String,Object>>) r->{
                if(!r.next())throw missing();
                boolean owner=actor.equals(r.getString("owner_id"));
                if("DRAFT".equals(r.getString("status"))){
                    if(!owner)throw missing();
                    throw new ApiFailure(409,"ACTIVITY_NOT_PUBLISHED","活动尚未发布，暂不能查看参加管理",Map.of());
                }
                if(!Set.of("PUBLISHED","CANCELLED").contains(r.getString("status")) || r.getObject("published_at")==null)throw missing();
                if(!owner)throw new ApiFailure(403,"FORBIDDEN","只有活动发起者可以查看申请与名单",Map.of());
                Map<String,Object> activity=publicReader.project(r,0);
                List<Map<String,Object>> applications=new ArrayList<>(),roster=new ArrayList<>();
                int pending=0,waiting=0;
                do{
                    String attemptId=r.getString("attempt_id");if(attemptId==null)continue;
                    boolean current=attemptId.equals(r.getString("current_attempt_id"));String state=r.getString("attempt_state");
                    Map<String,Object> item=new LinkedHashMap<>();
                    item.put("attemptId",attemptId);item.put("activityId",id);item.put("state",state);
                    item.put("submittedAt",r.getObject("submitted_at",LocalDateTime.class).toInstant(ZoneOffset.UTC).toString());item.put("applicationSeq",r.getString("application_seq"));item.put("version",r.getString("attempt_version"));
                    item.put("pendingExitRequestId",r.getString("pending_exit_request_id"));item.put("isCurrent",current);item.put("username",r.getString("username"));item.put("nickname",r.getString("participant_nickname"));LocalDateTime reviewed=r.getObject("participation_reviewed_at",LocalDateTime.class);item.put("participationReviewedAt",reviewed==null?null:reviewed.toInstant(ZoneOffset.UTC).toString());item.put("participationReviewReason",r.getString("participation_review_reason"));LocalDateTime withdrawn=r.getObject("withdrawn_at",LocalDateTime.class);item.put("withdrawnAt",withdrawn==null?null:withdrawn.toInstant(ZoneOffset.UTC).toString());LocalDateTime exited=r.getObject("exited_at",LocalDateTime.class);item.put("exitedAt",exited==null?null:exited.toInstant(ZoneOffset.UTC).toString());item.put("exitRequest",null);applications.add(item);
                    if(!current)continue;
                    if("PENDING".equals(state))pending++;if("WAITLISTED".equals(state))waiting++;
                    if("CONFIRMED".equals(state)){
                        Map<String,Object> entry=new LinkedHashMap<>();for(String field:List.of("attemptId","username","nickname","state","version","exitRequest"))entry.put(field,item.get(field));roster.add(entry);
                    }
                }while(r.next());
                int confirmed=(int)activity.get("confirmedCount");
                if(confirmed!=roster.size())throw new ApiFailure(500,"INTERNAL_ERROR","活动名单数据异常，请稍后重试",Map.of());
                Map<String,Object> summary=new LinkedHashMap<>(Map.of("capacity",activity.get("capacity"),"confirmedCount",confirmed,"pendingCount",pending,"waitlistedCount",waiting));
                summary.put("availableSeats",activity.get("availableSeats"));
                return Map.of("activity",activity,"summary",summary,"applications",applications,"roster",roster);
            },actor,id);
    }
    private static ApiFailure missing(){return new ApiFailure(404,"NOT_FOUND","未找到可管理的活动",Map.of());}
}
