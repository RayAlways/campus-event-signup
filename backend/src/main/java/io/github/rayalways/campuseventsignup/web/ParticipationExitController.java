package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.*;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ParticipationExitController {
    private final ParticipationExitService service;
    public ParticipationExitController(ParticipationExitService service) { this.service = service; }

    @PostMapping("/api/activities/{id}/registrations/{attempt}/exit")
    ResponseEntity<?> exit(@PathVariable String id, @PathVariable String attempt,
            @RequestHeader(value="Idempotency-Key",required=false) String key,
            @RequestBody Map<String,Object> input, Authentication auth, HttpServletRequest request) {
        if (!request.getParameterMap().isEmpty()) throw DraftFields.invalid(Map.of("request", "退出不接受身份或其他查询参数"));
        var result = service.exit(((User) auth.getPrincipal()).userId(), id, attempt, key, input);
        var response = ResponseEntity.status(result.status()).header("Cache-Control", "no-store");
        if (result.replayed()) response.header("Idempotency-Replayed", "true");
        return response.body(Responses.success(result.data(), request));
    }
}
