package ma.ensa.service;

import ma.ensa.dto.request.BookingRequest;
import ma.ensa.dto.request.UpdateBookingRequest;
import ma.ensa.dto.response.BookingResponse;
import ma.ensa.entity.Facility;
import ma.ensa.entity.User;
import ma.ensa.repository.FacilityRepository;
import ma.ensa.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Test d'intégration : BookingService avec une vraie base PostgreSQL.
 * Il exécute réellement les requêtes de BookingRepository et le verrou sur la salle,
 * ce que les tests unitaires (base simulée) ne peuvent pas vérifier.
 *
 * Ignoré par défaut. Pour le lancer, indiquer une base de test (elle peut être vide,
 * les tables sont créées automatiquement ; tout est annulé à la fin de chaque test) :
 *
 *     docker run -d --name smartcampus-db-test -e POSTGRES_DB=smartcampus \
 *     -e POSTGRES_USER=smart -e POSTGRES_PASSWORD=REPLACE_WITH_LOCAL_TEST_PASSWORD -p 5433:5432 postgres:16-alpine
 *   TEST_DATABASE_URL=jdbc:postgresql://localhost:5433/smartcampus mvn test
 *
 * (identifiants : TEST_DATABASE_USERNAME / TEST_DATABASE_PASSWORD, seul le nom d'utilisateur a une valeur par défaut)
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "TEST_DATABASE_URL", matches = ".+")
class BookingServiceIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("TEST_DATABASE_URL"));
        registry.add("spring.datasource.username", () -> envOr("TEST_DATABASE_USERNAME", "smart"));
        registry.add("spring.datasource.password", () -> envOr("TEST_DATABASE_PASSWORD", ""));
    }

    @Autowired private BookingService bookingService;
    @Autowired private UserRepository userRepository;
    @Autowired private FacilityRepository facilityRepository;

    private User student;
    private Facility salle;
    private final LocalDate tomorrow = LocalDate.now(ZoneId.of("Africa/Casablanca")).plusDays(1);

    @BeforeEach
    void setUp() {
        student = userRepository.save(User.builder()
                .name("Étudiant test").email("it-" + UUID.randomUUID() + "@ensa.ma")
                .password("x").role(User.Role.STUDENT).isActive(true).build());
        salle = facilityRepository.save(Facility.builder()
                .name("Salle A (test)").location("Bloc A").capacity(30)
                .requiresApproval(false).isActive(true).build());
    }

    /** Scénario du bug corrigé : création d'une réservation (verrou sur la salle + contrôle de chevauchement). */
    @Test
    void creation_puisChevauchementRefuse() {
        BookingResponse created = bookingService.create(request("10:00", "12:00", 20), student);

        assertThat(created.getId()).isNotNull();
        assertThat(created.getStatus()).isEqualTo("confirmed");
        assertThat(created.getFacilityName()).isEqualTo("Salle A (test)");

        assertThatThrownBy(() -> bookingService.create(request("11:00", "13:00", 5), student))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));

        // Créneau qui se touche sans se chevaucher : accepté
        assertThat(bookingService.create(request("12:00", "13:00", 5), student).getStatus()).isEqualTo("confirmed");
    }

    @Test
    void consultationModificationAnnulation_avecLesVraiesRequetes() {
        BookingResponse created = bookingService.create(request("10:00", "12:00", 20), student);

        // Liste + statistiques (requêtes countByStatus / countUpcoming)
        Map<String, Object> all = bookingService.getAll(student);
        assertThat((java.util.List<?>) all.get("data")).hasSize(1);
        @SuppressWarnings("unchecked")
        Map<String, Object> stats = (Map<String, Object>) all.get("stats");
        assertThat(stats).containsEntry("total", 1L).containsEntry("confirmed", 1L).containsEntry("upcoming", 1L);

        // Modification de la date seule (findConflicts avec excludeId)
        UpdateBookingRequest move = new UpdateBookingRequest();
        move.setDate(tomorrow.plusDays(1));
        assertThat(bookingService.update(created.getId(), move, student).getDate()).isEqualTo(tomorrow.plusDays(1));

        // Annulation
        assertThat(bookingService.cancel(created.getId(), student).getStatus()).isEqualTo("cancelled");
        assertThat(bookingService.getById(created.getId(), student).getStatus()).isEqualTo("cancelled");
    }

    private BookingRequest request(String start, String end, int attendees) {
        return BookingRequest.builder().facilityId(salle.getId()).date(tomorrow)
                .startTime(start).endTime(end).attendees(attendees).purpose("Test d'intégration").build();
    }

    private static String envOr(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
