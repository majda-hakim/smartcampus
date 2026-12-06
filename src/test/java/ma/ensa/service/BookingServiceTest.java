package ma.ensa.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ma.ensa.dto.request.BookingRequest;
import ma.ensa.dto.request.UpdateBookingRequest;
import ma.ensa.dto.response.BookingResponse;
import ma.ensa.entity.Booking;
import ma.ensa.entity.Booking.Status;
import ma.ensa.entity.Facility;
import ma.ensa.entity.User;
import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.UserRepository;
import ma.ensa.service.EmailService.BookingNotification;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests unitaires des règles métier des réservations (sans base de données).
 * "Maintenant" est figé au 15/01/2030 à 10:00 pour des résultats reproductibles.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookingServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 15, 10, 0);
    private static final LocalDate TODAY = NOW.toLocalDate();
    private static final LocalDate TOMORROW = TODAY.plusDays(1);
    private static final List<Status> BLOCKING = List.of(Status.CONFIRMED, Status.PENDING);

    @Mock private BookingRepository bookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private EntityManager entityManager;
    @Mock private ApplicationEventPublisher events;

    private BookingService service;

    private final User student = user(1L, User.Role.STUDENT);
    private final User otherStudent = user(2L, User.Role.STUDENT);
    private final User admin = user(9L, User.Role.ADMIN);

    @BeforeEach
    void setUp() {
        service = spy(new BookingService(bookingRepository, userRepository, entityManager, events));
        doReturn(NOW).when(service).now();

        when(userRepository.getReferenceById(anyLong()))
                .thenAnswer(inv -> List.of(student, otherStudent, admin).stream()
                        .filter(u -> u.getId().equals(inv.getArgument(0))).findFirst().orElseThrow());
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            if (b.getId() == null) b.setId(100L);
            return b;
        });
        when(bookingRepository.findConflicts(anyLong(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());
    }

    // ═════════════════════════════════════════════════════════════════════════
    @Nested
    class Creation {

        @Test
        void salleSansValidation_statutConfirmed() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            BookingResponse res = service.create(request(f.getId(), TOMORROW, "09:00", "11:00", 20), student);

            assertThat(res.getStatus()).isEqualTo("confirmed");
            assertThat(res.getUserId()).isEqualTo(student.getId());
            verify(bookingRepository).findConflicts(eq(10L), eq(TOMORROW), eq(LocalTime.of(9, 0)),
                    eq(LocalTime.of(11, 0)), eq(BLOCKING), isNull());
            assertThat(publishedNotification().type()).isEqualTo(EmailService.Type.CREATED);
        }

        @Test
        void verrouilleLaSalleAvantDeControlerLeCreneau() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            service.create(request(f.getId(), TOMORROW, "09:00", "11:00", 5), student);

            verify(entityManager).find(Facility.class, 10L, LockModeType.PESSIMISTIC_WRITE);
        }

        @Test
        void salleAvecValidation_statutPending() {
            Facility f = givenFacility(facility(10L, 30, true, true));

            BookingResponse res = service.create(request(f.getId(), TOMORROW, "09:00", "11:00", 20), student);

            assertThat(res.getStatus()).isEqualTo("pending");
        }

        @Test
        void salleInexistante_404() {
            when(entityManager.find(Facility.class, 99L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(null);

            assertError(() -> service.create(request(99L, TOMORROW, "09:00", "11:00", 5), student),
                    HttpStatus.NOT_FOUND, "Salle introuvable");
        }

        @Test
        void salleDesactivee_400() {
            Facility f = givenFacility(facility(10L, 30, false, false));

            assertError(() -> service.create(request(f.getId(), TOMORROW, "09:00", "11:00", 5), student),
                    HttpStatus.BAD_REQUEST, "désactivée");
            verify(bookingRepository, never()).save(any());
        }

        @Test
        void finAvantDebut_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            assertError(() -> service.create(request(f.getId(), TOMORROW, "11:00", "09:00", 5), student),
                    HttpStatus.BAD_REQUEST, "antérieure");
        }

        @Test
        void debutEgalFin_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            assertError(() -> service.create(request(f.getId(), TOMORROW, "09:00", "09:00", 5), student),
                    HttpStatus.BAD_REQUEST, "antérieure");
        }

        @Test
        void dureeDeHuitHeuresExactement_acceptee() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            BookingResponse res = service.create(request(f.getId(), TOMORROW, "08:00", "16:00", 5), student);

            assertThat(res.getStatus()).isEqualTo("confirmed");
        }

        @Test
        void dureeSuperieureAHuitHeures_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            // 8 h 01 : refusé (l'original tronquait aux heures et acceptait jusqu'à 8 h 59)
            assertError(() -> service.create(request(f.getId(), TOMORROW, "08:00", "16:01", 5), student),
                    HttpStatus.BAD_REQUEST, "8 heures");
        }

        @Test
        void dateDansLePasse_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            assertError(() -> service.create(request(f.getId(), TODAY.minusDays(1), "09:00", "10:00", 5), student),
                    HttpStatus.BAD_REQUEST, "passé");
        }

        @Test
        void aujourdhuiMaisHeureDejaPassee_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            // il est 10:00 : 09:00 aujourd'hui est déjà passé
            assertError(() -> service.create(request(f.getId(), TODAY, "09:00", "11:00", 5), student),
                    HttpStatus.BAD_REQUEST, "passé");
        }

        @Test
        void aujourdhuiPlusTard_accepte() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            BookingResponse res = service.create(request(f.getId(), TODAY, "14:00", "15:00", 5), student);

            assertThat(res.getDate()).isEqualTo(TODAY);
        }

        @Test
        void participantsSuperieursALaCapacite_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            assertError(() -> service.create(request(f.getId(), TOMORROW, "09:00", "10:00", 31), student),
                    HttpStatus.BAD_REQUEST, "capacité");
        }

        @Test
        void participantsEgauxALaCapacite_accepte() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            BookingResponse res = service.create(request(f.getId(), TOMORROW, "09:00", "10:00", 30), student);

            assertThat(res.getAttendees()).isEqualTo(30);
        }

        @Test
        void chevauchement_409() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            Booking existing = booking(50L, otherStudent, f, TOMORROW, "10:00", "12:00", Status.CONFIRMED);
            when(bookingRepository.findConflicts(anyLong(), any(), any(), any(), any(), any()))
                    .thenReturn(List.of(existing));

            assertError(() -> service.create(request(f.getId(), TOMORROW, "11:00", "13:00", 5), student),
                    HttpStatus.CONFLICT, "10:00 – 12:00");
            verify(bookingRepository, never()).save(any());
            verify(events, never()).publishEvent(any(Object.class));
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    @Nested
    class Modification {

        @Test
        void utilisateurModifieHoraireDUneReservationConfirmee_salleAvecValidation_repassePending() {
            Facility f = givenFacility(facility(10L, 30, true, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));

            BookingResponse res = service.update(5L, update(null, "14:00", "15:00"), student);

            assertThat(res.getStatus()).isEqualTo("pending");
            assertThat(res.getStartTime()).isEqualTo(LocalTime.of(14, 0));
            BookingNotification n = publishedNotification();
            assertThat(n.type()).isEqualTo(EmailService.Type.STATUS_CHANGED);
            assertThat(n.status()).isEqualTo(Status.PENDING);
        }

        @Test
        void utilisateurModifieHoraire_salleSansValidation_resteConfirmed() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));

            BookingResponse res = service.update(5L, update(TOMORROW.plusDays(1), null, null), student);

            assertThat(res.getStatus()).isEqualTo("confirmed");
            assertThat(res.getDate()).isEqualTo(TOMORROW.plusDays(1));
            verify(events, never()).publishEvent(any(Object.class));
        }

        @Test
        void utilisateurModifieUneReservationPending_autorise() {
            Facility f = givenFacility(facility(10L, 30, true, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.PENDING));

            BookingResponse res = service.update(5L, update(null, "09:30", "10:30"), student);

            assertThat(res.getStatus()).isEqualTo("pending");
        }

        @Test
        void changementDeDateSeule_controleLeChevauchement() {
            // L'original oubliait ce contrôle quand seule la date changeait.
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));
            LocalDate newDate = TOMORROW.plusDays(2);

            service.update(5L, update(newDate, null, null), student);

            verify(bookingRepository).findConflicts(eq(10L), eq(newDate), eq(LocalTime.of(9, 0)),
                    eq(LocalTime.of(10, 0)), eq(BLOCKING), eq(5L));
        }

        @Test
        void nouvelHoraireEnConflit_409_etReservationIgnoreeDansLeControle() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));
            when(bookingRepository.findConflicts(eq(10L), any(), any(), any(), any(), eq(5L)))
                    .thenReturn(List.of(booking(6L, otherStudent, f, TOMORROW, "14:00", "16:00", Status.PENDING)));

            assertError(() -> service.update(5L, update(null, "15:00", "17:00"), student),
                    HttpStatus.CONFLICT, "déjà réservée");
        }

        @Test
        void nouvelHoraireTropLong_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));

            assertError(() -> service.update(5L, update(null, "08:00", "17:00"), student),
                    HttpStatus.BAD_REQUEST, "8 heures");
        }

        @Test
        void nouvelleDateDansLePasse_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));

            assertError(() -> service.update(5L, update(TODAY.minusDays(3), null, null), student),
                    HttpStatus.BAD_REQUEST, "passé");
        }

        @Test
        void participantsAuDelaDeLaCapacite_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));
            UpdateBookingRequest req = new UpdateBookingRequest();
            req.setAttendees(40);

            assertError(() -> service.update(5L, req, student), HttpStatus.BAD_REQUEST, "capacité");
        }

        @Test
        void reservationDejaCommencee_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            // aujourd'hui 09:30-11:00, il est 10:00 : commencée
            givenBooking(booking(5L, student, f, TODAY, "09:30", "11:00", Status.CONFIRMED));

            assertError(() -> service.update(5L, update(null, "15:00", "16:00"), student),
                    HttpStatus.BAD_REQUEST, "déjà commencée");
        }

        @Test
        void reservationAnnulee_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CANCELLED));

            assertError(() -> service.update(5L, update(null, "15:00", "16:00"), student),
                    HttpStatus.BAD_REQUEST, "ne peut plus être modifiée");
        }

        @Test
        void reservationDUnAutreUtilisateur_403() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, otherStudent, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));

            assertError(() -> service.update(5L, update(null, "15:00", "16:00"), student),
                    HttpStatus.FORBIDDEN, "Accès refusé");
        }

        @Test
        void utilisateurQuiChangeLeStatut_403() {
            Facility f = givenFacility(facility(10L, 30, true, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.PENDING));
            UpdateBookingRequest req = new UpdateBookingRequest();
            req.setStatus("confirmed");

            assertError(() -> service.update(5L, req, student), HttpStatus.FORBIDDEN, "administrateur");
        }

        @Test
        void objetSeulModifie_pasDeControleDeCreneau() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));
            UpdateBookingRequest req = new UpdateBookingRequest();
            req.setPurpose("  Réunion de projet  ");

            BookingResponse res = service.update(5L, req, student);

            assertThat(res.getPurpose()).isEqualTo("Réunion de projet");
            assertThat(res.getStatus()).isEqualTo("confirmed");
            verify(entityManager, never()).find(eq(Facility.class), any(), any(LockModeType.class));
            verify(bookingRepository, never()).findConflicts(anyLong(), any(), any(), any(), any(), any());
        }

        @Test
        void adminValideUneDemande_emailDeChangementDeStatut() {
            Facility f = givenFacility(facility(10L, 30, true, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.PENDING));
            UpdateBookingRequest req = new UpdateBookingRequest();
            req.setStatus("confirmed");
            req.setAdminNotes("Validé, clés à l'accueil");

            BookingResponse res = service.update(5L, req, admin);

            assertThat(res.getStatus()).isEqualTo("confirmed");
            assertThat(res.getAdminNotes()).isEqualTo("Validé, clés à l'accueil");
            assertThat(publishedNotification().status()).isEqualTo(Status.CONFIRMED);
        }

        @Test
        void adminRemetEnVigueurUneReservationAnnulee_creneauPrisEntreTemps_409() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CANCELLED));
            when(bookingRepository.findConflicts(eq(10L), any(), any(), any(), any(), eq(5L)))
                    .thenReturn(List.of(booking(6L, otherStudent, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED)));
            UpdateBookingRequest req = new UpdateBookingRequest();
            req.setStatus("confirmed");

            assertError(() -> service.update(5L, req, admin), HttpStatus.CONFLICT, "déjà réservée");
        }

        @Test
        void adminStatutInvalide_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.PENDING));
            UpdateBookingRequest req = new UpdateBookingRequest();
            req.setStatus("termine");

            assertError(() -> service.update(5L, req, admin), HttpStatus.BAD_REQUEST, "Statut invalide");
        }

        @Test
        void reservationInexistante_404() {
            when(bookingRepository.findWithDetailsById(77L)).thenReturn(Optional.empty());

            assertError(() -> service.update(77L, new UpdateBookingRequest(), student),
                    HttpStatus.NOT_FOUND, "introuvable");
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    @Nested
    class Annulation {

        @Test
        void proprietaireAnnule_statutCancelledEtEmail() {
            Facility f = facility(10L, 30, false, true);
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));

            BookingResponse res = service.cancel(5L, student);

            assertThat(res.getStatus()).isEqualTo("cancelled");
            assertThat(publishedNotification().type()).isEqualTo(EmailService.Type.CANCELLED);
        }

        @Test
        void dejaAnnulee_400() {
            Facility f = facility(10L, 30, false, true);
            givenBooking(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CANCELLED));

            assertError(() -> service.cancel(5L, student), HttpStatus.BAD_REQUEST, "déjà annulée");
        }

        @Test
        void dejaCommencee_refuseePourUnUtilisateur_accepteePourUnAdmin() {
            Facility f = facility(10L, 30, false, true);
            givenBooking(booking(5L, student, f, TODAY, "09:30", "11:00", Status.CONFIRMED));

            assertError(() -> service.cancel(5L, student), HttpStatus.BAD_REQUEST, "déjà commencée");
            assertThat(service.cancel(5L, admin).getStatus()).isEqualTo("cancelled");
        }

        @Test
        void reservationDUnAutreUtilisateur_403() {
            Facility f = facility(10L, 30, false, true);
            givenBooking(booking(5L, otherStudent, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));

            assertError(() -> service.cancel(5L, student), HttpStatus.FORBIDDEN, "Accès refusé");
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    @Nested
    class Consultation {

        @Test
        void utilisateur_voitSeulementSesReservations_etSesStatistiques() {
            Facility f = facility(10L, 30, false, true);
            when(bookingRepository.findByUser_IdOrderByCreatedAtDesc(1L))
                    .thenReturn(List.of(booking(5L, student, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED)));
            when(bookingRepository.countByStatus(1L)).thenReturn(List.of(
                    statusCount(Status.CONFIRMED, 3L), statusCount(Status.CANCELLED, 1L)));
            when(bookingRepository.countUpcoming(1L, TODAY, BLOCKING)).thenReturn(2L);

            Map<String, Object> result = service.getAll(student);

            assertThat((List<?>) result.get("data")).hasSize(1);
            assertThat(result.get("stats")).isEqualTo(Map.of(
                    "total", 4L, "confirmed", 3L, "pending", 0L,
                    "cancelled", 1L, "rejected", 0L, "upcoming", 2L));
            verify(bookingRepository, never()).findAllByOrderByCreatedAtDesc();
        }

        @Test
        void admin_voitToutesLesReservations() {
            when(bookingRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());

            service.getAll(admin);

            verify(bookingRepository).findAllByOrderByCreatedAtDesc();
            verify(bookingRepository).countByStatus(null);
        }

        @Test
        void detailDUneReservationDUnAutre_403() {
            Facility f = facility(10L, 30, false, true);
            givenBooking(booking(5L, otherStudent, f, TOMORROW, "09:00", "10:00", Status.CONFIRMED));

            assertError(() -> service.getById(5L, student), HttpStatus.FORBIDDEN, "Accès refusé");
            assertThat(service.getById(5L, admin).getId()).isEqualTo(5L);
        }
    }

    // ── Outils ───────────────────────────────────────────────────────────────

    private Facility givenFacility(Facility f) {
        when(entityManager.find(Facility.class, f.getId(), LockModeType.PESSIMISTIC_WRITE)).thenReturn(f);
        return f;
    }

    private void givenBooking(Booking b) {
        when(bookingRepository.findWithDetailsById(b.getId())).thenReturn(Optional.of(b));
    }

    private BookingNotification publishedNotification() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(captor.capture());
        return (BookingNotification) captor.getValue();
    }

    private static void assertError(ThrowingCallable call, HttpStatus status, String messagePart) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(status);
                    assertThat(e.getReason()).contains(messagePart);
                });
    }

    private static User user(Long id, User.Role role) {
        return User.builder().id(id).name("Utilisateur " + id).email("u" + id + "@ensa.ma")
                .password("x").role(role).isActive(true).build();
    }

    private static Facility facility(Long id, int capacity, boolean requiresApproval, boolean active) {
        return Facility.builder().id(id).name("Salle " + id).location("Bloc A").capacity(capacity)
                .requiresApproval(requiresApproval).isActive(active).build();
    }

    private static Booking booking(Long id, User user, Facility f, LocalDate date,
                                   String start, String end, Status status) {
        return Booking.builder().id(id).user(user).facility(f).date(date)
                .startTime(LocalTime.parse(start)).endTime(LocalTime.parse(end))
                .status(status).attendees(5).build();
    }

    private static BookingRequest request(Long facilityId, LocalDate date, String start, String end, Integer attendees) {
        return BookingRequest.builder().facilityId(facilityId).date(date)
                .startTime(start).endTime(end).attendees(attendees).build();
    }

    private static UpdateBookingRequest update(LocalDate date, String start, String end) {
        UpdateBookingRequest req = new UpdateBookingRequest();
        req.setDate(date);
        req.setStartTime(start);
        req.setEndTime(end);
        return req;
    }

    private static BookingRepository.StatusCount statusCount(Status status, Long total) {
        return new BookingRepository.StatusCount() {
            @Override public Status getStatus() { return status; }
            @Override public Long getTotal() { return total; }
        };
    }
}
