package io.github.rayalways.campuseventsignup.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

public final class Responses {
    private Responses() {}
    public static Map<String, Object> success(Object data, HttpServletRequest request) {
        return Map.of("data", data, "requestId", request.getAttribute("requestId"));
    }
    public static Map<String, Object> error(String code, String message, Map<String, ?> details, HttpServletRequest request) {
        return Map.of("error", Map.of("code", code, "message", message, "details", details),
            "requestId", request.getAttribute("requestId"));
    }
}