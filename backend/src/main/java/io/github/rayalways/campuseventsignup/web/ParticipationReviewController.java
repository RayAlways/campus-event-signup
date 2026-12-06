package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.ParticipationReviewService;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ParticipationReviewController {
    private final ParticipationReviewService service;
    public ParticipationReviewController(ParticipationReviewService service){this.service=service;}
    @PostMapping("/api/activities/{id}/registrations/{attempt}/approve")
    ResponseEntity<?> approve(@PathVariable String id,@PathVariable String attempt,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,Authentication auth,HttpServletRequest request){return command(id,attempt,key,body,auth,request,true);}
    @PostMapping("/api/activities/{id}/registrations/{attempt}/reject")
    ResponseEntity<?> reject(@PathVariable String id,@PathVariable String attempt,@RequestHeader(value="Idempotency-Key",required=false)String key,@RequestBody Map<String,Object> body,Authentication auth,HttpServletRequest request){return command(id,attempt,key,body,auth,request,false);}
    private ResponseEntity<?> command(String id,String attempt,String key,Map<String,Object> body,Authentication auth,HttpServletRequest request,boolean approve){
        var r=service.review(((User)auth.getPrincipal()).userId(),id,attempt,key,body,approve);var response=ResponseEntity.status(r.status()).header("Cache-Control","no-store");if(r.replayed())response.header("Idempotency-Replayed","true");return response.body(Responses.success(r.data(),request));
    }
}
