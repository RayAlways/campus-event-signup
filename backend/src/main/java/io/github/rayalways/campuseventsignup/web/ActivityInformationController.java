package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.ActivityInformationService;
import io.github.rayalways.campuseventsignup.activity.DraftFields;
import io.github.rayalways.campuseventsignup.activity.DraftService;
import io.github.rayalways.campuseventsignup.identity.User;
import io.github.rayalways.campuseventsignup.notification.Notifications;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ActivityInformationController {
    private final ActivityInformationService activities;
    private final Notifications notifications;

    public ActivityInformationController(ActivityInformationService activities, Notifications notifications) {
        this.activities = activities;
        this.notifications = notifications;
    }

    @PatchMapping("/api/activities/{id}/info")
    ResponseEntity<?> update(@PathVariable String id, @RequestBody Map<String,Object> input,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            Authentication auth, HttpServletRequest request) {
        check(request);
        return mutation(activities.update(actor(auth), id, key, input), request);
    }

    @PutMapping("/api/activities/{id}/announcement")
    ResponseEntity<?> announce(@PathVariable String id, @RequestBody Map<String,Object> input,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            Authentication auth, HttpServletRequest request) {
        check(request);
        return mutation(activities.announce(actor(auth), id, key, input), request);
    }

    @PatchMapping("/api/activities/{id}/schedule")
    ResponseEntity<?> reschedule(@PathVariable String id, @RequestBody Map<String,Object> input,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            Authentication auth, HttpServletRequest request) {
        check(request);
        return mutation(activities.reschedule(actor(auth), id, key, input), request);
    }

    @PostMapping("/api/activities/{id}/exit-policy")
    ResponseEntity<?> changeExitPolicy(@PathVariable String id, @RequestBody Map<String,Object> input,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            Authentication auth, HttpServletRequest request) {
        check(request);
        return mutation(activities.changeExitPolicy(actor(auth), id, key, input), request);
    }

    @PostMapping("/api/activities/{id}/enrollment-mode")
    ResponseEntity<?> changeEnrollmentMode(@PathVariable String id, @RequestBody Map<String,Object> input,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            Authentication auth, HttpServletRequest request) {
        check(request);
        return mutation(activities.changeEnrollmentMode(actor(auth), id, key, input), request);
    }

    @PostMapping("/api/activities/{id}/capacity")
    ResponseEntity<?> changeCapacity(@PathVariable String id, @RequestBody Map<String,Object> input,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            Authentication auth, HttpServletRequest request) {
        check(request);
        return mutation(activities.changeCapacity(actor(auth), id, key, input), request);
    }

    @PostMapping("/api/activities/{id}/cancel")
    ResponseEntity<?> cancel(@PathVariable String id, @RequestBody Map<String,Object> input,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            Authentication auth, HttpServletRequest request) {
        check(request);
        return mutation(activities.cancel(actor(auth), id, key, input), request);
    }

    private static ResponseEntity<?> mutation(DraftService.Result result, HttpServletRequest request) {
        var response = ResponseEntity.status(result.status()).header("Cache-Control", "no-store");
        if (result.replayed()) response.header("Idempotency-Replayed", "true");
        return response.body(Responses.success(result.data(), request));
    }

    @GetMapping("/api/activities/{id}/changes")
    ResponseEntity<?> changes(@PathVariable String id, Authentication auth, HttpServletRequest request) {
        check(request);
        return response(activities.changes(actor(auth), id), request);
    }

    @GetMapping("/api/my/notifications")
    ResponseEntity<?> inbox(Authentication auth, HttpServletRequest request) {
        check(request);
        return response(notifications.inbox(actor(auth)), request);
    }

    @PostMapping("/api/my/notifications/{id}/read")
    ResponseEntity<?> markRead(@PathVariable String id, @RequestBody(required = false) byte[] body,
            Authentication auth, HttpServletRequest request) {
        check(request);
        if (body != null && body.length != 0) throw DraftFields.invalid(Map.of("request", "标记已读不接受载荷"));
        return response(notifications.markRead(actor(auth), id), request);
    }

    private static String actor(Authentication auth) {
        return ((User) auth.getPrincipal()).userId();
    }

    private static void check(HttpServletRequest request) {
        if (request.getQueryString() != null) throw DraftFields.invalid(Map.of("request", "此接口不接受查询参数"));
    }

    private static ResponseEntity<?> response(Map<String,Object> data, HttpServletRequest request) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(Responses.success(data, request));
    }
}
