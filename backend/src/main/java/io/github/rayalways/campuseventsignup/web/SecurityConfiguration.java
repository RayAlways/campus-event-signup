package io.github.rayalways.campuseventsignup.web;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.authentication.logout.*;
import org.springframework.security.web.csrf.*;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class SecurityConfiguration {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    // Authentication is performed by the CSRF-protected form endpoint; suppress generated default credentials.
    @Bean UserDetailsService noDefaultUser() {
        return username -> { throw new UsernameNotFoundException("Use the account login endpoint"); };
    }
    @Bean HttpSessionCsrfTokenRepository csrfRepository() {
        HttpSessionCsrfTokenRepository csrf = new HttpSessionCsrfTokenRepository();
        csrf.setHeaderName("X-CSRF-TOKEN");
        return csrf;
    }
    @Bean SecurityContextRepository securityContexts() { return new HttpSessionSecurityContextRepository(); }
    @Bean SessionAuthenticationStrategy loginSessionStrategy(HttpSessionCsrfTokenRepository csrf) {
        return new CompositeSessionAuthenticationStrategy(List.of(
            new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(csrf)));
    }
    @Bean LogoutHandler sessionLogout(SecurityContextRepository contexts, HttpSessionCsrfTokenRepository csrf) {
        SecurityContextLogoutHandler security = new SecurityContextLogoutHandler();
        security.setSecurityContextRepository(contexts);
        return new CompositeLogoutHandler(new CsrfLogoutHandler(csrf), security,
            new CookieClearingLogoutHandler("JSESSIONID"));
    }
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper json,
            HttpSessionCsrfTokenRepository csrf, SecurityContextRepository contexts) throws Exception {
        return http
            .csrf(config -> config.csrfTokenRepository(csrf))
            .securityContext(config -> config.securityContextRepository(contexts))
            .authorizeHttpRequests(config -> config
                .requestMatchers("/api/activities/*/info", "/api/activities/*/announcement", "/api/activities/*/schedule",
                    "/api/activities/*/exit-policy", "/api/activities/*/enrollment-mode", "/api/activities/*/capacity",
                    "/api/activities/*/cancel", "/api/activities/*/changes",
                    "/api/my/notifications", "/api/my/notifications/*/read").authenticated()
                .requestMatchers("/api/activities/*/exit-requests/*/approve", "/api/activities/*/exit-requests/*/reject").authenticated()
                .requestMatchers("/api/activities/*/registrations/*/exit-requests", "/api/activities/*/exit-requests", "/api/activities/*/exit-requests/*/withdraw").authenticated()
                .requestMatchers("/api/activities/*/registrations/*/approve", "/api/activities/*/registrations/*/reject", "/api/activities/*/registrations/*/withdraw", "/api/activities/*/registrations/*/exit").authenticated()
                .requestMatchers("/api/my/participations", "/api/activities/*/my-participation/history").authenticated()
                .requestMatchers("/api/activities/*/registrations", "/api/activities/*/my-participation", "/api/activities/*/participation-management", "/api/activities/*/publish").authenticated()
                .requestMatchers("/api/activities/drafts", "/api/me/activity-drafts", "/api/activities/*/draft").authenticated()
                .requestMatchers("/api/auth/me", "/api/auth/logout", "/api/_test/protected-write").authenticated()
                .anyRequest().permitAll())
            .formLogin(config -> config.disable())
            .httpBasic(config -> config.disable())
            .logout(config -> config.disable())
            .requestCache(config -> config.disable())
            .exceptionHandling(config -> config
                .authenticationEntryPoint((request, response, exception) ->
                    write(json, request, response, 401, "UNAUTHENTICATED", "请先登录"))
                .accessDeniedHandler((request, response, exception) -> {
                    boolean invalidCsrf = exception instanceof CsrfException;
                    write(json, request, response, 403, invalidCsrf ? "CSRF_INVALID" : "FORBIDDEN",
                        invalidCsrf ? "安全令牌无效，请重新提交" : "没有操作权限");
                }))
            .build();
    }
    private static void write(ObjectMapper json, HttpServletRequest request, HttpServletResponse response,
            int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(json.writeValueAsString(Responses.error(code, message, Map.of(), request)));
    }
}
