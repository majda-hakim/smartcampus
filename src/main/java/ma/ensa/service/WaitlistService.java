package ma.ensa.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import ma.ensa.dto.request.BookingRequest;
import ma.ensa.dto.response.BookingResponse;
import ma.ensa.dto.response.WaitlistEntryResponse;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class WaitlistService {

    private static final List<Booking.Status> BLOCKING_STATUSES =
            List.of(Booking.Status.CONFIRMED, Booking.Status.PENDING);
    private static final List<Status> ACTIVE_WAITLIST_STATUSES = List.of(Status.WAITING, Status.OFFERED);

    private final WaitlistRepository waitlistRepository;
    private final BookingRepository bookingRepository;
    private final FacilityClosureRepository closureRepository;
    private final UserNotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EntityManager entityManager;
    private final BookingService bookingService;

    @Value("${app.waitlist.offer-duration:PT30M}")
    private java.time.Duration offerDuration = java.time.Duration.ofMinutes(30);

    @Value("${app.timezone:Africa/Casablanca}")
    private String timezone = "Africa/Casablanca";

    @Transactional
    public WaitlistEntryResponse join(BookingRequest request, User user) {
        if (user.getRole() == User.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Les administrateurs ne peuvent pas rejoindre une liste d'attente");
        }
        bookingService.validateWaitlistRequest(request);
        if (waitlistRepository.existsByUser_IdAndFacility_IdAndDateAndStartTimeAndEndTimeAndStatusIn(
                user.getId(), request.getFacilityId(), request.getDate(),
                java.time.LocalTime.parse(request.getStartTime()),
                java.time.LocalTime.parse(request.getEndTime()), ACTIVE_WAITLIST_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Vous êtes déjà inscrit sur la liste d'attente de ce créneau");
        }
        Facility facility = entityManager.find(Facility.class, request.getFacilityId());
        if (facility == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Salle introuvable");
        }
        WaitlistEntry entry = WaitlistEntry.builder()
                .user(userRepository.getReferenceById(user.getId()))
                .facility(facility)
                .date(request.getDate())
                .startTime(java.time.LocalTime.parse(request.getStartTime()))
                .endTime(java.time.LocalTime.parse(request.getEndTime()))
                .attendees(request.getAttendees())
                .purpose(request.getPurpose() == null ? null : request.getPurpose().trim())
                .build();
        return WaitlistEntryResponse.from(waitlistRepository.save(entry));
    }

    @Transactional(readOnly = true)
    public List<WaitlistEntryResponse> list(Long userId) {
        return waitlistRepository.findByUser_IdOrderByCreatedAtDesc(userId).stream()
                .map(WaitlistEntryResponse::from).toList();
    }

    @Transactional
    public BookingResponse confirm(Long id, User currentUser) {
        WaitlistEntry entry = waitlistRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entrée de liste d'attente introuvable"));
        if (!Objects.equals(entry.getUser().getId(), currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cette proposition ne vous appartient pas");
        }
        if (entry.getStatus() != Status.OFFERED || entry.getOfferExpiresAt() == null
                || !entry.getOfferExpiresAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette proposition a expiré ou n'est plus disponible");
        }
        BookingRequest request = BookingRequest.builder()
                .facilityId(entry.getFacility().getId())
                .date(entry.getDate())
                .startTime(entry.getStartTime().toString())
                .endTime(entry.getEndTime().toString())
                .attendees(entry.getAttendees())
                .purpose(entry.getPurpose())
                .build();
        BookingResponse booking = bookingService.create(request, currentUser);
        entry.setStatus(Status.BOOKED);
        entry.setOfferExpiresAt(null);
        waitlistRepository.save(entry);
        return booking;
    }

    @Transactional
    public void cancel(Long id, User currentUser) {
        WaitlistEntry entry = waitlistRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entrée de liste d'attente introuvable"));
        if (!Objects.equals(entry.getUser().getId(), currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cette entrée ne vous appartient pas");
        }
        if (entry.getStatus() != Status.WAITING && entry.getStatus() != Status.OFFERED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette entrée ne peut plus être annulée");
        }
        entry.setStatus(Status.CANCELLED);
        entry.setOfferExpiresAt(null);
        waitlistRepository.save(entry);
    }

    @Transactional
    public void processWaitingEntries() {
        expireOffers();
        LocalDate today = LocalDate.now(java.time.ZoneId.of(timezone));
        List<WaitlistEntry> waiting = waitlistRepository
                .findByStatusAndDateGreaterThanEqualOrderByFacility_IdAscDateAscStartTimeAsc(Status.WAITING, today);
        Map<SlotKey, List<WaitlistEntry>> bySlot = new LinkedHashMap<>();
        waiting.forEach(entry -> bySlot.computeIfAbsent(SlotKey.of(entry), ignored -> new java.util.ArrayList<>()).add(entry));

        for (Map.Entry<SlotKey, List<WaitlistEntry>> slot : bySlot.entrySet()) {
            SlotKey key = slot.getKey();
            Facility facility = entityManager.find(Facility.class, key.facilityId(), LockModeType.PESSIMISTIC_WRITE);
            if (facility == null || !facility.isActive() || closureRepository.isClosed(facility.getId(), key.date())
                    || bookingRepository.findConflicts(facility.getId(), key.date(), key.startTime(), key.endTime(),
                    BLOCKING_STATUSES, null).size() > 0
                    || waitlistRepository.existsActiveOfferConflict(facility.getId(), key.date(),
                    key.startTime(), key.endTime(), Status.OFFERED, Instant.now())) {
                continue;
            }
            WaitlistEntry next = waitlistRepository.findByFacility_IdAndDateAndStartTimeAndEndTimeAndStatus(
                            key.facilityId(), key.date(), key.startTime(), key.endTime(), Status.WAITING)
                    .stream()
                    .filter(entry -> entry.getDate().equals(key.date()))
                    .filter(entry -> entry.getAttendees() == null || entry.getAttendees() <= facility.getCapacity())
                    .filter(this::hasBookingQuota)
                    .min(Comparator.comparingInt((WaitlistEntry entry) ->
                                    entry.getUser().getRole() == User.Role.TEACHER ? 0 : 1)
                            .thenComparing(WaitlistEntry::getCreatedAt))
                    .orElse(null);
            if (next == null) continue;
            next.setStatus(Status.OFFERED);
            next.setOfferExpiresAt(Instant.now().plus(offerDuration));
            waitlistRepository.save(next);
            notificationRepository.save(UserNotification.builder()
                    .user(next.getUser())
                    .title("Un créneau s'est libéré")
                    .message("Une place est proposée pour " + facility.getName() + " le " + next.getDate()
                            + " de " + next.getStartTime() + " à " + next.getEndTime()
                            + ". Confirmez avant " + next.getOfferExpiresAt() + ".")
                    .build());
        }
    }

    private void expireOffers() {
        List<WaitlistEntry> expired = waitlistRepository.findExpiredOffersForUpdate(Status.OFFERED, Instant.now());
        for (WaitlistEntry entry : expired) {
            entry.setStatus(Status.EXPIRED);
            entry.setOfferExpiresAt(null);
            waitlistRepository.save(entry);
        }
    }

    private boolean hasBookingQuota(WaitlistEntry entry) {
        if (entry.getUser().getRole() != User.Role.STUDENT) return true;
        User lockedUser = entityManager.find(User.class, entry.getUser().getId(), LockModeType.PESSIMISTIC_WRITE);
        if (lockedUser == null || !lockedUser.isActive()) return false;
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now(java.time.ZoneId.of(timezone));
        long activeBookings = bookingRepository.countActiveForUser(lockedUser.getId(), now.toLocalDate(),
                now.toLocalTime(), BLOCKING_STATUSES, null);
        long activeOffers = waitlistRepository.countByUser_IdAndStatusAndOfferExpiresAtAfter(
                lockedUser.getId(), Status.OFFERED, Instant.now());
        return activeBookings + activeOffers < BookingService.MAX_ACTIVE_STUDENT_BOOKINGS;
    }

    private record SlotKey(Long facilityId, LocalDate date, java.time.LocalTime startTime,
                           java.time.LocalTime endTime) {
        private static SlotKey of(WaitlistEntry entry) {
            return new SlotKey(entry.getFacility().getId(), entry.getDate(), entry.getStartTime(), entry.getEndTime());
        }
    }
}
