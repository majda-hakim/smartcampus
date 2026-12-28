package ma.ensa.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensa.dto.request.BookingRequest;
import ma.ensa.dto.request.BookingArbitrationRequest;
import ma.ensa.dto.request.UpdateBookingRequest;
import ma.ensa.dto.response.BookingArbitrationOptionsResponse;
import ma.ensa.dto.response.BookingArbitrationResult;
import ma.ensa.dto.response.BookingResponse;
import ma.ensa.entity.Booking;
import ma.ensa.entity.Booking.Status;
import ma.ensa.entity.Facility;
import ma.ensa.entity.User;
import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.FacilityClosureRepository;
import ma.ensa.repository.FacilityRepository;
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
import java.time.DayOfWeek;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;

/**
 * Gestion des réservations.
 *
 * Règles métier, vérifiées à la création ET à chaque modification du créneau :
 *  1. la salle existe et est active ;
 *  2. l'heure de début est avant l'heure de fin ;
 *  3. la durée est comprise entre 30 minutes et 4 heures, dans les horaires du campus ;
 *  4. le début n'est pas dans le passé (fuseau du campus, app.timezone) ;
 *  5. le nombre de participants ne dépasse pas la capacité de la salle ;
 *  6. les conflits sont résolus selon le rôle : l'enseignant peut remplacer les demandes étudiantes
 *     en attente; une réservation étudiante confirmée exige un arbitrage administratif.
 * Statut initial : PENDING si la salle exige une validation ou un arbitrage, sinon CONFIRMED.
 *
 * Droits : un utilisateur ne voit et ne gère que ses réservations (modification et
 * annulation tant qu'elles ne sont pas commencées) ; un admin voit
 * tout, peut changer le statut (valider / refuser) et ajouter une note.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    static final long MIN_DURATION_MINUTES = 30;
    static final long MAX_DURATION_MINUTES = 4 * 60;
    static final int MAX_ACTIVE_STUDENT_BOOKINGS = 3;
    private static final LocalTime OPENING_TIME = LocalTime.of(8, 0);
    private static final LocalTime CLOSING_TIME = LocalTime.of(20, 0);
    private static final List<Status> BLOCKING_STATUSES = List.of(Status.CONFIRMED, Status.PENDING);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter ICS_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

    private final BookingRepository bookingRepository;
    private final FacilityRepository facilityRepository;
    private final UserRepository userRepository;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;
    private final FacilityClosureRepository closureRepository;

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

    @Transactional(readOnly = true)
    public String calendarIcs(User user) {
        StringBuilder calendar = new StringBuilder("""
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//SmartCampus//Reservations//FR
                CALSCALE:GREGORIAN
                METHOD:PUBLISH
                """);
        for (Booking booking : bookingRepository.findByUser_IdOrderByCreatedAtDesc(user.getId()).stream()
                .filter(b -> BLOCKING_STATUSES.contains(b.getStatus()))
                .filter(b -> !b.getDate().isBefore(now().toLocalDate()))
                .toList()) {
            ZoneId campusZone = ZoneId.of(timezone);
            String start = LocalDateTime.of(booking.getDate(), booking.getStartTime())
                    .atZone(campusZone).withZoneSameInstant(ZoneOffset.UTC).format(ICS_TIME_FMT);
            String end = LocalDateTime.of(booking.getDate(), booking.getEndTime())
                    .atZone(campusZone).withZoneSameInstant(ZoneOffset.UTC).format(ICS_TIME_FMT);
            calendar.append("BEGIN:VEVENT\r\n")
                    .append("UID:booking-").append(booking.getId()).append("@smartcampus\r\n")
                    .append("DTSTAMP:").append(java.time.Instant.now().atZone(ZoneOffset.UTC).format(ICS_TIME_FMT)).append("\r\n")
                    .append("DTSTART:").append(start).append("\r\n")
                    .append("DTEND:").append(end).append("\r\n")
                    .append("STATUS:").append(booking.getStatus() == Status.PENDING ? "TENTATIVE" : "CONFIRMED").append("\r\n")
                    .append("SUMMARY:").append(escapeIcs("Réservation - " + booking.getFacility().getName())).append("\r\n")
                    .append("LOCATION:").append(escapeIcs(booking.getFacility().getLocation())).append("\r\n");
            if (StringUtils.hasText(booking.getPurpose())) {
                calendar.append("DESCRIPTION:").append(escapeIcs(booking.getPurpose())).append("\r\n");
            }
            calendar.append("END:VEVENT\r\n");
        }
        return calendar.append("END:VCALENDAR\r\n").toString();
    }

    @Transactional(readOnly = true)
    public BookingArbitrationOptionsResponse getArbitrationOptions(Long id, User currentUser) {
        requireAdmin(currentUser);
        Booking request = findBooking(id);
        ensureArbitrationPending(request);

        List<Booking> requests = seriesBookings(request, false);
        Map<Long, Booking> conflicts = new LinkedHashMap<>();
        for (Booking occurrence : requests) {
            for (Booking conflict : conflicts(occurrence.getFacility(), occurrence.getDate(),
                    occurrence.getStartTime(), occurrence.getEndTime(), occurrence.getId())) {
                if (conflict.getStatus() == Status.CONFIRMED
                        && conflict.getUser().getRole() == User.Role.STUDENT) {
                    conflicts.putIfAbsent(conflict.getId(), conflict);
                }
            }
        }
        if (conflicts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Aucune réservation étudiante confirmée ne nécessite actuellement un arbitrage");
        }

        List<BookingArbitrationOptionsResponse.ConflictOption> options = conflicts.values().stream()
                .map(booking -> new BookingArbitrationOptionsResponse.ConflictOption(
                        BookingResponse.from(booking),
                        findAvailableAlternatives(booking.getFacility(), booking.getDate(),
                                booking.getStartTime(), booking.getEndTime(), booking.getAttendees(), booking.getId())
                                .stream()
                                .map(facility -> new BookingArbitrationOptionsResponse.FacilityOption(
                                        facility.getId(), facility.getName(), facility.getLocation(), facility.getCapacity()))
                                .toList()))
                .toList();
        return new BookingArbitrationOptionsResponse(id, options);
    }

    @Transactional
    public BookingArbitrationResult arbitrate(Long id, BookingArbitrationRequest req, User currentUser) {
        requireAdmin(currentUser);
        String justification = trimToNull(req.getJustification());
        if (justification == null || justification.length() < 10 || justification.length() > 500) {
            throw badRequest("La justification doit contenir entre 10 et 500 caractères");
        }
        Booking request = findBooking(id);
        ensureArbitrationPending(request);

        Map<Long, Long> selectedFacilities = new LinkedHashMap<>();
        for (BookingArbitrationRequest.Displacement displacement : req.getDisplacements()) {
            if (selectedFacilities.putIfAbsent(displacement.getStudentBookingId(),
                    displacement.getAlternativeFacilityId()) != null) {
                throw badRequest("Une réservation étudiante ne peut apparaître qu'une seule fois dans l'arbitrage");
            }
        }

        List<Booking> requests = seriesBookings(request, true);
        Set<Long> facilityIds = new LinkedHashSet<>();
        requests.forEach(booking -> facilityIds.add(booking.getFacility().getId()));
        facilityIds.addAll(selectedFacilities.values());
        Map<Long, Facility> lockedFacilities = lockFacilities(facilityIds);

        Map<Long, Booking> confirmedConflicts = new LinkedHashMap<>();
        for (Booking occurrence : requests) {
            for (Booking conflict : conflicts(occurrence.getFacility(), occurrence.getDate(),
                    occurrence.getStartTime(), occurrence.getEndTime(), occurrence.getId())) {
                if (conflict.getStatus() == Status.CONFIRMED
                        && conflict.getUser().getRole() == User.Role.STUDENT) {
                    confirmedConflicts.putIfAbsent(conflict.getId(), conflict);
                } else if (conflict.getUser().getRole() != User.Role.STUDENT) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Le créneau comporte un autre conflit que cet arbitrage ne peut pas déplacer");
                }
            }
        }
        if (!confirmedConflicts.keySet().equals(selectedFacilities.keySet())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Les conflits ont changé. Actualisez les options d'arbitrage avant de réessayer.");
        }
        if (requests.stream().anyMatch(occurrence -> occurrence.getStatus() != Status.PENDING
                || !occurrence.isArbitrationRequired()
                || occurrence.getUser().getRole() != User.Role.TEACHER)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La série de demandes a changé et ne peut plus être arbitrée en une seule opération");
        }

        List<MovePlan> movePlans = new ArrayList<>();
        for (Map.Entry<Long, Long> selection : selectedFacilities.entrySet()) {
            Booking studentBooking = bookingRepository.findWithDetailsByIdForUpdate(selection.getKey())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Réservation étudiante introuvable : " + selection.getKey()));
            if (studentBooking.getStatus() != Status.CONFIRMED
                    || studentBooking.getUser().getRole() != User.Role.STUDENT
                    || !confirmedConflicts.containsKey(studentBooking.getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "La réservation étudiante n'est plus éligible à un déplacement");
            }

            Facility alternative = lockedFacilities.get(selection.getValue());
            if (alternative == null || alternative.getId().equals(studentBooking.getFacility().getId())
                    || !alternative.isActive()
                    || !Objects.equals(alternative.getFacilityType(), studentBooking.getFacility().getFacilityType())) {
                throw badRequest("La salle alternative doit être active et du même type");
            }
            validateSlot(alternative, studentBooking.getDate(), studentBooking.getStartTime(),
                    studentBooking.getEndTime(), studentBooking.getAttendees(), studentBooking.getId());
            MovePlan plan = new MovePlan(studentBooking, alternative);
            if (movePlans.stream().anyMatch(existing -> overlaps(existing, plan))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Deux réservations déplacées ne peuvent pas se chevaucher dans la même salle alternative");
            }
            movePlans.add(plan);
        }

        List<BookingResponse> movedBookings = new ArrayList<>();
        for (MovePlan plan : movePlans) {
            Booking studentBooking = plan.booking();
            studentBooking.setFacility(plan.facility());
            studentBooking.setAdminNotes("Déplacée par arbitrage administratif : " + justification);
            studentBooking = bookingRepository.save(studentBooking);
            events.publishEvent(BookingNotification.of(EmailService.Type.MOVED, studentBooking));
            movedBookings.add(BookingResponse.from(studentBooking));
        }

        for (Booking occurrence : requests) {
            List<Booking> remainingConflicts = conflicts(occurrence.getFacility(), occurrence.getDate(),
                    occurrence.getStartTime(), occurrence.getEndTime(), occurrence.getId());
            for (Booking conflict : remainingConflicts) {
                if (conflict.getUser().getRole() == User.Role.STUDENT && conflict.getStatus() == Status.PENDING) {
                    rejectPendingStudent(conflict);
                } else {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Un conflit non résolu empêche la confirmation de la demande enseignante");
                }
            }
            occurrence.setStatus(Status.CONFIRMED);
            occurrence.setArbitrationRequired(false);
            occurrence.setAdminNotes(justification);
            occurrence = bookingRepository.save(occurrence);
            events.publishEvent(BookingNotification.of(EmailService.Type.STATUS_CHANGED, occurrence));
        }

        List<BookingResponse> series = requests.stream().map(BookingResponse::from).toList();
        BookingResponse teacherBooking = series.stream()
                .filter(booking -> booking.getId().equals(id))
                .findFirst()
                .orElseThrow();
        return new BookingArbitrationResult(teacherBooking, movedBookings, series);
    }

    // ── Création ─────────────────────────────────────────────────────────────

    @Transactional
    public BookingResponse create(BookingRequest req, User currentUser) {
        // Verrou sur la salle : deux demandes simultanées sont traitées l'une après l'autre.
        Facility facility = lockFacility(req.getFacilityId());
        User requester = lockRequester(currentUser);
        LocalTime start = parseTime(req.getStartTime(), "début");
        LocalTime end = parseTime(req.getEndTime(), "fin");

        validateSlot(facility, req.getDate(), start, end, req.getAttendees(), null, false);
        ensureStudentQuota(requester, 1, null);
        List<Booking> conflicts = conflicts(facility, req.getDate(), start, end, null);
        PriorityConflicts priorityConflicts = inspectPriorityConflicts(
                requester, facility, req.getDate(), start, end, req.getAttendees(), conflicts);
        boolean arbitrationRequired = !priorityConflicts.confirmedStudents().isEmpty();
        if (!arbitrationRequired) {
            rejectPendingStudents(priorityConflicts.pendingStudents());
        }
        return createBooking(req, requester, facility, req.getDate(), start, end, null, arbitrationRequired);
    }

    @Transactional
    public List<BookingResponse> createRecurring(BookingRequest req, User currentUser) {
        LocalDate endDate = req.getRecurrenceEndDate();
        if (endDate == null) {
            return List.of(create(req, currentUser));
        }
        if (!endDate.isAfter(req.getDate())
                || Duration.between(req.getDate().atStartOfDay(), endDate.atStartOfDay()).toDays() > 90) {
            throw badRequest("La récurrence doit se terminer dans les 90 jours suivant la première date");
        }

        Facility facility = lockFacility(req.getFacilityId());
        User requester = lockRequester(currentUser);
        LocalTime start = parseTime(req.getStartTime(), "début");
        LocalTime end = parseTime(req.getEndTime(), "fin");
        UUID seriesId = UUID.randomUUID();
        List<LocalDate> dates = new ArrayList<>();
        for (LocalDate date = req.getDate(); !date.isAfter(endDate); date = date.plusWeeks(1)) {
            dates.add(date);
        }
        ensureStudentQuota(requester, dates.size(), null);

        Map<LocalDate, PriorityConflicts> conflictsByDate = new LinkedHashMap<>();
        boolean arbitrationRequired = false;
        for (LocalDate date : dates) {
            validateSlot(facility, date, start, end, req.getAttendees(), null, false);
            List<Booking> conflicts = conflicts(facility, date, start, end, null);
            PriorityConflicts priorityConflicts = inspectPriorityConflicts(
                    requester, facility, date, start, end, req.getAttendees(), conflicts);
            conflictsByDate.put(date, priorityConflicts);
            arbitrationRequired |= !priorityConflicts.confirmedStudents().isEmpty();
        }

        if (!arbitrationRequired) {
            conflictsByDate.values().stream()
                    .flatMap(conflicts -> conflicts.pendingStudents().stream())
                    .collect(java.util.stream.Collectors.toMap(Booking::getId, booking -> booking,
                            (first, second) -> first, LinkedHashMap::new))
                    .values()
                    .forEach(this::rejectPendingStudent);
        }

        List<BookingResponse> created = new ArrayList<>();
        for (LocalDate date : dates) {
            created.add(createBooking(req, requester, facility, date, start, end, seriesId, arbitrationRequired));
        }
        return created;
    }

    @Transactional
    public void validateWaitlistRequest(BookingRequest req) {
        Facility facility = lockFacility(req.getFacilityId());
        LocalTime start = parseTime(req.getStartTime(), "début");
        LocalTime end = parseTime(req.getEndTime(), "fin");
        validateSlot(facility, req.getDate(), start, end, req.getAttendees(), null, false);
        if (conflicts(facility, req.getDate(), start, end, null).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ce créneau est disponible. Créez directement une réservation.");
        }
    }

    private BookingResponse createBooking(BookingRequest req, User currentUser, Facility facility,
                                          LocalDate date, LocalTime start, LocalTime end, UUID seriesId,
                                          boolean arbitrationRequired) {
        Booking booking = Booking.builder()
                .user(userRepository.getReferenceById(currentUser.getId()))
                .facility(facility)
                .academicGroup(currentUser.getAcademicGroup())
                .date(date)
                .startTime(start)
                .endTime(end)
                .status(arbitrationRequired || facility.isRequiresApproval() ? Status.PENDING : Status.CONFIRMED)
                .purpose(trimToNull(req.getPurpose()))
                .attendees(req.getAttendees())
                .seriesId(seriesId)
                .arbitrationRequired(arbitrationRequired)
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
        if (booking.isArbitrationRequired() && !admin && slotChanged) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette demande enseignante attend un arbitrage administratif et ne peut pas être modifiée");
        }
        if (admin && newStatus == Status.CONFIRMED && booking.isArbitrationRequired()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette demande doit être confirmée via l'arbitrage administratif");
        }
        if (admin && booking.isArbitrationRequired() && newStatus != Status.PENDING
                && newStatus != Status.REJECTED && newStatus != Status.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette demande doit être refusée ou traitée via l'arbitrage administratif");
        }
        if (admin && newStatus == Status.CONFIRMED && booking.getSeriesId() != null
                && bookingRepository.hasArbitrationRequiredInSeries(booking.getSeriesId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette série doit être confirmée via l'arbitrage administratif");
        }
        if (admin && booking.isArbitrationRequired() && newStatus == Status.REJECTED) {
            List<Booking> requests = seriesBookings(booking, true);
            for (Booking occurrence : requests) {
                if (occurrence.getStatus() == Status.PENDING && occurrence.isArbitrationRequired()) {
                    occurrence.setStatus(Status.REJECTED);
                    occurrence.setAdminNotes(req.getAdminNotes() == null ? null : trimToNull(req.getAdminNotes()));
                    occurrence.setArbitrationRequired(false);
                    occurrence = bookingRepository.save(occurrence);
                    events.publishEvent(BookingNotification.of(EmailService.Type.STATUS_CHANGED, occurrence));
                }
            }
            return BookingResponse.from(requests.stream()
                    .filter(occurrence -> occurrence.getId().equals(id))
                    .findFirst().orElse(booking));
        }
        boolean reactivated = !BLOCKING_STATUSES.contains(oldStatus) && BLOCKING_STATUSES.contains(newStatus);

        if (BLOCKING_STATUSES.contains(newStatus) && (slotChanged || reactivated)) {
            Facility facility = lockFacility(booking.getFacility().getId());
            if (reactivated) {
                lockStudentForQuota(booking.getUser());
                ensureStudentQuota(booking.getUser(), 1, booking.getId());
            }
            if (slotChanged) {
                // Nouveau créneau : toutes les règles s'appliquent, comme à la création.
                validateSlot(facility, newDate, newStart, newEnd, newAttendees, booking.getId());
            } else {
                // Réservation annulée/refusée remise en vigueur par un admin :
                // le créneau a pu être pris entre-temps.
                validateSlot(facility, newDate, newStart, newEnd, newAttendees, booking.getId());
            }
        }

        booking.setDate(newDate);
        booking.setStartTime(newStart);
        booking.setEndTime(newEnd);
        booking.setAttendees(newAttendees);
        booking.setStatus(newStatus);
        if (newStatus != Status.PENDING) booking.setArbitrationRequired(false);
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

        if (booking.isArbitrationRequired() && booking.getSeriesId() != null) {
            List<Booking> requests = seriesBookings(booking, true);
            if (!isAdmin(currentUser) && requests.stream().anyMatch(this::hasStarted)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Impossible d'annuler une série dont une réservation a déjà commencé ou est passée");
            }
            Booking selected = booking;
            for (Booking occurrence : requests) {
                if (BLOCKING_STATUSES.contains(occurrence.getStatus())) {
                    occurrence.setStatus(Status.CANCELLED);
                    occurrence.setArbitrationRequired(false);
                    occurrence = bookingRepository.save(occurrence);
                    events.publishEvent(BookingNotification.of(EmailService.Type.CANCELLED, occurrence));
                    if (occurrence.getId().equals(id)) selected = occurrence;
                }
            }
            return BookingResponse.from(selected);
        }

        booking.setStatus(Status.CANCELLED);
        booking.setArbitrationRequired(false);
        booking = bookingRepository.save(booking);

        log.info("Réservation annulée : id={}, par l'utilisateur {}", id, currentUser.getId());
        events.publishEvent(BookingNotification.of(EmailService.Type.CANCELLED, booking));
        return BookingResponse.from(booking);
    }

    // ── Règles métier ────────────────────────────────────────────────────────

    /** Règles 1 à 6 (voir la Javadoc de la classe). excludeId : réservation modifiée, ou null. */
    void validateSlot(Facility facility, LocalDate date, LocalTime start, LocalTime end,
                      Integer attendees, Long excludeId) {
        validateSlot(facility, date, start, end, attendees, excludeId, true);
    }

    private void validateSlot(Facility facility, LocalDate date, LocalTime start, LocalTime end,
                              Integer attendees, Long excludeId, boolean checkConflicts) {
        ensureActive(facility);
        if (closureRepository.isClosed(facility.getId(), date)) {
            throw badRequest("Cette salle est fermée à la date demandée");
        }

        validateSearchWindow(date, start, end);
        if (attendees != null && attendees > facility.getCapacity()) {
            throw badRequest("Le nombre de participants (" + attendees
                    + ") dépasse la capacité de la salle (" + facility.getCapacity() + " places)");
        }
        if (checkConflicts) ensureNoConflict(facility, date, start, end, excludeId);
    }

    void validateSearchWindow(LocalDate date, LocalTime start, LocalTime end) {
        if (date == null) throw badRequest("La date est obligatoire");
        if (!start.isBefore(end)) {
            throw badRequest("L'heure de début doit être antérieure à l'heure de fin");
        }
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            throw badRequest("Les réservations ne sont pas autorisées le dimanche");
        }
        if (start.isBefore(OPENING_TIME) || end.isAfter(CLOSING_TIME)) {
            throw badRequest("Les réservations sont possibles uniquement entre 08:00 et 20:00");
        }
        if (start.getMinute() % 30 != 0 || end.getMinute() % 30 != 0) {
            throw badRequest("Les horaires doivent respecter des créneaux de 30 minutes");
        }
        long duration = Duration.between(start, end).toMinutes();
        if (duration < MIN_DURATION_MINUTES || duration > MAX_DURATION_MINUTES) {
            throw badRequest("La durée d'une réservation doit être comprise entre 30 minutes et 4 heures");
        }
        if (LocalDateTime.of(date, start).isBefore(now())) {
            throw badRequest("Impossible de réserver un créneau dans le passé");
        }
    }

    private User lockRequester(User user) {
        User locked = entityManager.find(User.class, user.getId(), LockModeType.PESSIMISTIC_WRITE);
        if (locked == null || !locked.isActive()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable");
        }
        return locked;
    }

    private void lockStudentForQuota(User user) {
        if (user.getRole() == User.Role.STUDENT) lockRequester(user);
    }

    private void ensureStudentQuota(User user, int requestedBookings, Long excludeId) {
        if (user.getRole() != User.Role.STUDENT) return;
        long active = bookingRepository.countActiveForUser(user.getId(), now().toLocalDate(),
                now().toLocalTime(), BLOCKING_STATUSES, excludeId);
        if (active + requestedBookings > MAX_ACTIVE_STUDENT_BOOKINGS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Un étudiant ne peut pas avoir plus de 3 réservations actives à venir");
        }
    }

    private PriorityConflicts inspectPriorityConflicts(User requester, Facility facility, LocalDate date,
                                                        LocalTime start, LocalTime end, Integer attendees,
                                                        List<Booking> conflicts) {
        List<Booking> pendingStudents = new ArrayList<>();
        List<Booking> confirmedStudents = new ArrayList<>();
        for (Booking conflict : conflicts) {
            boolean teacherOverStudent = requester.getRole() == User.Role.TEACHER
                    && conflict.getUser().getRole() == User.Role.STUDENT;
            if (teacherOverStudent && conflict.getStatus() == Status.PENDING) {
                pendingStudents.add(conflict);
            } else if (teacherOverStudent && conflict.getStatus() == Status.CONFIRMED) {
                confirmedStudents.add(conflict);
            } else {
                String alternatives = alternativesMessage(findAvailableAlternatives(
                        facility, date, start, end, attendees, null));
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "La salle est déjà réservée sur ce créneau ("
                                + conflict.getStartTime().format(TIME_FMT) + " – "
                                + conflict.getEndTime().format(TIME_FMT)
                                + "). Une demande antérieure de priorité égale ou supérieure est conservée (FIFO)."
                                + alternatives);
            }
        }
        return new PriorityConflicts(pendingStudents, confirmedStudents);
    }

    private void rejectPendingStudents(List<Booking> bookings) {
        bookings.stream().collect(java.util.stream.Collectors.toMap(Booking::getId, booking -> booking,
                        (first, second) -> first, LinkedHashMap::new))
                .values().forEach(this::rejectPendingStudent);
    }

    private void rejectPendingStudent(Booking booking) {
        String notes = "Refusée au profit d'une demande enseignante prioritaire."
                + alternativesMessage(findAvailableAlternatives(booking.getFacility(), booking.getDate(),
                booking.getStartTime(), booking.getEndTime(), booking.getAttendees(), booking.getId()));
        booking.setStatus(Status.REJECTED);
        booking.setAdminNotes(notes);
        booking.setArbitrationRequired(false);
        booking = bookingRepository.save(booking);
        events.publishEvent(BookingNotification.of(EmailService.Type.STATUS_CHANGED, booking));
    }

    private List<Facility> findAvailableAlternatives(Facility source, LocalDate date, LocalTime start,
                                                       LocalTime end, Integer attendees, Long excludeBookingId) {
        int capacity = attendees == null ? 1 : attendees;
        return facilityRepository.findAlternativeFacilities(source.getFacilityType(), capacity, source.getId())
                .stream()
                .filter(facility -> !closureRepository.isClosed(facility.getId(), date))
                .filter(facility -> bookingRepository.findConflicts(facility.getId(), date, start, end,
                        BLOCKING_STATUSES, excludeBookingId).isEmpty())
                .limit(3)
                .toList();
    }

    private static String alternativesMessage(List<Facility> alternatives) {
        if (alternatives.isEmpty()) return " Aucune salle alternative n'est actuellement disponible.";
        return " Salles alternatives disponibles : "
                + alternatives.stream().map(Facility::getName).collect(java.util.stream.Collectors.joining(", ")) + ".";
    }

    private List<Booking> conflicts(Facility facility, LocalDate date, LocalTime start, LocalTime end, Long excludeId) {
        return bookingRepository.findConflicts(facility.getId(), date, start, end, BLOCKING_STATUSES, excludeId);
    }

    private List<Booking> seriesBookings(Booking booking, boolean lock) {
        if (booking.getSeriesId() == null) return List.of(booking);
        List<Booking> series = lock
                ? bookingRepository.findAllBySeriesId(booking.getSeriesId())
                : bookingRepository.findBySeriesIdOrderByDate(booking.getSeriesId());
        if (series.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Série de réservations introuvable");
        }
        return series;
    }

    private static void ensureArbitrationPending(Booking booking) {
        if (!booking.isArbitrationRequired() || booking.getStatus() != Status.PENDING
                || booking.getUser().getRole() != User.Role.TEACHER) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette réservation n'attend pas d'arbitrage administratif");
        }
    }

    private static void requireAdmin(User user) {
        if (!isAdmin(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Seul un administrateur peut arbitrer des réservations");
        }
    }

    private Map<Long, Facility> lockFacilities(Set<Long> facilityIds) {
        Map<Long, Facility> facilities = new LinkedHashMap<>();
        for (Long facilityId : facilityIds.stream().sorted().toList()) {
            facilities.put(facilityId, lockFacility(facilityId));
        }
        return facilities;
    }

    private static boolean overlaps(MovePlan first, MovePlan second) {
        Booking a = first.booking();
        Booking b = second.booking();
        return first.facility().getId().equals(second.facility().getId())
                && a.getDate().equals(b.getDate())
                && a.getStartTime().isBefore(b.getEndTime())
                && a.getEndTime().isAfter(b.getStartTime());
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

    private static String escapeIcs(String value) {
        return value.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r\n", "\\n").replace("\n", "\\n").replace("\r", "\\n");
    }

    private record PriorityConflicts(List<Booking> pendingStudents, List<Booking> confirmedStudents) { }

    private record MovePlan(Booking booking, Facility facility) { }
}
