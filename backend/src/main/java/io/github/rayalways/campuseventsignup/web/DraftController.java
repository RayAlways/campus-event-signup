package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.DraftService;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class DraftController {
    private final DraftService drafts;
    public DraftController(DraftService drafts) { this.drafts=drafts; }
    @GetMapping("/api/me/activity-drafts")
    ResponseEntity<?> list(Authentication auth,HttpServletRequest request) { return ok(drafts.list(actor(auth)),request); }
    @GetMapping("/api/activities/{id}/draft")
    ResponseEntity<?> read(@PathVariable String id,Authentication auth,HttpServletRequest request) { return ok(drafts.read(actor(auth),id),request); }
    @PostMapping("/api/activities/drafts")
    ResponseEntity<?> create(@RequestBody Map<String,Object> input,@RequestHeader(value="Idempotency-Key",required=false) String key,
            Authentication auth,HttpServletRequest request) { return saved(drafts.save(actor(auth),null,key,input),request); }
    @PutMapping("/api/activities/{id}/draft")
    ResponseEntity<?> update(@PathVariable String id,@RequestBody Map<String,Object> input,
            @RequestHeader(value="Idempotency-Key",required=false) String key,Authentication auth,HttpServletRequest request) {
        return saved(drafts.save(actor(auth),id,key,input),request);
    }
    private static String actor(Authentication auth) { return ((User)auth.getPrincipal()).userId(); }
    private static ResponseEntity<?> ok(Object data,HttpServletRequest request) {
        return ResponseEntity.ok().header("Cache-Control","no-store").body(Responses.success(data,request));
    }
    private static ResponseEntity<?> saved(DraftService.Result result,HttpServletRequest request) {
        var response=ResponseEntity.status(result.status()).header("Cache-Control","no-store");
        if(result.replayed()) response.header("Idempotency-Replayed","true");
        return response.body(Responses.success(result.data(),request));
    }
}
