package ua.obs.document;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import ua.obs.tls.HybridTls;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DocumentApplication {
    public static void main(String[] args) {
        HybridTls.require();
        SpringApplication.run(DocumentApplication.class, args);
    }
    @Bean Clock documentClock() { return Clock.systemUTC(); }
}
