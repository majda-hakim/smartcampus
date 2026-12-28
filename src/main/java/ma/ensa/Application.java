package ma.ensa;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.TimeZone;

@SpringBootApplication
@EnableAsync
@EnableScheduling
@RestController
public class Application {

    private final JdbcTemplate jdbcTemplate;

    public Application(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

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

    @GetMapping("/api/health/live")
    public String liveness() {
        return "OK";
    }

    @GetMapping("/api/health/ready")
    public ResponseEntity<String> readiness() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return ResponseEntity.ok("READY");
        } catch (org.springframework.dao.DataAccessException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body("NOT_READY");
        }
    }
}