package ma.ensa.config;

import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.AcademicDepartmentRepository;
import ma.ensa.repository.AcademicGroupRepository;
import ma.ensa.repository.FacilityRepository;
import ma.ensa.repository.UserRepository;
import ma.ensa.entity.Facility;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Vérifie sur une vraie base PostgreSQL que le DataSeeder est idempotent.
 * Activé seulement si TEST_DATABASE_URL est défini (même convention que BookingServiceIntegrationTest) ;
 * la transaction de test est annulée à la fin, la base n'est donc pas modifiée.
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "TEST_DATABASE_URL", matches = ".+")
class DataSeederPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("TEST_DATABASE_URL"));
        registry.add("spring.datasource.username", () -> envOr("TEST_DATABASE_USERNAME", "smart"));
        registry.add("spring.datasource.password", () -> envOr("TEST_DATABASE_PASSWORD", ""));
    }

    private static String envOr(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    @Autowired private UserRepository userRepository;
    @Autowired private FacilityRepository facilityRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private AcademicDepartmentRepository departmentRepository;
    @Autowired private AcademicGroupRepository groupRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void secondRunInsertsNothing() {
        // Instancié à la main : le runner (app.seed.enabled) reste désactivé, rien n'est validé hors transaction.
        DataSeeder dataSeeder = new DataSeeder(userRepository, departmentRepository, groupRepository,
                facilityRepository, bookingRepository,
                passwordEncoder, transactionManager, "integration-admin", "integration-teacher-karim",
                "integration-teacher-salma", "integration-student-amal", "integration-student-youssef");
        dataSeeder.seed();
        long users = userRepository.count();
        long facilities = facilityRepository.count();
        long bookings = bookingRepository.count();

        assertThat(userRepository.findByEmail(DataSeeder.ADMIN_EMAIL)).isPresent();
        assertThat(facilities).isGreaterThanOrEqualTo(2);
        List<Facility> seededLaboratories = facilityRepository.findAll().stream()
                .filter(facility -> facility.getName().startsWith("LIPIM")
                        || facility.getName().startsWith("LASTI"))
                .toList();
        assertThat(seededLaboratories).hasSize(2);
        assertThat(seededLaboratories).allSatisfy(facility ->
                assertThat(facility.getAcademicDepartments()).hasSizeGreaterThanOrEqualTo(2));
        List<Facility> seededClassrooms = facilityRepository.findAll().stream()
                .filter(facility -> facility.getAcademicGroup() != null)
                .toList();
        assertThat(seededClassrooms).hasSize(15);
        assertThat(seededClassrooms).allSatisfy(facility ->
                assertThat(facility.getAcademicGroup().getGroupCode()).isEqualTo(facility.getName()));
        assertThat(departmentRepository.count()).isGreaterThanOrEqualTo(4);
        assertThat(groupRepository.count()).isGreaterThanOrEqualTo(15);

        DataSeeder.SeedResult second = dataSeeder.seed();

        assertThat(second).isEqualTo(new DataSeeder.SeedResult(0, 0, 0, 0, 0));
        assertThat(userRepository.count()).isEqualTo(users);
        assertThat(facilityRepository.count()).isEqualTo(facilities);
        assertThat(bookingRepository.count()).isEqualTo(bookings);
    }
}
