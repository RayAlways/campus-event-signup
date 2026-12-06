package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.*;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ParticipationHistoryController {
    private final ParticipationHistoryReader reader;
    public ParticipationHistoryController(ParticipationHistoryReader reader){this.reader=reader;}
    @GetMapping("/api/my/participations")
    ResponseEntity<?> list(Authentication auth,HttpServletRequest request){
        check(request);return response(reader.list(((User)auth.getPrincipal()).userId()),request);
    }
    @GetMapping("/api/activities/{id}/my-participation/history")
    ResponseEntity<?> history(@PathVariable String id,Authentication auth,HttpServletRequest request){
        check(request);return response(reader.history(((User)auth.getPrincipal()).userId(),id),request);
    }
    private static void check(HttpServletRequest request){if(!request.getParameterMap().isEmpty())throw DraftFields.invalid(Map.of("request","本人记录不接受身份、筛选或分页参数"));}
    private static ResponseEntity<?> response(Map<String,Object> data,HttpServletRequest request){return ResponseEntity.ok().header("Cache-Control","no-store").body(Responses.success(data,request));}
}
