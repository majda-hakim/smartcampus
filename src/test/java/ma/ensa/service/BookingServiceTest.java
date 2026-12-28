package ma.ensa.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ma.ensa.dto.request.BookingArbitrationRequest;
import ma.ensa.dto.request.BookingRequest;
import ma.ensa.dto.request.UpdateBookingRequest;
import ma.ensa.dto.response.BookingResponse;
import ma.ensa.entity.Booking;
import ma.ensa.entity.Booking.Status;
import ma.ensa.entity.AcademicDepartment;
import ma.ensa.entity.AcademicGroup;
import ma.ensa.entity.Facility;
import ma.ensa.entity.User;
import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.FacilityClosureRepository;
import ma.ensa.repository.FacilityRepository;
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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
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
    @Mock private FacilityRepository facilityRepository;
    @Mock private UserRepository userRepository;
    @Mock private EntityManager entityManager;
    @Mock private ApplicationEventPublisher events;
    @Mock private FacilityClosureRepository closureRepository;

    private BookingService service;

    private final User student = user(1L, User.Role.STUDENT);
    private final User otherStudent = user(2L, User.Role.STUDENT);
    private final User teacher = user(3L, User.Role.TEACHER);
    private final User admin = user(9L, User.Role.ADMIN);

    @BeforeEach
    void setUp() {
        service = spy(new BookingService(bookingRepository, facilityRepository, userRepository,
                entityManager, events, closureRepository));
        doReturn(NOW).when(service).now();

        when(userRepository.getReferenceById(anyLong()))
                .thenAnswer(inv -> List.of(student, otherStudent, teacher, admin).stream()
                        .filter(u -> u.getId().equals(inv.getArgument(0))).findFirst().orElseThrow());
        when(entityManager.find(eq(User.class), anyLong(), eq(LockModeType.PESSIMISTIC_WRITE)))
                .thenAnswer(inv -> List.of(student, otherStudent, teacher, admin).stream()
                        .filter(u -> u.getId().equals(inv.getArgument(1))).findFirst().orElse(null));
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
        void reservationEtReponseConserventLeGroupeDeLEtudiant() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            AcademicGroup group = AcademicGroup.builder()
                    .department(AcademicDepartment.builder().name("Mathématiques et Informatique").build())
                    .groupCode("C1")
                    .build();
            student.setAcademicGroup(group);

            BookingResponse response = service.create(
                    request(f.getId(), TOMORROW, "09:00", "10:00", 20), student);

            assertThat(response.getAcademicGroup()).isEqualTo("C1");
            assertThat(response.getAcademicDepartment()).isEqualTo("Mathématiques et Informatique");
            ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
            verify(bookingRepository).save(saved.capture());
            assertThat(saved.getValue().getAcademicGroup()).isEqualTo(group);
        }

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
        void serieRecurrenteCreeToutesLesOccurrencesHebdomadaires() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            BookingRequest req = request(f.getId(), TOMORROW, "09:00", "10:00", 5);
            req.setRecurrenceEndDate(TOMORROW.plusWeeks(2));

            List<BookingResponse> created = service.createRecurring(req, student);

            assertThat(created).hasSize(3)
                    .extracting(BookingResponse::getDate)
                    .containsExactly(TOMORROW, TOMORROW.plusWeeks(1), TOMORROW.plusWeeks(2));
            assertThat(created).extracting(BookingResponse::getSeriesId).doesNotContainNull().containsOnly(created.get(0).getSeriesId());
        }

        @Test
        void serieRecurrenteConflitSurUneOccurrenceNeCreeAucuneReservation() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            LocalDate conflictDate = TOMORROW.plusWeeks(1);
            BookingRequest req = request(f.getId(), TOMORROW, "09:00", "10:00", 5);
            req.setRecurrenceEndDate(conflictDate);
            Booking conflict = booking(77L, otherStudent, f, conflictDate, "09:00", "10:00", Status.CONFIRMED);
            when(bookingRepository.findConflicts(eq(10L), eq(conflictDate), any(), any(), any(), isNull()))
                    .thenReturn(List.of(conflict));

            assertError(() -> service.createRecurring(req, student), HttpStatus.CONFLICT, "déjà réservée");

            verify(bookingRepository, never()).save(any());
            verify(events, never()).publishEvent(any(Object.class));
        }

        @Test
        void fermetureInterditUneReservation() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            when(closureRepository.isClosed(f.getId(), TOMORROW)).thenReturn(true);

            assertError(() -> service.create(request(f.getId(), TOMORROW, "09:00", "10:00", 5), student),
                    HttpStatus.BAD_REQUEST, "fermée");
            verify(bookingRepository, never()).save(any());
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
        void dureeDeQuatreHeuresExactement_acceptee() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            BookingResponse res = service.create(request(f.getId(), TOMORROW, "08:00", "12:00", 5), student);

            assertThat(res.getStatus()).isEqualTo("confirmed");
        }

        @Test
        void dureeSuperieureAQuatreHeures_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            assertError(() -> service.create(request(f.getId(), TOMORROW, "08:00", "12:30", 5), student),
                    HttpStatus.BAD_REQUEST, "30 minutes et 4 heures");
        }

        @Test
        void dureeInferieureA30Minutes_400() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            assertError(() -> service.create(request(f.getId(), TOMORROW, "09:00", "09:15", 5), student),
                    HttpStatus.BAD_REQUEST, "30 minutes");
        }

        @Test
        void dimancheEtHeuresHorsPlageRefuses() {
            Facility f = givenFacility(facility(10L, 30, false, true));

            assertError(() -> service.create(request(f.getId(), TOMORROW.with(java.time.DayOfWeek.SUNDAY),
                    "09:00", "10:00", 5), student), HttpStatus.BAD_REQUEST, "dimanche");
            assertError(() -> service.create(request(f.getId(), TOMORROW, "19:30", "20:30", 5), student),
                    HttpStatus.BAD_REQUEST, "08:00 et 20:00");
        }

        @Test
        void quotaEtudiantBloqueUneSerieQuiDepasseTroisReservations() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            BookingRequest req = request(f.getId(), TOMORROW, "09:00", "10:00", 5);
            req.setRecurrenceEndDate(TOMORROW.plusWeeks(1));
            when(bookingRepository.countActiveForUser(eq(student.getId()), any(), any(), eq(BLOCKING), isNull()))
                    .thenReturn(2L);

            assertError(() -> service.createRecurring(req, student), HttpStatus.CONFLICT, "plus de 3");
            verify(bookingRepository, never()).save(any());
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

        @Test
        void demandeEnseignanteSupplanteUneDemandeEtudianteEnAttente() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            Booking studentPending = booking(50L, student, f, TOMORROW, "10:00", "12:00", Status.PENDING);
            when(bookingRepository.findConflicts(eq(10L), eq(TOMORROW), any(), any(), any(), isNull()))
                    .thenReturn(List.of(studentPending));

            BookingResponse response = service.create(
                    request(f.getId(), TOMORROW, "10:00", "12:00", 5), teacher);

            assertThat(response.getStatus()).isEqualTo("confirmed");
            assertThat(response.getPriorityLevel()).isEqualTo(2);
            assertThat(studentPending.getStatus()).isEqualTo(Status.REJECTED);
            assertThat(studentPending.getAdminNotes()).contains("demande enseignante prioritaire");
            verify(events, org.mockito.Mockito.times(2)).publishEvent(any(Object.class));
        }

        @Test
        void demandeEnseignanteNeDeplacePasElleMemeUneReservationEtudianteConfirmee() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            Booking studentConfirmed = booking(50L, student, f, TOMORROW, "10:00", "12:00", Status.CONFIRMED);
            when(bookingRepository.findConflicts(eq(10L), eq(TOMORROW), any(), any(), any(), isNull()))
                    .thenReturn(List.of(studentConfirmed));

            BookingResponse response = service.create(
                    request(f.getId(), TOMORROW, "10:00", "12:00", 5), teacher);

            assertThat(response.getStatus()).isEqualTo("pending");
            assertThat(response.isArbitrationRequired()).isTrue();
            assertThat(studentConfirmed.getStatus()).isEqualTo(Status.CONFIRMED);
            verify(bookingRepository).save(any(Booking.class));
        }
    }

    @Nested
    class Arbitration {

        @Test
        void adminDeplaceEtudiantAvecMotifPuisConfirmeDemandeEnseignante() {
            Facility requestedFacility = facility(10L, 30, false, true);
            requestedFacility.setFacilityType("room");
            Facility alternative = facility(20L, 30, false, true);
            alternative.setFacilityType("room");
            when(entityManager.find(Facility.class, 10L, LockModeType.PESSIMISTIC_WRITE))
                    .thenReturn(requestedFacility);
            when(entityManager.find(Facility.class, 20L, LockModeType.PESSIMISTIC_WRITE))
                    .thenReturn(alternative);

            Booking teacherRequest = booking(70L, teacher, requestedFacility, TOMORROW,
                    "10:00", "12:00", Status.PENDING);
            teacherRequest.setArbitrationRequired(true);
            Booking studentReservation = booking(71L, student, requestedFacility, TOMORROW,
                    "10:00", "12:00", Status.CONFIRMED);
            when(bookingRepository.findWithDetailsById(70L)).thenReturn(Optional.of(teacherRequest));
            when(bookingRepository.findWithDetailsByIdForUpdate(71L)).thenReturn(Optional.of(studentReservation));
            when(bookingRepository.findConflicts(eq(10L), eq(TOMORROW), any(), any(), any(), eq(70L)))
                    .thenReturn(List.of(studentReservation), List.of());

            BookingArbitrationRequest.Displacement displacement = new BookingArbitrationRequest.Displacement();
            displacement.setStudentBookingId(71L);
            displacement.setAlternativeFacilityId(20L);
            BookingArbitrationRequest req = new BookingArbitrationRequest();
            req.setJustification("Priorité pédagogique justifiée");
            req.setDisplacements(List.of(displacement));

            var result = service.arbitrate(70L, req, admin);

            assertThat(result.teacherBooking().getStatus()).isEqualTo("confirmed");
            assertThat(result.movedBookings()).singleElement()
                    .satisfies(moved -> {
                        assertThat(moved.getFacilityId()).isEqualTo(20L);
                        assertThat(moved.getAdminNotes()).contains("Priorité pédagogique justifiée");
                    });
            assertThat(studentReservation.getStatus()).isEqualTo(Status.CONFIRMED);
            assertThat(studentReservation.getFacility()).isSameAs(alternative);
            assertThat(teacherRequest.isArbitrationRequired()).isFalse();
            ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
            verify(events, org.mockito.Mockito.times(2)).publishEvent(published.capture());
            assertThat(published.getAllValues())
                    .extracting(event -> ((BookingNotification) event).type())
                    .containsExactly(EmailService.Type.MOVED, EmailService.Type.STATUS_CHANGED);
            assertThat(((BookingNotification) published.getAllValues().get(0)).adminNotes())
                    .contains("Priorité pédagogique justifiée");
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
                    HttpStatus.BAD_REQUEST, "4 heures");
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
        void adminNePeutPasConfirmerDirectementUneDemandeAvecArbitrageRequis() {
            Facility f = givenFacility(facility(10L, 30, false, true));
            Booking request = booking(5L, teacher, f, TOMORROW, "09:00", "10:00", Status.PENDING);
            request.setArbitrationRequired(true);
            givenBooking(request);
            UpdateBookingRequest req = new UpdateBookingRequest();
            req.setStatus("confirmed");

            assertError(() -> service.update(5L, req, admin), HttpStatus.CONFLICT, "arbitrage");
            verify(bookingRepository, never()).save(any());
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

    @Test
    void exportCalendrierIcsContientUnEvenementEchappeEnUtc() {
        Facility f = facility(10L, 30, false, true);
        f.setLocation("Bâtiment A, salle;1");
        Booking booking = booking(22L, student, f, TOMORROW, "10:00", "11:00", Status.PENDING);
        booking.setPurpose("TP, réseaux; niveau 2");
        when(bookingRepository.findByUser_IdOrderByCreatedAtDesc(student.getId())).thenReturn(List.of(booking));

        String calendar = service.calendarIcs(student);

        String expectedStart = LocalDateTime.of(TOMORROW, LocalTime.of(10, 0))
                .atZone(ZoneId.of("Africa/Casablanca"))
                .withZoneSameInstant(ZoneOffset.UTC)
                .format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"));
        assertThat(calendar).contains("BEGIN:VCALENDAR", "BEGIN:VEVENT", "UID:booking-22@smartcampus",
                "DTSTART:" + expectedStart, "STATUS:TENTATIVE",
                "SUMMARY:Réservation - Salle 10", "LOCATION:Bâtiment A\\, salle\\;1",
                "DESCRIPTION:TP\\, réseaux\\; niveau 2", "END:VCALENDAR");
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
