package ma.ensa;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.TimeZone;

@SpringBootApplication
@EnableAsync
@RestController
public class Application {

    public static void main(String[] args) {
        // Fuseau unique pour toute la JVM (local, Docker, Kubernetes) : avec
        // hibernate.jdbc.time_zone=UTC, les heures (LocalTime) et horodatages sont
        // ainsi lus et écrits sans décalage, quel que soit le fuseau de la machine.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(Application.class, args);
    }

    @GetMapping("/")
    public String accueil() {
        return "SmartCampus API is running!";
    }

    @GetMapping("/api/health")
    public String health() {
        return "OK";
    }
}