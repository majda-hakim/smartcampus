package ma.ensa.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Gestion des réservations.
 *
 * Règles métier, vérifiées à la création ET à chaque modification du créneau :
 *  1. la salle existe et est active ;
 *  2. l'heure de début est avant l'heure de fin ;
 *  3. la durée ne dépasse pas 8 heures ;
 *  4. le début n'est pas dans le passé (fuseau du campus, app.timezone) ;
 *  5. le nombre de participants ne dépasse pas la capacité de la salle ;
 *  6. aucune réservation confirmée ou en attente ne chevauche le créneau.
 * Statut initial : PENDING si la salle exige une validation (requiresApproval), sinon CONFIRMED.
 *
 * Droits : un utilisateur ne voit et ne gère que ses réservations (modification et
 * annulation tant qu'elles ne sont pas commencées) ; un admin voit
 * tout, peut changer le statut (valider / refuser) et ajouter une note.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    static final long MAX_DURATION_MINUTES = 8 * 60;
    private static final List<Status> BLOCKING_STATUSES = List.of(Status.CONFIRMED, Status.PENDING);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;

    /** Fuseau du campus, pour savoir si un créneau est déjà passé (même valeur que AvailabilityService). */
    @Value("${app.timezone:Africa/Casablanca}")
    private String timezone = "Africa/Casablanca";

    // ── Consultation ─────────────────────────────────────────────────────────

    /** { data: [...], stats: {...} } : toutes les réservations pour un admin, les siennes sinon. */
    @Transactional(readOnly = true)
    public Map<String, Object> getAll(User currentUser) {
        boolean admin = isAdmin(currentUser);
        List<Booking> bookings = admin
                ? bookingRepository.findAllByOrderByCreatedAtDesc()
                : bookingRepository.findByUser_IdOrderByCreatedAtDesc(currentUser.getId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("data", bookings.stream().map(BookingResponse::from).toList());
        result.put("stats", buildStats(admin ? null : currentUser.getId()));
        return result;
    }

    @Transactional(readOnly = true)
    public BookingResponse getById(Long id, User currentUser) {
        Booking booking = findBooking(id);
        enforceOwnerOrAdmin(booking, currentUser);
        return BookingResponse.from(booking);
    }

    // ── Création ─────────────────────────────────────────────────────────────

    @Transactional
    public BookingResponse create(BookingRequest req, User currentUser) {
        // Verrou sur la salle : deux demandes simultanées sont traitées l'une après l'autre.
        Facility facility = lockFacility(req.getFacilityId());
        LocalTime start = parseTime(req.getStartTime(), "début");
        LocalTime end = parseTime(req.getEndTime(), "fin");

        validateSlot(facility, req.getDate(), start, end, req.getAttendees(), null);

        Booking booking = Booking.builder()
                .user(userRepository.getReferenceById(currentUser.getId()))
                .facility(facility)
                .date(req.getDate())
                .startTime(start)
                .endTime(end)
                .status(facility.isRequiresApproval() ? Status.PENDING : Status.CONFIRMED)
                .purpose(trimToNull(req.getPurpose()))
                .attendees(req.getAttendees())
                .build();
        booking = bookingRepository.save(booking);

        log.info("Réservation créée : id={}, salle={}, utilisateur={}, statut={}",
                booking.getId(), facility.getId(), currentUser.getId(), booking.getStatus());
        events.publishEvent(BookingNotification.of(EmailService.Type.CREATED, booking));
        return BookingResponse.from(booking);
    }

    // ── Modification ─────────────────────────────────────────────────────────

    /**
     * Utilisateur : ses réservations en attente ou confirmées, pas encore commencées
     * (date, horaire, participants, objet). Après un changement d'horaire, le statut
     * est recalculé comme à la création : PENDING si la salle exige une validation,
     * sinon CONFIRMED.
     * Admin : toutes les réservations, plus le statut et la note.
     */
    @Transactional
    public BookingResponse update(Long id, UpdateBookingRequest req, User currentUser) {
        Booking booking = findBooking(id);
        boolean admin = isAdmin(currentUser);

        if (!admin) {
            enforceOwnerOrAdmin(booking, currentUser);
            if (req.getStatus() != null || req.getAdminNotes() != null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Seul un administrateur peut modifier le statut ou la note d'une réservation");
            }
            if (!BLOCKING_STATUSES.contains(booking.getStatus())) {
                throw badRequest("Une réservation " + EmailService.statusLabel(booking.getStatus())
                        .toLowerCase(Locale.FRENCH) + " ne peut plus être modifiée");
            }
            if (hasStarted(booking)) {
                throw badRequest("Impossible de modifier une réservation déjà commencée ou passée");
            }
        }

        LocalDate newDate = req.getDate() != null ? req.getDate() : booking.getDate();
        LocalTime newStart = req.getStartTime() != null ? parseTime(req.getStartTime(), "début") : booking.getStartTime();
        LocalTime newEnd = req.getEndTime() != null ? parseTime(req.getEndTime(), "fin") : booking.getEndTime();
        Integer newAttendees = req.getAttendees() != null ? req.getAttendees() : booking.getAttendees();
        boolean scheduleChanged = !newDate.equals(booking.getDate())
                || !newStart.equals(booking.getStartTime())
                || !newEnd.equals(booking.getEndTime());
        boolean slotChanged = scheduleChanged || !Objects.equals(newAttendees, booking.getAttendees());

        Status oldStatus = booking.getStatus();
        Status newStatus;
        if (admin && req.getStatus() != null) {
            newStatus = parseStatus(req.getStatus());
        } else if (!admin && scheduleChanged) {
            // Nouvel horaire choisi par l'utilisateur : nouvelle validation si la salle l'exige.
            newStatus = booking.getFacility().isRequiresApproval() ? Status.PENDING : Status.CONFIRMED;
        } else {
            newStatus = oldStatus;
        }
        boolean reactivated = !BLOCKING_STATUSES.contains(oldStatus) && BLOCKING_STATUSES.contains(newStatus);

        if (BLOCKING_STATUSES.contains(newStatus) && (slotChanged || reactivated)) {
            Facility facility = lockFacility(booking.getFacility().getId());
            if (slotChanged) {
                // Nouveau créneau : toutes les règles s'appliquent, comme à la création.
                validateSlot(facility, newDate, newStart, newEnd, newAttendees, booking.getId());
            } else {
                // Réservation annulée/refusée remise en vigueur par un admin :
                // le créneau a pu être pris entre-temps.
                ensureActive(facility);
                ensureNoConflict(facility, newDate, newStart, newEnd, booking.getId());
            }
        }

        booking.setDate(newDate);
        booking.setStartTime(newStart);
        booking.setEndTime(newEnd);
        booking.setAttendees(newAttendees);
        booking.setStatus(newStatus);
        if (req.getPurpose() != null) booking.setPurpose(trimToNull(req.getPurpose()));
        if (admin && req.getAdminNotes() != null) booking.setAdminNotes(trimToNull(req.getAdminNotes()));
        booking = bookingRepository.save(booking);

        if (newStatus != oldStatus) {
            log.info("Réservation {} : statut {} -> {} (par l'utilisateur {})", id, oldStatus, newStatus, currentUser.getId());
            events.publishEvent(BookingNotification.of(EmailService.Type.STATUS_CHANGED, booking));
        }
        return BookingResponse.from(booking);
    }

    // ── Annulation ───────────────────────────────────────────────────────────

    /** Annulation logique (statut CANCELLED) : l'historique est conservé. */
    @Transactional
    public BookingResponse cancel(Long id, User currentUser) {
        Booking booking = findBooking(id);
        enforceOwnerOrAdmin(booking, currentUser);

        if (!BLOCKING_STATUSES.contains(booking.getStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cette réservation est déjà " + EmailService.statusLabel(booking.getStatus()).toLowerCase(Locale.FRENCH));
        }
        if (!isAdmin(currentUser) && hasStarted(booking)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Impossible d'annuler une réservation déjà commencée ou passée");
        }

        booking.setStatus(Status.CANCELLED);
        booking = bookingRepository.save(booking);

        log.info("Réservation annulée : id={}, par l'utilisateur {}", id, currentUser.getId());
        events.publishEvent(BookingNotification.of(EmailService.Type.CANCELLED, booking));
        return BookingResponse.from(booking);
    }

    // ── Règles métier ────────────────────────────────────────────────────────

    /** Règles 1 à 6 (voir la Javadoc de la classe). excludeId : réservation modifiée, ou null. */
    void validateSlot(Facility facility, LocalDate date, LocalTime start, LocalTime end,
                      Integer attendees, Long excludeId) {
        ensureActive(facility);

        if (!start.isBefore(end)) {
            throw badRequest("L'heure de début doit être antérieure à l'heure de fin");
        }
        if (Duration.between(start, end).toMinutes() > MAX_DURATION_MINUTES) {
            throw badRequest("Une réservation ne peut pas dépasser 8 heures");
        }
        if (LocalDateTime.of(date, start).isBefore(now())) {
            throw badRequest("Impossible de réserver un créneau dans le passé");
        }
        if (attendees != null && attendees > facility.getCapacity()) {
            throw badRequest("Le nombre de participants (" + attendees
                    + ") dépasse la capacité de la salle (" + facility.getCapacity() + " places)");
        }
        ensureNoConflict(facility, date, start, end, excludeId);
    }

    private void ensureActive(Facility facility) {
        if (!facility.isActive()) {
            throw badRequest("Cette salle est désactivée et ne peut pas être réservée");
        }
    }

    private void ensureNoConflict(Facility facility, LocalDate date, LocalTime start, LocalTime end, Long excludeId) {
        List<Booking> conflicts = bookingRepository.findConflicts(
                facility.getId(), date, start, end, BLOCKING_STATUSES, excludeId);
        if (!conflicts.isEmpty()) {
            Booking c = conflicts.get(0);
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La salle est déjà réservée sur ce créneau (" + c.getStartTime().format(TIME_FMT)
                            + " – " + c.getEndTime().format(TIME_FMT) + ")");
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    LocalDateTime now() {
        return LocalDateTime.now(ZoneId.of(timezone));
    }

    private boolean hasStarted(Booking booking) {
        return !LocalDateTime.of(booking.getDate(), booking.getStartTime()).isAfter(now());
    }

    /**
     * Charge la salle en la verrouillant jusqu'à la fin de la transaction
     * (SELECT ... FOR UPDATE). Deux demandes simultanées sur la même salle sont
     * ainsi traitées l'une après l'autre : la seconde voit la réservation de la
     * première et le contrôle de chevauchement la refuse.
     *
     * On passe par l'EntityManager et non par une @Query de BookingRepository :
     * Spring Data JPA 3.5 réécrit "SELECT f FROM Facility f" en "SELECT new Facility()"
     * quand le type renvoyé n'est pas celui du repository, ce qui échoue.
     */
    private Facility lockFacility(Long facilityId) {
        Facility facility = facilityId == null ? null
                : entityManager.find(Facility.class, facilityId, LockModeType.PESSIMISTIC_WRITE);
        if (facility == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Salle introuvable : " + facilityId);
        }
        return facility;
    }

    private Booking findBooking(Long id) {
        return bookingRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Réservation introuvable : " + id));
    }

    private static void enforceOwnerOrAdmin(Booking booking, User currentUser) {
        if (!isAdmin(currentUser) && !booking.getUser().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Accès refusé : cette réservation ne vous appartient pas");
        }
    }

    private static boolean isAdmin(User user) {
        return user != null && user.getRole() == User.Role.ADMIN;
    }

    private static LocalTime parseTime(String value, String label) {
        try {
            return LocalTime.parse(value.trim(), TIME_FMT);
        } catch (DateTimeParseException | NullPointerException e) {
            throw badRequest("L'heure de " + label + " doit être au format HH:mm");
        }
    }

    private static Status parseStatus(String value) {
        try {
            return Status.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw badRequest("Statut invalide : " + value
                    + " (valeurs possibles : confirmed, pending, cancelled, rejected)");
        }
    }

    private Map<String, Object> buildStats(Long userId) {
        Map<Status, Long> counts = new LinkedHashMap<>();
        for (Status s : Status.values()) counts.put(s, 0L);
        bookingRepository.countByStatus(userId).forEach(c -> counts.put(c.getStatus(), c.getTotal()));

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", counts.values().stream().mapToLong(Long::longValue).sum());
        counts.forEach((status, total) -> stats.put(status.name().toLowerCase(Locale.ROOT), total));
        stats.put("upcoming", bookingRepository.countUpcoming(userId, now().toLocalDate(), BLOCKING_STATUSES));
        return stats;
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
