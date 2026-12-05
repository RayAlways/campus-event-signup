package io.github.rayalways.campuseventsignup.web;

import java.io.IOException;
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
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class SecurityConfiguration {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean UserDetailsService noLoginYet() {
        return username -> { throw new UsernameNotFoundException("Login is not implemented in Story 1.1"); };
    }
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper json) throws Exception {
        HttpSessionCsrfTokenRepository csrf = new HttpSessionCsrfTokenRepository();
        csrf.setHeaderName("X-CSRF-TOKEN");
        return http
            .csrf(config -> config.csrfTokenRepository(csrf))
            .authorizeHttpRequests(config -> config.anyRequest().permitAll())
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