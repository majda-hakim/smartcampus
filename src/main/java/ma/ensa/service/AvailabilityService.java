package ma.ensa.service;

import lombok.RequiredArgsConstructor;
import ma.ensa.dto.response.SlotDto;
import ma.ensa.entity.Booking;
import ma.ensa.repository.FacilityRepository;
import ma.ensa.repository.FacilityRepository.BookedSlot;
import ma.ensa.repository.FacilityClosureRepository;
import ma.ensa.entity.FacilityClosure;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.DayOfWeek;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Calcul des disponibilités d'une salle par créneaux de 30 minutes.
 * Un créneau est occupé dès qu'une réservation confirmée ou en attente le chevauche.
 * Les créneaux libres déjà écoulés sont marqués "past".
 */
@Service
@RequiredArgsConstructor
public class AvailabilityService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final int SLOT_MINUTES = 30;
    private static final LocalTime DEFAULT_START = LocalTime.of(8, 0);
    private static final LocalTime DEFAULT_END = LocalTime.of(20, 0);
    private static final List<Booking.Status> BLOCKING_STATUSES =
            List.of(Booking.Status.CONFIRMED, Booking.Status.PENDING);

    private final FacilityRepository facilityRepository;
    private final FacilityClosureRepository closureRepository;

    /** Fuseau du campus, pour savoir quels créneaux sont déjà passés. */
    @Value("${app.timezone:Africa/Casablanca}")
    private String timezone;

    // ── Grille journalière ───────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public Map<String, Object> getSlots(Long facilityId, LocalDate date, String startStr, String endStr) {
        ensureActiveFacility(facilityId);

        LocalTime rangeStart = parseTime(startStr, DEFAULT_START, "start_time");
        LocalTime rangeEnd = parseTime(endStr, DEFAULT_END, "end_time");
        if (!rangeStart.isBefore(rangeEnd)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "L'heure de début doit être antérieure à l'heure de fin");
        }
        if (rangeStart.isBefore(DEFAULT_START) || rangeEnd.isAfter(DEFAULT_END)
                || rangeStart.getMinute() % SLOT_MINUTES != 0 || rangeEnd.getMinute() % SLOT_MINUTES != 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La disponibilité doit respecter les créneaux de 30 minutes entre 08:00 et 20:00");
        }

        List<BookedSlot> bookings = facilityRepository.findBookedSlots(
                facilityId, date, date, BLOCKING_STATUSES);
        List<FacilityClosure> closures = closureRepository.findOverlapping(facilityId, date, date);
        List<SlotDto> slots = buildDay(date, rangeStart, rangeEnd, bookings,
                !closures.isEmpty() || date.getDayOfWeek() == DayOfWeek.SUNDAY);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("facility_id", facilityId);
        result.put("date", date.toString());
        result.put("slots", slots);
        result.put("summary", summarize(slots));
        return result;
    }

    // ── Synthèse hebdomadaire ────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public Map<String, Object> getWeekly(Long facilityId, LocalDate startDate) {
        ensureActiveFacility(facilityId);

        LocalDate endDate = startDate.plusDays(6);
        Map<LocalDate, List<BookedSlot>> byDay = facilityRepository
                .findBookedSlots(facilityId, startDate, endDate, BLOCKING_STATUSES)
                .stream()
                .collect(Collectors.groupingBy(BookedSlot::getDate));
        List<FacilityClosure> closures = closureRepository.findOverlapping(facilityId, startDate, endDate);

        List<Map<String, Object>> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate day = startDate.plusDays(i);
            boolean closed = day.getDayOfWeek() == DayOfWeek.SUNDAY || closures.stream().anyMatch(c ->
                    !day.isBefore(c.getStartDate()) && !day.isAfter(c.getEndDate()));
            List<SlotDto> slots = buildDay(day, DEFAULT_START, DEFAULT_END,
                    byDay.getOrDefault(day, List.of()), closed);

            Map<String, Object> dayData = new LinkedHashMap<>();
            dayData.put("date", day.toString());
            dayData.put("day_of_week", day.getDayOfWeek().name());
            dayData.put("day_label", day.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.FRENCH));
            dayData.putAll(summarize(slots));
            days.add(dayData);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("facility_id", facilityId);
        result.put("start_date", startDate.toString());
        result.put("end_date", endDate.toString());
        result.put("days", days);
        return result;
    }

    // ── Helpers ──────────────────────────────────────────────────────────────
    private List<SlotDto> buildDay(LocalDate date, LocalTime start, LocalTime end,
                                   List<BookedSlot> bookings, boolean closed) {
        LocalDateTime now = LocalDateTime.now(ZoneId.of(timezone));
        List<SlotDto> slots = new ArrayList<>();

        LocalTime cursor = start;
        // Le test "cursor < next" évite une boucle infinie si la grille franchit minuit.
        while (true) {
            LocalTime next = cursor.plusMinutes(SLOT_MINUTES);
            if (next.isAfter(end) || !cursor.isBefore(next)) break;

            SlotDto slot = SlotDto.builder()
                    .start(cursor.format(TIME_FMT))
                    .end(next.format(TIME_FMT))
                    .status(closed ? SlotDto.CLOSED : SlotDto.AVAILABLE)
                    .build();

            for (BookedSlot b : closed ? List.<BookedSlot>of() : bookings) {
                // Chevauchement d'intervalles : début créneau < fin résa ET fin créneau > début résa
                if (cursor.isBefore(b.getEndTime()) && next.isAfter(b.getStartTime())) {
                    slot.setStatus(b.getStatus().name().toLowerCase(Locale.ROOT));
                    slot.setBookingId(b.getId());
                    break;
                }
            }

            if (SlotDto.AVAILABLE.equals(slot.getStatus()) && !LocalDateTime.of(date, next).isAfter(now)) {
                slot.setStatus(SlotDto.PAST);
            }

            slots.add(slot);
            cursor = next;
        }
        return slots;
    }

    private static Map<String, Object> summarize(List<SlotDto> slots) {
        long available = slots.stream().filter(s -> SlotDto.AVAILABLE.equals(s.getStatus())).count();
        long confirmed = slots.stream().filter(s -> "confirmed".equals(s.getStatus())).count();
        long pending = slots.stream().filter(s -> "pending".equals(s.getStatus())).count();
        long past = slots.stream().filter(s -> SlotDto.PAST.equals(s.getStatus())).count();
        long closed = slots.stream().filter(s -> SlotDto.CLOSED.equals(s.getStatus())).count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", (long) slots.size());
        summary.put("available", available);
        summary.put("booked", confirmed + pending);
        summary.put("confirmed", confirmed);
        summary.put("pending", pending);
        summary.put("past", past);
        summary.put("closed", closed);
        return summary;
    }

    private void ensureActiveFacility(Long facilityId) {
        facilityRepository.findByIdAndIsActiveTrue(facilityId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Salle introuvable : " + facilityId));
    }

    private static LocalTime parseTime(String value, LocalTime fallback, String param) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return LocalTime.parse(value.trim(), TIME_FMT);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Paramètre " + param + " invalide (format attendu HH:mm)");
        }
    }
}
