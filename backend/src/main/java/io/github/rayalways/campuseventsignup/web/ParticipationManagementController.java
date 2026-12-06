package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.*;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ParticipationManagementController {
    private final ParticipationManagementReader reader;
    public ParticipationManagementController(ParticipationManagementReader reader){this.reader=reader;}
    @GetMapping("/api/activities/{id}/participation-management")
    ResponseEntity<?> read(@PathVariable String id,Authentication auth,HttpServletRequest request){
        if(!request.getParameterMap().isEmpty())throw DraftFields.invalid(Map.of("request","参加管理不接受身份或其他查询参数"));
        return ResponseEntity.ok().header("Cache-Control","no-store").body(Responses.success(reader.read(((User)auth.getPrincipal()).userId(),id),request));
    }
}
