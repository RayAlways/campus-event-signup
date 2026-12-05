package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.identity.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final RegistrationService registrations;
    private final AccountLookup accounts;
    private final PasswordEncoder passwords;
    private final SecurityContextRepository contexts;
    private final SessionAuthenticationStrategy sessions;
    private final LogoutHandler logout;
    private final String missingAccountHash;

    public AuthController(RegistrationService registrations, AccountLookup accounts, PasswordEncoder passwords,
            SecurityContextRepository contexts, SessionAuthenticationStrategy sessions, LogoutHandler logout) {
        this.registrations = registrations;
        this.accounts = accounts;
        this.passwords = passwords;
        this.contexts = contexts;
        this.sessions = sessions;
        this.logout = logout;
        this.missingAccountHash = passwords.encode("missing-account-comparison");
    }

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

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public Map<String, Object> login(@RequestBody(required = false) MultiValueMap<String, String> form,
            HttpServletRequest request, HttpServletResponse response) {
        Map<String, String> input = form == null ? Map.of() : form.toSingleValueMap();
        String username = RegistrationService.loginUsername(input.get("username"), input.get("password"));
        AccountLookup.Account account = accounts.findByUsername(username).orElse(null);
        boolean matches = passwords.matches(input.get("password"), account == null ? missingAccountHash : account.passwordHash());
        if (!matches || account == null) {
            throw new ApiFailure(401, "INVALID_CREDENTIALS", "用户名或密码错误", Map.of());
        }
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(account.user(), null, List.of());
        sessions.onAuthentication(authentication, request, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        response.setHeader("Cache-Control", "no-store");
        return Responses.success(account.user(), request);
    }

    @GetMapping("/me")
    public Map<String, Object> me(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Responses.success((User) authentication.getPrincipal(), request);
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        logout.logout(request, response, authentication);
        response.setHeader("Cache-Control", "no-store");
        return Responses.success(Map.of("authenticated", false), request);
    }
}
