package ma.ensa.config;

import ma.ensa.entity.Booking;
import ma.ensa.entity.AcademicDepartment;
import ma.ensa.entity.AcademicGroup;
import ma.ensa.entity.Facility;
import ma.ensa.entity.User;
import ma.ensa.repository.AcademicDepartmentRepository;
import ma.ensa.repository.AcademicGroupRepository;
import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.FacilityRepository;
import ma.ensa.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DataSeederTest {

    private static final Set<String> API_TYPES =
            Set.of("room", "lab", "auditorium", "study_room", "sports", "gym", "other");

    @Mock private UserRepository userRepository;
    @Mock private AcademicDepartmentRepository departmentRepository;
    @Mock private AcademicGroupRepository groupRepository;
    @Mock private FacilityRepository facilityRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private PlatformTransactionManager transactionManager;

    private DataSeeder seeder;

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        lenient().when(departmentRepository.findAll()).thenReturn(List.of());
        lenient().when(departmentRepository.save(any(AcademicDepartment.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(groupRepository.findAll()).thenReturn(List.of());
        lenient().when(groupRepository.save(any(AcademicGroup.class))).thenAnswer(inv -> inv.getArgument(0));
        seeder = new DataSeeder(userRepository, departmentRepository, groupRepository, facilityRepository, bookingRepository,
                passwordEncoder, transactionManager, "admin-test", "teacher-karim-test",
                "teacher-salma-test", "student-amal-test", "student-youssef-test");
    }

    @Test
    void seedsUsersFacilitiesAndBookingsOnEmptyDatabase() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(passwordEncoder.encode(anyString())).thenAnswer(inv -> "$2a$hash-" + inv.getArgument(0));
        when(facilityRepository.findAll()).thenReturn(List.of());
        when(facilityRepository.save(any(Facility.class))).thenAnswer(inv -> inv.getArgument(0));
        DataSeeder.SeedResult result = seeder.seed();

        assertThat(result).isEqualTo(new DataSeeder.SeedResult(5, 4, 15, 22, 4));

        ArgumentCaptor<User> users = ArgumentCaptor.forClass(User.class);
        verify(userRepository, times(5)).save(users.capture());
        assertThat(users.getAllValues())
                .anyMatch(u -> u.getRole() == User.Role.ADMIN && DataSeeder.ADMIN_EMAIL.equals(u.getEmail()))
                .allMatch(u -> u.getPassword().startsWith("$2") && u.isActive());
        assertThat(users.getAllValues())
                .filteredOn(u -> u.getRole() == User.Role.STUDENT)
                .allSatisfy(u -> assertThat(u.getAcademicGroup()).isNotNull());

        ArgumentCaptor<AcademicDepartment> departments = ArgumentCaptor.forClass(AcademicDepartment.class);
        verify(departmentRepository, times(4)).save(departments.capture());
        assertThat(departments.getAllValues()).extracting(AcademicDepartment::getName).containsExactlyInAnyOrder(
                "Mathématiques et Informatique", "Génie des Procédés", "Génie Électrique",
                "Cybersécurité, Réseaux et Télécommunications");

        ArgumentCaptor<AcademicGroup> groups = ArgumentCaptor.forClass(AcademicGroup.class);
        verify(groupRepository, times(15)).save(groups.capture());
        assertThat(groups.getAllValues()).extracting(AcademicGroup::getGroupCode).contains(
                "C1", "C2", "C3", "Informatique 1", "Informatique 2",
                "E1", "E2", "E3", "E4", "A1", "A2", "A3", "A4", "B1", "B2");

        ArgumentCaptor<Facility> facilities = ArgumentCaptor.forClass(Facility.class);
        verify(facilityRepository, times(22)).save(facilities.capture());
        assertThat(facilities.getAllValues())
                .allMatch(f -> API_TYPES.contains(f.getFacilityType()), "types compatibles avec l'API Salles")
                .allMatch(Facility::isActive);
        assertThat(facilities.getAllValues()).extracting(Facility::getName)
                .containsExactlyInAnyOrderElementsOf(expectedFacilityNames());
        assertThat(facilities.getAllValues()).extracting(Facility::getFacilityType)
                .containsAll(API_TYPES);
        assertThat(facilities.getAllValues()).filteredOn(f -> "room".equals(f.getFacilityType()))
                .hasSize(15)
                .allSatisfy(facility -> {
                    assertThat(facility.getAcademicGroup()).isNotNull();
                    assertThat(facility.getAcademicGroup().getGroupCode()).isEqualTo(facility.getName());
                    assertThat(facility.getAcademicDepartment()).isEqualTo(facility.getAcademicGroup().getDepartment());
                });
        Facility lipim = facilities.getAllValues().stream().filter(f -> f.getName().startsWith("LIPIM")).findFirst().orElseThrow();
        assertThat(lipim.getAcademicDepartments()).extracting(AcademicDepartment::getName)
                .containsExactlyInAnyOrder("Mathématiques et Informatique", "Génie des Procédés");
        Facility lasti = facilities.getAllValues().stream().filter(f -> f.getName().startsWith("LASTI")).findFirst().orElseThrow();
        assertThat(lasti.getAcademicDepartments()).extracting(AcademicDepartment::getName)
                .containsExactlyInAnyOrder("Mathématiques et Informatique", "Génie Électrique",
                        "Cybersécurité, Réseaux et Télécommunications");

        List<Booking> bookings = capturedBookings();
        assertThat(bookings).hasSize(4);
        assertThat(bookings).extracting(Booking::getStatus).contains(Booking.Status.PENDING, Booking.Status.CONFIRMED);
        assertThat(bookings).allSatisfy(b -> {
            assertThat(b.getStartTime()).isBefore(b.getEndTime());
            assertThat(b.getAttendees()).isLessThanOrEqualTo(b.getFacility().getCapacity());
            assertThat(b.getUser()).isNotNull();
            assertThat(b.getAcademicGroup()).isNotNull();
            assertThat(b.getDate().getDayOfWeek()).isNotEqualTo(DayOfWeek.SUNDAY);
            assertThat(!b.getStartTime().isBefore(LocalTime.of(8, 0))).isTrue();
            assertThat(!b.getEndTime().isAfter(LocalTime.of(20, 0))).isTrue();
            assertThat(Duration.between(b.getStartTime(), b.getEndTime()).toMinutes())
                    .isBetween(30L, 240L);
        });
    }

    @Test
    void insertsNothingWhenDemoDataAlreadyExists() {
        when(userRepository.findByEmail(anyString()))
                .thenAnswer(inv -> Optional.of(User.builder().email(inv.getArgument(0)).build()));
        List<Facility> existing = new ArrayList<>();
        for (String name : expectedFacilityNames()) {
            existing.add(Facility.builder().name(name).build());
        }
        when(facilityRepository.findAll()).thenReturn(existing);
        when(departmentRepository.findAll()).thenReturn(List.of(
                department("Mathématiques et Informatique"), department("Génie des Procédés"),
                department("Génie Électrique"), department("Cybersécurité, Réseaux et Télécommunications")));
        when(groupRepository.findAll()).thenReturn(existingGroups());

        DataSeeder.SeedResult result = seeder.seed();

        assertThat(result).isEqualTo(new DataSeeder.SeedResult(0, 0, 0, 0, 0));
        verify(userRepository, never()).save(any());
        verify(facilityRepository, never()).save(any());
        verify(passwordEncoder, never()).encode(anyString());
        assertThat(capturedBookings()).isEmpty();
        verify(userRepository, never()).delete(any());
        verify(facilityRepository, never()).deleteAll();
        verify(bookingRepository, never()).deleteAll();
    }

    @Test
    void retireLesAnciensLaboratoiresDeDemoSansEffacerLesReservations() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$hash");
        List<Facility> legacyLabs = List.of(
                legacyLab("Laboratoire de Mathématiques et Informatique"),
                legacyLab("Laboratoire de Génie des Procédés"),
                legacyLab("Laboratoire de Génie Électrique"),
                legacyLab("Laboratoire de Cybersécurité, Réseaux et Télécommunications"));
        when(facilityRepository.findAll()).thenReturn(legacyLabs);
        when(facilityRepository.save(any(Facility.class))).thenAnswer(inv -> inv.getArgument(0));

        DataSeeder.SeedResult result = seeder.seed();

        assertThat(result.facilities()).isEqualTo(22);
        assertThat(result.bookings()).isEqualTo(4);
        assertThat(legacyLabs).allMatch(facility -> !facility.isActive());
        verify(bookingRepository, never()).deleteAll();
        assertThat(capturedBookings()).extracting(b -> b.getFacility().getName())
                .containsExactlyInAnyOrder("C1", "C2", "A1", "B1");
    }

    @Test
    void requiresAnEnvironmentPasswordBeforeCreatingEachDemoAccount() {
        DataSeeder missingAdminPassword = new DataSeeder(userRepository, departmentRepository, groupRepository,
                facilityRepository, bookingRepository, passwordEncoder, transactionManager, "", "teacher-karim-test",
                "teacher-salma-test", "student-amal-test", "student-youssef-test");
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(missingAdminPassword::seed)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_SEED_ADMIN_PASSWORD");
        verify(userRepository, never()).save(any());
    }

    @Test
    void createsBookingsOnlyForNewClassrooms() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$hash");
        // Une réservation de démo n'est créée que pour une salle insérée par cette exécution.
        when(facilityRepository.findAll()).thenReturn(List.of(
                Facility.builder().name("C1").build()));
        when(facilityRepository.save(any(Facility.class))).thenAnswer(inv -> inv.getArgument(0));

        DataSeeder.SeedResult result = seeder.seed();

        assertThat(result.facilities()).isEqualTo(21);
        assertThat(result.bookings()).isEqualTo(3);
        assertThat(capturedBookings())
                .extracting(b -> b.getFacility().getName())
                .containsExactlyInAnyOrder("C2", "A1", "B1");
    }

    private static List<String> expectedFacilityNames() {
        return List.of(
                "C1", "C2", "C3", "Informatique 1", "Informatique 2",
                "E1", "E2", "E3", "E4", "A1", "A2", "A3", "A4", "B1", "B2",
                "LIPIM — Laboratoire d'Ingénierie des Procédés, Informatique et Mathématiques",
                "LASTI — Laboratoire des Sciences et Techniques pour l'Ingénieur",
                "Amphithéâtre (à confirmer)", "Salle d'étude (à confirmer)",
                "Terrain sportif (à confirmer)", "Salle de sport (à confirmer)",
                "Espace polyvalent (à confirmer)");
    }

    private static Facility legacyLab(String name) {
        return Facility.builder().name(name).facilityType("lab")
                .description("Laboratoire pédagogique associé à la filière ENSA")
                .isActive(true).build();
    }

    private static AcademicDepartment department(String name) {
        return AcademicDepartment.builder().name(name).build();
    }

    private static List<AcademicGroup> existingGroups() {
        return List.of(
                group("Mathématiques et Informatique", "C1"),
                group("Mathématiques et Informatique", "C2"),
                group("Mathématiques et Informatique", "C3"),
                group("Mathématiques et Informatique", "Informatique 1"),
                group("Mathématiques et Informatique", "Informatique 2"),
                group("Génie des Procédés", "E1"), group("Génie des Procédés", "E2"),
                group("Génie des Procédés", "E3"), group("Génie des Procédés", "E4"),
                group("Génie Électrique", "A1"), group("Génie Électrique", "A2"),
                group("Génie Électrique", "A3"), group("Génie Électrique", "A4"),
                group("Cybersécurité, Réseaux et Télécommunications", "B1"),
                group("Cybersécurité, Réseaux et Télécommunications", "B2"));
    }

    private static AcademicGroup group(String department, String code) {
        return AcademicGroup.builder().department(department(department)).groupCode(code).build();
    }

    @SuppressWarnings("unchecked")
    private List<Booking> capturedBookings() {
        ArgumentCaptor<List<Booking>> captor = ArgumentCaptor.forClass(List.class);
        verify(bookingRepository).saveAll(captor.capture());
        return captor.getValue();
    }
}
