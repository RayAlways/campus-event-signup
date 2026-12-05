package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.identity.RegistrationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final RegistrationService registrations;
    public AuthController(RegistrationService registrations) { this.registrations = registrations; }

    @GetMapping("/csrf")
    public Map<String, Object> csrf(CsrfToken csrf, HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Responses.success(Map.of("token", csrf.getToken(), "headerName", csrf.getHeaderName()), request);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> register(@RequestBody Map<String, Object> input,
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Responses.success(registrations.register(input), request);
    }
}