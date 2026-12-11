package io.github.rayalways.campuseventsignup.activity;

import io.github.rayalways.campuseventsignup.web.ApiFailure;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;

@Service
public class ParticipationHistoryReader {
    private final JdbcTemplate jdbc;
    private final PublicActivityReader publicActivities;
    public ParticipationHistoryReader(JdbcTemplate jdbc,PublicActivityReader publicActivities){this.jdbc=jdbc;this.publicActivities=publicActivities;}
    private record Group(Map<String,Object> activity,Map<String,Object> mine,String submitted,String current,
                         LinkedHashMap<String,Map<String,Object>> attempts){}
    private List<Group> snapshot(String actor,String id){
        String sql="SELECT a.*,u.nickname,UTC_TIMESTAMP(6) AS read_time,s.current_attempt_id,"+
            "(SELECT COUNT(*) FROM registration_attempts p WHERE p.activity_id=a.activity_id AND p.state='CONFIRMED') AS confirmed_count,"+
            EnrollmentService.ownColumns()+","+EnrollmentService.attemptColumns("r","history")+","+ExitRequestReader.columns("e","exit")+" "+
            "FROM activities a JOIN users u ON u.user_id=a.owner_id "+
            "LEFT JOIN participation_slots s ON s.activity_id=a.activity_id AND s.user_id=? "+
            EnrollmentService.ownJoins()+
            " LEFT JOIN registration_attempts r ON r.slot_id=s.slot_id AND r.activity_id=a.activity_id "+
            "LEFT JOIN exit_requests e ON e.attempt_id=r.attempt_id AND e.activity_id=r.activity_id "+
            "WHERE a.published_at IS NOT NULL AND a.status IN ('PUBLISHED','CANCELLED') "+
            (id==null?"AND s.slot_id IS NOT NULL ":"AND a.activity_id=? ")+
            "ORDER BY l.submitted_at DESC,a.activity_id DESC,r.submitted_at DESC,r.application_seq DESC,e.submitted_at DESC,e.exit_request_id DESC";
        Object[] parameters=id==null?new Object[]{actor}:new Object[]{actor,id};
        return jdbc.query(sql,(ResultSetExtractor<List<Group>>) rows->{
            LinkedHashMap<String,Group> groups=new LinkedHashMap<>();
            while(rows.next()){
                String activity=rows.getString("activity_id");
                Group group=groups.get(activity);
                if(group==null){
                    var mine=EnrollmentService.projectMine(rows,activity,actor);
                    @SuppressWarnings("unchecked") Map<String,Object> latest=(Map<String,Object>)mine.get("latestAttempt");
                    group=new Group(publicActivities.project(rows,0),mine,latest==null?null:(String)latest.get("submittedAt"),
                        rows.getString("current_attempt_id"),new LinkedHashMap<>());groups.put(activity,group);
                }
                String attemptId=rows.getString("history_id");if(attemptId==null)continue;
                Map<String,Object> entry=group.attempts.get(attemptId);
                if(entry==null){
                    var attempt=EnrollmentService.readAttempt(rows,"history",activity,attemptId.equals(group.current));
                    entry=new LinkedHashMap<>();entry.put("attempt",attempt);entry.put("isCurrent",attemptId.equals(group.current));
                    entry.put("participationReviewedAt",attempt.get("participationReviewedAt"));entry.put("participationReviewReason",attempt.get("participationReviewReason"));
                    entry.put("endedAt",switch((String)attempt.get("state")){
                        case "WITHDRAWN" -> attempt.get("withdrawnAt");
                        case "EXITED" -> attempt.get("exitedAt");
                        case "CLOSED_ACTIVITY_CANCELLED" -> group.activity.get("cancelledAt");
                        default -> null;
                    });
                    entry.put("exitRequests",new ArrayList<Map<String,Object>>());group.attempts.put(attemptId,entry);
                }
                Map<String,Object> exit=ExitRequestReader.read(rows,"exit");
                if(exit!=null){@SuppressWarnings("unchecked") var exits=(List<Map<String,Object>>)entry.get("exitRequests");exits.add(exit);}
            }
            return new ArrayList<>(groups.values());
        },parameters);
    }
    public Map<String,Object> list(String actor){
        List<Map<String,Object>> items=new ArrayList<>();
        for(Group g:snapshot(actor,null)){
            Map<String,Object> item=new LinkedHashMap<>();item.put("activity",g.activity);item.put("myParticipation",g.mine);item.put("latestSubmittedAt",g.submitted);items.add(item);
        }
        return Map.of("items",items);
    }
    public Map<String,Object> history(String actor,String rawId){
        String id=DraftFields.positiveId(rawId,"activityId");var groups=snapshot(actor,id);
        if(groups.isEmpty())throw new ApiFailure(404,"NOT_FOUND","未找到活动",Map.of());
        Group g=groups.getFirst();Map<String,Object> result=new LinkedHashMap<>();
        result.put("activityId",id);result.put("currentAttemptId",g.current);result.put("items",new ArrayList<>(g.attempts.values()));return result;
    }
}
