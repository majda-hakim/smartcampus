package ma.ensa.config;

import jakarta.persistence.EntityManager;
import ma.ensa.entity.Booking;
import ma.ensa.entity.Facility;
import ma.ensa.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Initialise les données de démonstration SmartCampus dans PostgreSQL au démarrage.
 * Exécution idempotente : n'insère des données que lorsque les tables cibles sont vides.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(
            EntityManager entityManager,
            PlatformTransactionManager transactionManager,
            ObjectProvider<PasswordEncoder> passwordEncoderProvider
    ) {
        this.entityManager = entityManager;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.passwordEncoder = passwordEncoderProvider.getIfAvailable(BCryptPasswordEncoder::new);
    }

    @Override
    public void run(String... args) {
        seed();
    }

    /**
     * Exécute le peuplement initial de manière transactionnelle et idempotente.
     */
    public void seed() {
        transactionTemplate.executeWithoutResult(status -> {
            long userCount = entityManager
                    .createQuery("SELECT COUNT(u) FROM User u", Long.class)
                    .getSingleResult();
            long facilityCount = entityManager
                    .createQuery("SELECT COUNT(f) FROM Facility f", Long.class)
                    .getSingleResult();
            long bookingCount = entityManager
                    .createQuery("SELECT COUNT(b) FROM Booking b", Long.class)
                    .getSingleResult();

            if (userCount > 0 && facilityCount > 0 && bookingCount > 0) {
                log.info("DataSeeder : données déjà présentes ({} utilisateurs, {} salles, {} réservations).",
                        userCount, facilityCount, bookingCount);
                return;
            }

            List<User> users = userCount == 0
                    ? seedUsers()
                    : entityManager.createQuery("SELECT u FROM User u ORDER BY u.id", User.class).getResultList();

            List<Facility> facilities = facilityCount == 0
                    ? seedFacilities()
                    : entityManager.createQuery("SELECT f FROM Facility f ORDER BY f.id", Facility.class).getResultList();

            if (bookingCount == 0 && !users.isEmpty() && !facilities.isEmpty()) {
                seedBookings(users, facilities);
            }

            log.info("DataSeeder : initialisation SmartCampus terminée avec succès.");
        });
    }

    private List<User> seedUsers() {
        List<User> users = List.of(
                User.builder()
                        .name("Admin SmartCampus")
                        .email("admin@usms.ac.ma")
                        .password(passwordEncoder.encode("Admin@2026"))
                        .role(User.Role.ADMIN)
                        .studentId("ADM-001")
                        .department("Administration Générale")
                        .isActive(true)
                        .build(),
                User.builder()
                        .name("Dr. Karim Bennani")
                        .email("k.bennani@usms.ac.ma")
                        .password(passwordEncoder.encode("Faculty@2026"))
                        .role(User.Role.FACULTY)
                        .studentId("ENS-104")
                        .department("Génie Informatique")
                        .isActive(true)
                        .build(),
                User.builder()
                        .name("Prof. Salma El Idrissi")
                        .email("s.elidrissi@usms.ac.ma")
                        .password(passwordEncoder.encode("Faculty@2026"))
                        .role(User.Role.FACULTY)
                        .studentId("ENS-118")
                        .department("Réseaux & Télécommunications")
                        .isActive(true)
                        .build(),
                User.builder()
                        .name("Amal Nekhdou")
                        .email("a.nekhdou@usms.ac.ma")
                        .password(passwordEncoder.encode("Student@2026"))
                        .role(User.Role.STUDENT)
                        .studentId("ETU-2026-004")
                        .department("Génie Informatique")
                        .isActive(true)
                        .build(),
                User.builder()
                        .name("Youssef Amrani")
                        .email("y.amrani@usms.ac.ma")
                        .password(passwordEncoder.encode("Student@2026"))
                        .role(User.Role.STUDENT)
                        .studentId("ETU-2026-019")
                        .department("Génie Électrique")
                        .isActive(true)
                        .build()
        );

        users.forEach(entityManager::persist);
        entityManager.flush();
        log.info("DataSeeder : {} utilisateurs créés.", users.size());
        return users;
    }

    private List<Facility> seedFacilities() {
        List<Facility> facilities = List.of(
                Facility.builder()
                        .name("Amphithéâtre Ibn Khaldoun")
                        .location("Bâtiment A - Rez-de-chaussée")
                        .capacity(180)
                        .description("Grand amphithéâtre équipé pour les conférences, soutenances et cours magistraux.")
                        .amenities(List.of("Vidéoprojecteur 4K", "Sonorisation", "Micros sans fil", "Wi-Fi", "Climatisation"))
                        .facilityType("Amphithéâtre")
                        .imageUrl("https://images.unsplash.com/photo-1517457373958-b7bdd4587205?auto=format&fit=crop&w=900&q=80")
                        .requiresApproval(true)
                        .isActive(true)
                        .build(),
                Facility.builder()
                        .name("Salle de Conférence Al Khawarizmi")
                        .location("Bâtiment Principal - 1er étage")
                        .capacity(60)
                        .description("Espace modulable dédié aux séminaires, réunions pédagogiques et ateliers.")
                        .amenities(List.of("Écran interactif", "Visioconférence", "Wi-Fi", "Tableau blanc"))
                        .facilityType("Salle de conférence")
                        .imageUrl("https://images.unsplash.com/photo-1497366216548-37526070297c?auto=format&fit=crop&w=900&q=80")
                        .requiresApproval(true)
                        .isActive(true)
                        .build(),
                Facility.builder()
                        .name("Laboratoire DevOps & Cloud")
                        .location("Bloc Informatique - Salle B12")
                        .capacity(32)
                        .description("Laboratoire informatique avec postes dédiés aux TP Docker, Kubernetes et CI/CD.")
                        .amenities(List.of("32 Postes Linux", "Vidéoprojecteur", "Fibre optique", "Climatisation"))
                        .facilityType("Laboratoire")
                        .imageUrl("https://images.unsplash.com/photo-1581092918056-0c4c3acd3789?auto=format&fit=crop&w=900&q=80")
                        .requiresApproval(true)
                        .isActive(true)
                        .build(),
                Facility.builder()
                        .name("Laboratoire Réseaux Cisco")
                        .location("Bloc Informatique - Salle B08")
                        .capacity(24)
                        .description("Salle équipée de baies de brassage et équipements réseau pour travaux pratiques.")
                        .amenities(List.of("Baies Cisco", "Vidéoprojecteur", "Wi-Fi"))
                        .facilityType("Laboratoire")
                        .imageUrl("https://images.unsplash.com/photo-1558494949-ef010cbdcc31?auto=format&fit=crop&w=900&q=80")
                        .requiresApproval(false)
                        .isActive(true)
                        .build(),
                Facility.builder()
                        .name("Salle Collaborative S1")
                        .location("Bibliothèque Universitaire - Niveau 2")
                        .capacity(16)
                        .description("Espace calme pour réunions de projets étudiants et révisions en groupe.")
                        .amenities(List.of("Tableau blanc", "Écran HDMI", "Wi-Fi", "Prises multiples"))
                        .facilityType("Salle de réunion")
                        .imageUrl("https://images.unsplash.com/photo-1522071820081-009f0129c71c?auto=format&fit=crop&w=900&q=80")
                        .requiresApproval(false)
                        .isActive(true)
                        .build(),
                Facility.builder()
                        .name("Salle Séminaire C204")
                        .location("Bâtiment C - 2ème étage")
                        .capacity(40)
                        .description("Salle de cours standard adaptée aux TD, présentations et examens.")
                        .amenities(List.of("Vidéoprojecteur", "Tableau magnétique", "Climatisation"))
                        .facilityType("Salle de cours")
                        .imageUrl("https://images.unsplash.com/photo-1509062522246-3755977927d7?auto=format&fit=crop&w=900&q=80")
                        .requiresApproval(false)
                        .isActive(true)
                        .build(),
                Facility.builder()
                        .name("Salle Multimédia M02")
                        .location("Annexe B - Rez-de-chaussée")
                        .capacity(20)
                        .description("Salle temporairement désactivée pour mise à niveau des équipements audiovisuels.")
                        .amenities(List.of("Système audio", "Vidéoprojecteur"))
                        .facilityType("Laboratoire")
                        .imageUrl("https://images.unsplash.com/photo-1519389950473-47ba0277781c?auto=format&fit=crop&w=900&q=80")
                        .requiresApproval(true)
                        .isActive(false)
                        .build()
        );

        facilities.forEach(entityManager::persist);
        entityManager.flush();
        log.info("DataSeeder : {} salles créées.", facilities.size());
        return facilities;
    }

    private void seedBookings(List<User> users, List<Facility> facilities) {
        User faculty1 = findUserByRole(users, User.Role.FACULTY, 0);
        User faculty2 = findUserByRole(users, User.Role.FACULTY, 1);
        User student1 = findUserByRole(users, User.Role.STUDENT, 0);
        User student2 = findUserByRole(users, User.Role.STUDENT, 1);

        Facility amphi = facilities.get(0);
        Facility conf = facilities.get(1);
        Facility devopsLab = facilities.get(2);
        Facility netLab = facilities.get(3);
        Facility collab = facilities.get(4);
        Facility seminar = facilities.size() > 5 ? facilities.get(5) : facilities.get(0);

        LocalDate today = LocalDate.now();

        List<Booking> bookings = List.of(
                Booking.builder()
                        .user(faculty1)
                        .facility(amphi)
                        .date(today.plusDays(1))
                        .startTime(LocalTime.of(9, 0))
                        .endTime(LocalTime.of(12, 0))
                        .status(Booking.Status.PENDING)
                        .purpose("Conférence d'ouverture : Architecture Cloud & DevOps")
                        .attendees(140)
                        .build(),
                Booking.builder()
                        .user(student1)
                        .facility(devopsLab)
                        .date(today.plusDays(1))
                        .startTime(LocalTime.of(14, 0))
                        .endTime(LocalTime.of(17, 0))
                        .status(Booking.Status.PENDING)
                        .purpose("Atelier pratique CI/CD Jenkins & Kubernetes - Club Informatique")
                        .attendees(28)
                        .build(),
                Booking.builder()
                        .user(faculty2)
                        .facility(conf)
                        .date(today.plusDays(2))
                        .startTime(LocalTime.of(10, 0))
                        .endTime(LocalTime.of(12, 30))
                        .status(Booking.Status.PENDING)
                        .purpose("Soutenance de projets PFE - Filière Réseaux")
                        .attendees(45)
                        .build(),
                Booking.builder()
                        .user(faculty1)
                        .facility(devopsLab)
                        .date(today.plusDays(3))
                        .startTime(LocalTime.of(8, 30))
                        .endTime(LocalTime.of(11, 30))
                        .status(Booking.Status.CONFIRMED)
                        .purpose("TP Docker & Conteneurisation - S5")
                        .attendees(30)
                        .adminNotes("Validé par l'administration pour le module DevOps.")
                        .build(),
                Booking.builder()
                        .user(student1)
                        .facility(collab)
                        .date(today.plusDays(2))
                        .startTime(LocalTime.of(15, 0))
                        .endTime(LocalTime.of(17, 0))
                        .status(Booking.Status.CONFIRMED)
                        .purpose("Réunion de sprint SmartCampus")
                        .attendees(8)
                        .build(),
                Booking.builder()
                        .user(student2)
                        .facility(netLab)
                        .date(today.plusDays(4))
                        .startTime(LocalTime.of(9, 0))
                        .endTime(LocalTime.of(11, 0))
                        .status(Booking.Status.CONFIRMED)
                        .purpose("Préparation certification CCNA")
                        .attendees(18)
                        .build(),
                Booking.builder()
                        .user(student2)
                        .facility(amphi)
                        .date(today.plusDays(5))
                        .startTime(LocalTime.of(14, 0))
                        .endTime(LocalTime.of(18, 0))
                        .status(Booking.Status.REJECTED)
                        .purpose("Tournoi e-sport étudiant")
                        .attendees(120)
                        .adminNotes("Amphithéâtre réservé aux activités académiques durant cette semaine.")
                        .build(),
                Booking.builder()
                        .user(faculty2)
                        .facility(seminar)
                        .date(today.plusDays(3))
                        .startTime(LocalTime.of(14, 0))
                        .endTime(LocalTime.of(16, 0))
                        .status(Booking.Status.CANCELLED)
                        .purpose("Séance de rattrapage reportée")
                        .attendees(35)
                        .build()
        );

        bookings.forEach(entityManager::persist);
        entityManager.flush();
        log.info("DataSeeder : {} réservations de démonstration créées.", bookings.size());
    }

    private User findUserByRole(List<User> users, User.Role role, int offset) {
        List<User> matching = users.stream()
                .filter(u -> u.getRole() == role)
                .toList();
        if (matching.isEmpty()) {
            return users.get(0);
        }
        return matching.get(Math.min(offset, matching.size() - 1));
    }
}
