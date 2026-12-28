package ma.ensa.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import ma.ensa.dto.request.BookingRequest;
import ma.ensa.dto.response.BookingResponse;
import ma.ensa.entity.Booking;
import ma.ensa.entity.Facility;
import ma.ensa.entity.User;
import ma.ensa.entity.UserNotification;
import ma.ensa.entity.WaitlistEntry;
import ma.ensa.entity.WaitlistEntry.Status;
import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.FacilityClosureRepository;
import ma.ensa.repository.UserNotificationRepository;
import ma.ensa.repository.UserRepository;
import ma.ensa.repository.WaitlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WaitlistServiceTest {

    @Mock private WaitlistRepository waitlistRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private FacilityClosureRepository closureRepository;
    @Mock private UserNotificationRepository notificationRepository;
    @Mock private UserRepository userRepository;
    @Mock private EntityManager entityManager;
    @Mock private BookingService bookingService;

    private WaitlistService service;
    private final Facility facility = Facility.builder().id(5L).name("Salle 5")
            .location("Bâtiment A").capacity(30).isActive(true).build();
    private final User student = user(1L, User.Role.STUDENT);
    private final User teacher = user(2L, User.Role.TEACHER);
    private final LocalDate date = LocalDate.now(ZoneId.of("Africa/Casablanca")).plusDays(2);

    @BeforeEach
    void setUp() {
        service = new WaitlistService(waitlistRepository, bookingRepository, closureRepository,
                notificationRepository, userRepository, entityManager, bookingService);
    }

    @Test
    void confirmationCreeLaReservationSeulementPourLeDetenteurDeLOffre() {
        WaitlistEntry offer = entry(11L, student, Status.OFFERED, LocalDateTime.now());
        offer.setOfferExpiresAt(java.time.Instant.now().plusSeconds(300));
        when(waitlistRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(offer));
        when(bookingService.create(any(BookingRequest.class), eq(student)))
                .thenReturn(BookingResponse.builder().id(25L).status("confirmed").build());
        when(waitlistRepository.save(offer)).thenReturn(offer);

        BookingResponse confirmed = service.confirm(11L, student);

        assertThat(confirmed.getId()).isEqualTo(25L);
        assertThat(offer.getStatus()).isEqualTo(Status.BOOKED);
        verify(bookingService).create(any(BookingRequest.class), eq(student));
    }

    @Test
    void expirationOuProprietaireDifferentBloqueLaConfirmation() {
        WaitlistEntry offer = entry(11L, student, Status.OFFERED, LocalDateTime.now());
        offer.setOfferExpiresAt(java.time.Instant.now().minusSeconds(1));
        when(waitlistRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(offer));

        assertThatThrownBy(() -> service.confirm(11L, student))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.confirm(11L, teacher))
                .isInstanceOf(ResponseStatusException.class);
        verify(bookingService, never()).create(any(), any());
    }

    @Test
    void offreVaDAbordALEnseignantPuisRespecteLeFifoDeSonRole() {
        WaitlistEntry firstStudent = entry(1L, student, Status.WAITING, LocalDateTime.now().minusMinutes(3));
        WaitlistEntry laterTeacher = entry(2L, teacher, Status.WAITING, LocalDateTime.now().minusMinutes(1));
        when(waitlistRepository.findByStatusAndDateGreaterThanEqualOrderByFacility_IdAscDateAscStartTimeAsc(
                Status.WAITING, LocalDate.now(ZoneId.of("Africa/Casablanca"))))
                .thenReturn(List.of(firstStudent, laterTeacher));
        when(entityManager.find(Facility.class, facility.getId(), LockModeType.PESSIMISTIC_WRITE)).thenReturn(facility);
        when(closureRepository.isClosed(facility.getId(), date)).thenReturn(false);
        when(bookingRepository.findConflicts(eq(facility.getId()), eq(date), any(), any(), any(), eq(null)))
                .thenReturn(List.of());
        when(waitlistRepository.existsActiveOfferConflict(eq(facility.getId()), eq(date), any(), any(),
                eq(Status.OFFERED), any())).thenReturn(false);
        when(waitlistRepository.findByFacility_IdAndDateAndStartTimeAndEndTimeAndStatus(
                facility.getId(), date, LocalTime.of(10, 0), LocalTime.of(11, 0), Status.WAITING))
                .thenReturn(List.of(firstStudent, laterTeacher));
        when(entityManager.find(eq(User.class), eq(student.getId()), eq(LockModeType.PESSIMISTIC_WRITE)))
                .thenReturn(student);
        when(waitlistRepository.save(any(WaitlistEntry.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.processWaitingEntries();

        assertThat(laterTeacher.getStatus()).isEqualTo(Status.OFFERED);
        assertThat(firstStudent.getStatus()).isEqualTo(Status.WAITING);
        ArgumentCaptor<UserNotification> notification = ArgumentCaptor.forClass(UserNotification.class);
        verify(notificationRepository).save(notification.capture());
        assertThat(notification.getValue().getUser()).isEqualTo(teacher);
    }

    private WaitlistEntry entry(Long id, User user, Status status, LocalDateTime createdAt) {
        return WaitlistEntry.builder().id(id).user(user).facility(facility).date(date)
                .startTime(LocalTime.of(10, 0)).endTime(LocalTime.of(11, 0))
                .attendees(10).status(status).createdAt(createdAt).build();
    }

    private static User user(Long id, User.Role role) {
        return User.builder().id(id).name("User " + id).email("u" + id + "@example.test")
                .role(role).isActive(true).build();
    }
}
