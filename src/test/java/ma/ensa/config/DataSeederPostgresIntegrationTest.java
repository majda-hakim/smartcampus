package ma.ensa.config;

import jakarta.persistence.EntityManager;
import ma.ensa.entity.Booking;
import ma.ensa.entity.Facility;
import ma.ensa.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test d'intégration complet avec PostgreSQL (campus_booking).
 * Activé lorsque la variable d'environnement SPRING_DATASOURCE_PASSWORD est renseignée.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_PASSWORD", matches = ".+")
class DataSeederPostgresIntegrationTest {

    @Autowired
    private DataSeeder dataSeeder;

    @Autowired
    private EntityManager entityManager;

    @Test
    void dataSeederPersistsAndRemainsIdempotentInPostgres() {
        dataSeeder.seed();

        Long usersBefore = entityManager.createQuery("SELECT COUNT(u) FROM User u", Long.class).getSingleResult();
        Long facilitiesBefore = entityManager.createQuery("SELECT COUNT(f) FROM Facility f", Long.class).getSingleResult();
        Long bookingsBefore = entityManager.createQuery("SELECT COUNT(b) FROM Booking b", Long.class).getSingleResult();

        assertThat(usersBefore).isGreaterThanOrEqualTo(5L);
        assertThat(facilitiesBefore).isGreaterThanOrEqualTo(7L);
        assertThat(bookingsBefore).isGreaterThanOrEqualTo(8L);

        dataSeeder.seed();

        Long usersAfter = entityManager.createQuery("SELECT COUNT(u) FROM User u", Long.class).getSingleResult();
        Long facilitiesAfter = entityManager.createQuery("SELECT COUNT(f) FROM Facility f", Long.class).getSingleResult();
        Long bookingsAfter = entityManager.createQuery("SELECT COUNT(b) FROM Booking b", Long.class).getSingleResult();

        assertThat(usersAfter).isEqualTo(usersBefore);
        assertThat(facilitiesAfter).isEqualTo(facilitiesBefore);
        assertThat(bookingsAfter).isEqualTo(bookingsBefore);
    }
}
