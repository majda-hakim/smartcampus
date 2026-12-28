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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Données de démonstration ENSA Khouribga (filières, groupes, laboratoires, comptes et réservations).
 *
 * <p>Désactivé par défaut : activer avec {@code APP_SEED_ENABLED=true}
 * (propriété {@code app.seed.enabled}). Le peuplement est idempotent et non destructif :
 * les mots de passe de démonstration doivent être fournis séparément par variables d'environnement.
 * <ul>
 *   <li>un compte n'est créé que si son e-mail n'existe pas encore ;</li>
 *   <li>une salle n'est créée que si aucune salle ne porte déjà ce nom ;</li>
 *   <li>les quatre anciens laboratoires de démonstration reconnus sont désactivés, sans supprimer leur historique ;</li>
 *   <li>les réservations de démonstration ne sont créées que pour les salles insérées
 *       pendant cette exécution (donc une seule fois, sans conflit de créneau).</li>
 * </ul>
 * Aucune donnée n'est supprimée; seules les anciennes salles de démonstration identifiées sont désactivées.</p>
 */
@Component
@Profile("!prod")
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    static final String ADMIN_EMAIL = "admin@usms.ac.ma";

    private final UserRepository userRepository;
    private final AcademicDepartmentRepository departmentRepository;
    private final AcademicGroupRepository groupRepository;
    private final FacilityRepository facilityRepository;
    private final BookingRepository bookingRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final Map<String, String> demoPasswords;

    public DataSeeder(UserRepository userRepository,
                      AcademicDepartmentRepository departmentRepository,
                      AcademicGroupRepository groupRepository,
                      FacilityRepository facilityRepository,
                      BookingRepository bookingRepository,
                      PasswordEncoder passwordEncoder,
                      PlatformTransactionManager transactionManager,
                      @Value("${app.seed.admin.password:}") String adminPassword,
                      @Value("${app.seed.teacher.karim.password:}") String karimPassword,
                      @Value("${app.seed.teacher.salma.password:}") String salmaPassword,
                      @Value("${app.seed.student.amal.password:}") String amalPassword,
                      @Value("${app.seed.student.youssef.password:}") String youssefPassword) {
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.groupRepository = groupRepository;
        this.facilityRepository = facilityRepository;
        this.bookingRepository = bookingRepository;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.demoPasswords = Map.of(
                "APP_SEED_ADMIN_PASSWORD", adminPassword,
                "APP_SEED_TEACHER_KARIM_PASSWORD", karimPassword,
                "APP_SEED_TEACHER_SALMA_PASSWORD", salmaPassword,
                "APP_SEED_STUDENT_AMAL_PASSWORD", amalPassword,
                "APP_SEED_STUDENT_YOUSSEF_PASSWORD", youssefPassword);
    }

    @Override
    public void run(String... args) {
        SeedResult result = seed();
        log.info("DataSeeder : {} compte(s), {} filière(s), {} groupe(s), {} salle(s)/espace(s) et {} réservation(s) ajoutés.",
                result.users(), result.departments(), result.groups(), result.facilities(), result.bookings());
    }

    /** Résultat d'une exécution : nombre d'éléments réellement insérés. */
    public record SeedResult(int users, int departments, int groups, int facilities, int bookings) { }
    private record SeededDepartments(Map<String, AcademicDepartment> values, int added) { }
    private record SeededGroups(Map<String, AcademicGroup> values, int added) { }

    /** Exécute le peuplement dans une transaction ; ne fait rien si tout existe déjà. */
    public SeedResult seed() {
        return transactionTemplate.execute(status -> {
            SeededDepartments departmentSeed = seedDepartments();
            SeededGroups groupSeed = seedGroups(departmentSeed.values());
            Map<String, AcademicDepartment> departments = departmentSeed.values();
            Map<String, AcademicGroup> groups = groupSeed.values();
            Map<String, User> users = new HashMap<>();
            int createdUsers = 0;
            for (DemoUser demo : DEMO_USERS) {
                User existing = userRepository.findByEmail(demo.email()).orElse(null);
                if (existing != null) {
                    users.put(demo.email(), existing);
                } else {
                    // Le hachage BCrypt n'est calculé que pour les comptes réellement créés.
                    users.put(demo.email(), userRepository.save(toUser(demo, groups)));
                    createdUsers++;
                }
            }

            List<Facility> existingFacilities = facilityRepository.findAll();
            retireLegacyDemoLaboratories(existingFacilities);
            Set<String> existingNames = existingFacilities.stream()
                    .map(f -> normalize(f.getName()))
                    .collect(Collectors.toSet());
            Map<String, Facility> createdFacilities = new HashMap<>();
            for (Facility demo : demoFacilities(departments, groups)) {
                if (!existingNames.contains(normalize(demo.getName()))) {
                    createdFacilities.put(demo.getName(), facilityRepository.save(demo));
                }
            }

            List<Booking> bookings = demoBookings(users, groups, createdFacilities);
            bookingRepository.saveAll(bookings);

            return new SeedResult(createdUsers, departmentSeed.added(), groupSeed.added(),
                    createdFacilities.size(), bookings.size());
        });
    }

    private SeededDepartments seedDepartments() {
        Map<String, AcademicDepartment> departments = new HashMap<>();
        departmentRepository.findAll().forEach(department -> departments.put(department.getName(), department));
        int added = 0;
        for (String name : DEPARTMENTS) {
            if (!departments.containsKey(name)) {
                departments.put(name, departmentRepository.save(AcademicDepartment.builder().name(name).build()));
                added++;
            }
        }
        return new SeededDepartments(departments, added);
    }

    private SeededGroups seedGroups(Map<String, AcademicDepartment> departments) {
        Map<String, AcademicGroup> groups = new HashMap<>();
        groupRepository.findAll().forEach(group ->
                groups.put(groupKey(group.getDepartment().getName(), group.getGroupCode()), group));
        int added = 0;
        for (DemoGroup demo : DEMO_GROUPS) {
            String key = groupKey(demo.department(), demo.code());
            if (!groups.containsKey(key)) {
                groups.put(key, groupRepository.save(AcademicGroup.builder()
                        .department(departments.get(demo.department()))
                        .groupCode(demo.code())
                        .build()));
                added++;
            }
        }
        return new SeededGroups(groups, added);
    }

    private static String groupKey(String department, String code) {
        return department + "|" + code;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    // ── Comptes ─────────────────────────────────────────────────────────────

    private record DemoGroup(String department, String code) { }
    private record DemoSpace(String name, String type, int capacity, String description) { }
    private record DemoUser(String name, String email, String passwordEnvironmentVariable, User.Role role,
                            String studentId, String department, String groupCode) { }

    private static final String MATH_INFO = "Mathématiques et Informatique";
    private static final String PROCESS_ENGINEERING = "Génie des Procédés";
    private static final String ELECTRICAL_ENGINEERING = "Génie Électrique";
    private static final String CYBER_NETWORKS = "Cybersécurité, Réseaux et Télécommunications";

    private static final List<String> DEPARTMENTS = List.of(
            MATH_INFO, PROCESS_ENGINEERING, ELECTRICAL_ENGINEERING, CYBER_NETWORKS);

    private static final List<DemoGroup> DEMO_GROUPS = List.of(
            new DemoGroup(MATH_INFO, "C1"),
            new DemoGroup(MATH_INFO, "C2"),
            new DemoGroup(MATH_INFO, "C3"),
            new DemoGroup(MATH_INFO, "Informatique 1"),
            new DemoGroup(MATH_INFO, "Informatique 2"),
            new DemoGroup(PROCESS_ENGINEERING, "E1"),
            new DemoGroup(PROCESS_ENGINEERING, "E2"),
            new DemoGroup(PROCESS_ENGINEERING, "E3"),
            new DemoGroup(PROCESS_ENGINEERING, "E4"),
            new DemoGroup(ELECTRICAL_ENGINEERING, "A1"),
            new DemoGroup(ELECTRICAL_ENGINEERING, "A2"),
            new DemoGroup(ELECTRICAL_ENGINEERING, "A3"),
            new DemoGroup(ELECTRICAL_ENGINEERING, "A4"),
            new DemoGroup(CYBER_NETWORKS, "B1"),
            new DemoGroup(CYBER_NETWORKS, "B2"));

    private static final List<DemoSpace> DEMO_SHARED_SPACES = List.of(
            new DemoSpace("Amphithéâtre (à confirmer)", "auditorium", 100,
                    "Amphithéâtre de l'ENSA Khouribga; nom, capacité et emplacement à confirmer."),
            new DemoSpace("Salle d'étude (à confirmer)", "study_room", 30,
                    "Espace d'étude de l'ENSA Khouribga; capacité et emplacement à confirmer."),
            new DemoSpace("Terrain sportif (à confirmer)", "sports", 50,
                    "Terrain sportif de l'ENSA Khouribga; capacité et emplacement à confirmer."),
            new DemoSpace("Salle de sport (à confirmer)", "gym", 30,
                    "Salle de sport de l'ENSA Khouribga; capacité et emplacement à confirmer."),
            new DemoSpace("Espace polyvalent (à confirmer)", "other", 30,
                    "Espace polyvalent de l'ENSA Khouribga; usage, capacité et emplacement à confirmer."));

    private static final Set<String> LEGACY_DEMO_LAB_NAMES = Set.of(
            normalize("Laboratoire de Mathématiques et Informatique"),
            normalize("Laboratoire de Génie des Procédés"),
            normalize("Laboratoire de Génie Électrique"),
            normalize("Laboratoire de Cybersécurité, Réseaux et Télécommunications"));

    private static final List<DemoUser> DEMO_USERS = List.of(
            new DemoUser("Admin SmartCampus", ADMIN_EMAIL, "APP_SEED_ADMIN_PASSWORD", User.Role.ADMIN,
                    "ADM-001", "Administration", null),
            new DemoUser("Dr. Karim Bennani", "k.bennani@usms.ac.ma", "APP_SEED_TEACHER_KARIM_PASSWORD", User.Role.TEACHER,
                    "ENS-104", MATH_INFO, null),
            new DemoUser("Prof. Salma El Idrissi", "s.elidrissi@usms.ac.ma", "APP_SEED_TEACHER_SALMA_PASSWORD", User.Role.TEACHER,
                    "ENS-118", CYBER_NETWORKS, null),
            new DemoUser("Amal Nekhdou", "a.nekhdou@usms.ac.ma", "APP_SEED_STUDENT_AMAL_PASSWORD", User.Role.STUDENT,
                    "ETU-2026-004", MATH_INFO, "C1"),
            new DemoUser("Youssef Amrani", "y.amrani@usms.ac.ma", "APP_SEED_STUDENT_YOUSSEF_PASSWORD", User.Role.STUDENT,
                    "ETU-2026-019", ELECTRICAL_ENGINEERING, "A1")
    );

    private User toUser(DemoUser demo, Map<String, AcademicGroup> groups) {
        String rawPassword = demoPasswords.get(demo.passwordEnvironmentVariable());
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalStateException("Configure " + demo.passwordEnvironmentVariable()
                    + " before creating demo account " + demo.email());
        }
        AcademicGroup group = demo.groupCode() == null
                ? null
                : groups.get(groupKey(demo.department(), demo.groupCode()));
        return User.builder()
                .name(demo.name())
                .email(demo.email())
                .password(passwordEncoder.encode(rawPassword))
                .role(demo.role())
                .studentId(demo.studentId())
                .department(demo.department())
                .academicGroup(group)
                .isActive(true)
                .build();
    }

    // ── Salles et espaces de l'ENSA Khouribga ────────────────────────────────

    private static List<Facility> demoFacilities(Map<String, AcademicDepartment> departments,
                                                 Map<String, AcademicGroup> groups) {
        List<Facility> facilities = new ArrayList<>();
        for (DemoGroup group : DEMO_GROUPS) {
            facilities.add(classroom(group, groups));
        }
        facilities.add(laboratory("LIPIM — Laboratoire d'Ingénierie des Procédés, Informatique et Mathématiques",
                List.of(MATH_INFO, PROCESS_ENGINEERING),
                "Laboratoire pluridisciplinaire couvrant Mathématiques et Informatique ainsi que Génie des Procédés. "
                        + "Équipes : Mathématiques et Sciences des Données (I. Hafidi); Efficacité Énergétique, "
                        + "Matériaux et Procédés (K. Choukairy).",
                departments));
        facilities.add(laboratory("LASTI — Laboratoire des Sciences et Techniques pour l'Ingénieur",
                List.of(MATH_INFO, ELECTRICAL_ENGINEERING, CYBER_NETWORKS),
                "Laboratoire transversal couvrant l'informatique, les réseaux et télécommunications, le génie électrique "
                        + "et les systèmes industriels. Équipes : Modélisation des Systèmes Distribués (K. Rhofir); "
                        + "Transmission et Communication de l'Information (K. El Gholami); Méthodes et Systèmes "
                        + "Industrielles (N. El Barbri); Systèmes Électriques et Intelligence Artificielle (A. Lokriti); "
                        + "Web Sémantique et Gestion de Connaissances (N. Gherabi).",
                departments));
        DEMO_SHARED_SPACES.forEach(space -> facilities.add(sharedSpace(space)));
        return facilities;
    }

    private static Facility classroom(DemoGroup demo, Map<String, AcademicGroup> groups) {
        AcademicGroup group = groups.get(groupKey(demo.department(), demo.code()));
        return Facility.builder()
                .name(demo.code())
                .location("ENSA Khouribga — emplacement à confirmer")
                .capacity(30)
                .description("Salle de cours " + demo.code() + " du département " + demo.department()
                        + "; capacité et emplacement à confirmer.")
                .amenities(new ArrayList<>())
                .facilityType("room")
                .academicDepartment(group.getDepartment())
                .academicGroup(group)
                .requiresApproval(true)
                .isActive(true)
                .build();
    }

    private static Facility sharedSpace(DemoSpace space) {
        return Facility.builder()
                .name(space.name())
                .location("ENSA Khouribga — emplacement à confirmer")
                .capacity(space.capacity())
                .description(space.description() + " Capacité indicative à confirmer par l'administration.")
                .amenities(new ArrayList<>())
                .facilityType(space.type())
                .requiresApproval(true)
                .isActive(true)
                .build();
    }

    private static Facility laboratory(String name, List<String> departmentNames, String description,
                                       Map<String, AcademicDepartment> departments) {
        return Facility.builder()
                .name(name)
                .location("ENSA Khouribga — emplacement physique à confirmer")
                .capacity(30)
                .description(description + " Capacité indicative à confirmer par l'administration.")
                .amenities(new ArrayList<>())
                .facilityType("lab")
                .academicDepartments(departmentNames.stream()
                        .map(departments::get)
                        .collect(Collectors.toCollection(LinkedHashSet::new)))
                .requiresApproval(true)
                .isActive(true)
                .build();
    }

    private void retireLegacyDemoLaboratories(List<Facility> existingFacilities) {
        for (Facility facility : existingFacilities) {
            String description = facility.getDescription();
            if (facility.isActive()
                    && "lab".equals(facility.getFacilityType())
                    && LEGACY_DEMO_LAB_NAMES.contains(normalize(facility.getName()))
                    && description != null
                    && description.startsWith("Laboratoire pédagogique associé à la filière ")) {
                facility.setActive(false);
                facilityRepository.save(facility);
            }
        }
    }

    // ── Réservations (uniquement sur les salles créées pendant cette exécution) ──

    private static List<Booking> demoBookings(Map<String, User> users, Map<String, AcademicGroup> groups,
                                             Map<String, Facility> facilities) {
        LocalDate today = LocalDate.now();
        List<Booking> bookings = new ArrayList<>();
        addBooking(bookings, users, groups, facilities, "a.nekhdou@usms.ac.ma",
                "C1", MATH_INFO, "C1",
                campusDate(today, 1), 9, 0, 10, 0, Booking.Status.CONFIRMED,
                "Cours — groupe C1", 25, null);
        addBooking(bookings, users, groups, facilities, "k.bennani@usms.ac.ma",
                "C2", MATH_INFO, "C2",
                campusDate(today, 2), 10, 0, 11, 0, Booking.Status.PENDING,
                "Cours — groupe C2", 25, null);
        addBooking(bookings, users, groups, facilities, "y.amrani@usms.ac.ma",
                "A1", ELECTRICAL_ENGINEERING, "A1",
                campusDate(today, 3), 9, 0, 10, 30, Booking.Status.CONFIRMED,
                "Cours — groupe A1", 24, null);
        addBooking(bookings, users, groups, facilities, "s.elidrissi@usms.ac.ma",
                "B1", CYBER_NETWORKS, "B1",
                campusDate(today, 4), 14, 0, 15, 30, Booking.Status.PENDING,
                "Cours — groupe B1", 20, null);
        return bookings;
    }

    private static LocalDate campusDate(LocalDate today, int offset) {
        LocalDate date = today.plusDays(offset);
        while (date.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) date = date.plusDays(1);
        return date;
    }

    private static void addBooking(List<Booking> target, Map<String, User> users,
                                   Map<String, AcademicGroup> groups, Map<String, Facility> facilities,
                                   String email, String facilityName, String departmentName, String groupCode, LocalDate date,
                                   int startH, int startM, int endH, int endM, Booking.Status status,
                                   String purpose, int attendees, String adminNotes) {
        User user = users.get(email);
        Facility facility = facilities.get(facilityName);
        AcademicGroup group = groups.get(groupKey(departmentName, groupCode));
        if (user == null || facility == null || group == null) {
            return;
        }
        target.add(Booking.builder()
                .user(user)
                .facility(facility)
                .academicGroup(group)
                .date(date)
                .startTime(LocalTime.of(startH, startM))
                .endTime(LocalTime.of(endH, endM))
                .status(status)
                .purpose(purpose)
                .attendees(attendees)
                .adminNotes(adminNotes)
                .build());
    }
}
