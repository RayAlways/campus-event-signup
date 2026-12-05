package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.PublishService;
import io.github.rayalways.campuseventsignup.activity.PublicActivityReader;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ActivityController {
    private final PublishService activities;
    private final PublicActivityReader reader;
    public ActivityController(PublishService activities,PublicActivityReader reader){this.activities=activities;this.reader=reader;}
    @GetMapping("/api/activities")
    ResponseEntity<?> list(HttpServletRequest request) {
        return ResponseEntity.ok().header("Cache-Control","no-store").body(Responses.success(reader.list(),request));
    }
    @PostMapping("/api/activities/{id}/publish")
    ResponseEntity<?> publish(@PathVariable String id,@RequestBody Map<String,Object> input,
            @RequestHeader(value="Idempotency-Key",required=false)String key,Authentication auth,HttpServletRequest request) {
        var result=activities.publish(((User)auth.getPrincipal()).userId(),id,key,input);
        var response=ResponseEntity.status(result.status()).header("Cache-Control","no-store");
        if(result.replayed())response.header("Idempotency-Replayed","true");
        return response.body(Responses.success(result.data(),request));
    }
    @GetMapping("/api/activities/{id}")
    ResponseEntity<?> detail(@PathVariable String id,HttpServletRequest request) {
        return ResponseEntity.ok().header("Cache-Control","no-store").body(Responses.success(activities.publicActivity(id),request));
    }
}
