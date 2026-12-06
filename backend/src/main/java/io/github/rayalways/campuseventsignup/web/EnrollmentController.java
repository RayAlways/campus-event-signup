package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.EnrollmentService;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class EnrollmentController {
    private final EnrollmentService service;
    public EnrollmentController(EnrollmentService service){this.service=service;}
    @PostMapping("/api/activities/{id}/registrations")
    ResponseEntity<?> enroll(@PathVariable String id,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> input,Authentication auth,HttpServletRequest request){
        var result=service.enroll(((User)auth.getPrincipal()).userId(),id,key,input);var response=ResponseEntity.status(result.status()).header("Cache-Control","no-store");
        if(result.replayed())response.header("Idempotency-Replayed","true");return response.body(Responses.success(result.data(),request));
    }
    @GetMapping("/api/activities/{id}/my-participation")
    ResponseEntity<?> mine(@PathVariable String id,Authentication auth,HttpServletRequest request){
        if(!request.getParameterMap().isEmpty())throw io.github.rayalways.campuseventsignup.activity.DraftFields.invalid(Map.of("request","本人状态不接受身份或其他查询参数"));
        return ResponseEntity.ok().header("Cache-Control","no-store").body(Responses.success(service.mine(((User)auth.getPrincipal()).userId(),id),request));
    }
}
