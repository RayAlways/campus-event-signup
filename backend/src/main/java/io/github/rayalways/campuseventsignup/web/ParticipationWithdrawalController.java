package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.ParticipationWithdrawalService;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ParticipationWithdrawalController {
    private final ParticipationWithdrawalService service;
    public ParticipationWithdrawalController(ParticipationWithdrawalService service) { this.service = service; }
    @PostMapping("/api/activities/{id}/registrations/{attempt}/withdraw")
    ResponseEntity<?> withdraw(@PathVariable String id, @PathVariable String attempt,
            @RequestHeader(value="Idempotency-Key", required=false) String key, @RequestBody Map<String,Object> body,
            Authentication auth, HttpServletRequest request) {
        if (!request.getParameterMap().isEmpty()) throw new ApiFailure(400, "VALIDATION_ERROR", "撤回不接受查询参数", Map.of());
        var result = service.withdraw(((User)auth.getPrincipal()).userId(), id, attempt, key, body);
        var response = ResponseEntity.status(result.status()).header("Cache-Control", "no-store");
        if (result.replayed()) response.header("Idempotency-Replayed", "true");
        return response.body(Responses.success(result.data(), request));
    }
}
