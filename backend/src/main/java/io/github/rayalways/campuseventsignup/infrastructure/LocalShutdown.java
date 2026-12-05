package io.github.rayalways.campuseventsignup.infrastructure;

import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LocalShutdown {
    @Bean
    ApplicationRunner localShutdownSignal(ConfigurableApplicationContext context,
            @Value("${campus.shutdown-file:}") String signalFile) {
        return arguments -> {
            if (signalFile.isBlank()) return;
            Path signal = Path.of(signalFile).toAbsolutePath().normalize();
            // Optional local process control, with no network shutdown endpoint.
            Thread.ofPlatform().daemon(true).name("local-shutdown-signal").start(() -> {
                try {
                    while (context.isActive()) {
                        if (Files.exists(signal)) {
                            Files.delete(signal);
                            context.close();
                            return;
                        }
                        Thread.sleep(250);
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (java.io.IOException failure) {
                    // The controlling script reports a timeout; never force-stop or log private paths.
                }
            });
        };
    }
}