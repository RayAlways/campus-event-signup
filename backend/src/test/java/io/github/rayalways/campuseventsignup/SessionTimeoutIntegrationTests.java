package io.github.rayalways.campuseventsignup;

import jakarta.servlet.http.HttpSession;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.*;
import static org.junit.jupiter.api.Assertions.*;

// These contexts deliberately have no listener or customizer that changes the session timeout.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(SessionTimeoutIntegrationTests.TimeoutFixture.class)
class SessionTimeoutIntegrationTests {
    @LocalServerPort int port;
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        RegistrationIntegrationTests.database(properties);
    }
    int expectedSeconds() { return 30 * 60; }
    @Test void applicationConfigurationSetsTheEffectiveSessionInterval() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/_test/session-interval"))
            .timeout(Duration.ofSeconds(10)).GET().build();
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertEquals(Integer.toString(expectedSeconds()), response.body());
    }
    @TestConfiguration static class TimeoutFixture {
        @Bean TimeoutProbe timeoutProbe() { return new TimeoutProbe(); }
    }
    @RestController static class TimeoutProbe {
        @GetMapping("/api/_test/session-interval") int interval(HttpSession session) {
            return session.getMaxInactiveInterval();
        }
    }
}

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "CAMPUS_SESSION_TIMEOUT=7m")
class ConfiguredSessionTimeoutIntegrationTests extends SessionTimeoutIntegrationTests {
    @Override int expectedSeconds() { return 7 * 60; }
}
