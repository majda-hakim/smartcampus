package ma.ensa.service;

import lombok.RequiredArgsConstructor;
import ma.ensa.entity.Booking;
import ma.ensa.entity.Facility;
import ma.ensa.entity.FacilityClosure;
import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.FacilityClosureRepository;
import ma.ensa.repository.FacilityRepository;
import ma.ensa.repository.UserRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private static final LocalTime OPENING_TIME = LocalTime.of(8, 0);
    private static final LocalTime CLOSING_TIME = LocalTime.of(20, 0);
    private static final List<Booking.Status> OCCUPYING_STATUSES = List.of(Booking.Status.CONFIRMED);

    private final BookingRepository bookingRepository;
    private final FacilityRepository facilityRepository;
    private final FacilityClosureRepository closureRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public Map<String, Object> summary(LocalDate from, LocalDate to) {
        return summary(from, to, null, null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(LocalDate from, LocalDate to, Long facilityId, String building) {
        validateRange(from, to);
        Predicate<Facility> facilityFilter = facilityFilter(facilityId, building);
        List<Booking> bookings = filteredBookings(from, to, facilityId, building);
        List<Facility> facilities = facilityRepository.findAll().stream()
                .filter(Facility::isActive).filter(facilityFilter).toList();
        Map<String, Long> byStatus = bookings.stream().collect(Collectors.groupingBy(
                b -> b.getStatus().name().toLowerCase(Locale.ROOT), LinkedHashMap::new, Collectors.counting()));
        Map<String, Long> byRole = bookings.stream().collect(Collectors.groupingBy(
                b -> b.getUser().getRole().name().toLowerCase(Locale.ROOT), LinkedHashMap::new, Collectors.counting()));
        Map<String, Long> monthlyTrend = bookings.stream().collect(Collectors.groupingBy(
                b -> YearMonth.from(b.getDate()).toString(), LinkedHashMap::new, Collectors.counting()));

        List<FacilityClosure> closures = closureRepository.findAllOverlapping(from, to);
        List<Map<String, Object>> byFacility = facilities.stream()
                .map(facility -> facilityMetrics(facility, bookings, closures, from, to))
                .sorted(Comparator.comparingLong(item -> -((Number) item.get("bookings")).longValue()))
                .toList();

        Map<String, Long> peakHours = new LinkedHashMap<>();
        for (int hour = 8; hour < 20; hour++) peakHours.put("%02d:00".formatted(hour), 0L);
        bookings.stream().filter(b -> OCCUPYING_STATUSES.contains(b.getStatus())).forEach(booking -> {
            for (int hour = 8; hour < 20; hour++) {
                LocalTime hourStart = LocalTime.of(hour, 0);
                LocalTime hourEnd = hourStart.plusHours(1);
                long overlap = Math.max(0, java.time.Duration.between(
                        booking.getStartTime().isAfter(hourStart) ? booking.getStartTime() : hourStart,
                        booking.getEndTime().isBefore(hourEnd) ? booking.getEndTime() : hourEnd).toMinutes());
                if (overlap > 0) {
                    String label = "%02d:00".formatted(hour);
                    peakHours.put(label, peakHours.get(label) + overlap);
                }
            }
        });

        long total = bookings.size();
        long cancelledOrRejected = bookings.stream().filter(b -> b.getStatus() == Booking.Status.CANCELLED
                || b.getStatus() == Booking.Status.REJECTED).count();
        long occupiedMinutes = byFacility.stream().mapToLong(item -> ((Number) item.get("occupied_minutes")).longValue()).sum();
        long availableMinutes = byFacility.stream().mapToLong(item -> ((Number) item.get("available_minutes")).longValue()).sum();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", from);
        result.put("to", to);
        result.put("filters", Map.of("facility_id", facilityId == null ? "" : facilityId,
                "building", building == null ? "" : building));
        result.put("total_bookings", total);
        result.put("confirmed_bookings", bookings.stream().filter(b -> b.getStatus() == Booking.Status.CONFIRMED).count());
        result.put("pending_bookings", bookings.stream().filter(b -> b.getStatus() == Booking.Status.PENDING).count());
        result.put("cancellation_rate", percentage(cancelledOrRejected, total));
        result.put("occupancy_rate", percentage(occupiedMinutes, availableMinutes));
        result.put("active_facilities", facilities.size());
        result.put("active_users", userRepository.countByIsActiveTrue());
        result.put("upcoming_pending", bookings.stream().filter(b -> b.getStatus() == Booking.Status.PENDING)
                .filter(b -> !b.getDate().isBefore(LocalDate.now())).count());
        result.put("by_status", byStatus);
        result.put("by_role", byRole);
        result.put("by_facility", byFacility);
        result.put("monthly_trend", monthlyTrend);
        result.put("peak_hours", peakHours.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(entry -> Map.of("hour", entry.getKey(), "occupied_minutes", entry.getValue()))
                .toList());
        result.put("most_used_facility", byFacility.stream().filter(item -> ((Number) item.get("bookings")).longValue() > 0)
                .findFirst().map(item -> item.get("facility")).orElse(null));
        result.put("least_used_facility", byFacility.stream()
                .filter(item -> ((Number) item.get("bookings")).longValue() > 0)
                .min(Comparator.comparingLong(item -> ((Number) item.get("bookings")).longValue()))
                .map(item -> item.get("facility")).orElse(null));
        return result;
    }

    @Transactional(readOnly = true)
    public String csv(LocalDate from, LocalDate to) {
        return csv(from, to, null, null);
    }

    @Transactional(readOnly = true)
    public String csv(LocalDate from, LocalDate to, Long facilityId, String building) {
        validateRange(from, to);
        StringBuilder csv = new StringBuilder(
                "date,facility,building,user_email,start_time,end_time,status,attendees,purpose\r\n");
        filteredBookings(from, to, facilityId, building).stream()
                .sorted(Comparator.comparing(Booking::getDate).thenComparing(Booking::getStartTime))
                .forEach(b -> csv.append(b.getDate()).append(',')
                        .append(cell(b.getFacility().getName())).append(',')
                        .append(cell(b.getFacility().getLocation())).append(',')
                        .append(cell(b.getUser().getEmail())).append(',')
                        .append(b.getStartTime()).append(',')
                        .append(b.getEndTime()).append(',')
                        .append(b.getStatus().name().toLowerCase(Locale.ROOT)).append(',')
                        .append(b.getAttendees() == null ? "" : b.getAttendees()).append(',')
                        .append(cell(b.getPurpose())).append("\r\n"));
        return csv.toString();
    }

    @Transactional(readOnly = true)
    public byte[] pdf(LocalDate from, LocalDate to, Long facilityId, String building) {
        Map<String, Object> data = summary(from, to, facilityId, building);
        List<Booking> bookings = filteredBookings(from, to, facilityId, building).stream()
                .sorted(Comparator.comparing(Booking::getDate).thenComparing(Booking::getStartTime)).toList();
        List<String> lines = new ArrayList<>();
        lines.add("SmartCampus - Rapport d'occupation");
        lines.add("Periode : " + from + " au " + to);
        lines.add("Filtres : salle=" + (facilityId == null ? "toutes" : facilityId)
                + ", batiment=" + (building == null || building.isBlank() ? "tous" : building));
        lines.add("Reservations : " + data.get("total_bookings")
                + " | Confirmees : " + data.get("confirmed_bookings")
                + " | En attente : " + data.get("pending_bookings"));
        lines.add("Occupation : " + data.get("occupancy_rate") + "% | Annulation/refus : "
                + data.get("cancellation_rate") + "%");
        lines.add("");
        lines.add("Occupation par salle");
        lines.add("Salle | Batiment | Reservations | Taux d'occupation");
        for (Map<String, Object> facility : castFacilityRows(data.get("by_facility"))) {
            lines.add("%s | %s | %s | %s%%".formatted(facility.get("facility"), facility.get("location"),
                    facility.get("bookings"), facility.get("occupancy_rate")));
        }
        lines.add("");
        lines.add("Reservations de la periode");
        for (Booking booking : bookings) {
            lines.add("%s | %s-%s | %s | %s | %s".formatted(booking.getDate(), booking.getStartTime(),
                    booking.getEndTime(), booking.getFacility().getName(), booking.getStatus(),
                    booking.getPurpose() == null ? "" : booking.getPurpose()));
        }

        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            int index = 0;
            while (index < lines.size()) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    float y = 750;
                    content.beginText();
                    content.setFont(font, 10);
                    content.newLineAtOffset(40, y);
                    while (index < lines.size() && y >= 50) {
                        content.showText(pdfSafe(lines.get(index++), 105));
                        y -= 14;
                        if (index < lines.size() && y >= 50) content.newLineAtOffset(0, -14);
                    }
                    content.endText();
                }
            }
            document.save(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible de générer le rapport PDF", ex);
        }
    }

    private List<Booking> filteredBookings(LocalDate from, LocalDate to, Long facilityId, String building) {
        String query = building == null ? "" : building.trim().toLowerCase(Locale.ROOT);
        return bookingRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(b -> !b.getDate().isBefore(from) && !b.getDate().isAfter(to))
                .filter(b -> facilityId == null || b.getFacility().getId().equals(facilityId))
                .filter(b -> query.isEmpty() || b.getFacility().getLocation().toLowerCase(Locale.ROOT).contains(query))
                .toList();
    }

    private static Predicate<Facility> facilityFilter(Long facilityId, String building) {
        String query = building == null ? "" : building.trim().toLowerCase(Locale.ROOT);
        return facility -> (facilityId == null || facility.getId().equals(facilityId))
                && (query.isEmpty() || facility.getLocation().toLowerCase(Locale.ROOT).contains(query));
    }

    private static Map<String, Object> facilityMetrics(Facility facility, List<Booking> bookings,
                                                        List<FacilityClosure> closures,
                                                        LocalDate from, LocalDate to) {
        List<Booking> roomBookings = bookings.stream()
                .filter(b -> b.getFacility().getId().equals(facility.getId())).toList();
        long bookedMinutes = roomBookings.stream().filter(b -> OCCUPYING_STATUSES.contains(b.getStatus()))
                .mapToLong(booking -> Math.max(0, java.time.Duration.between(
                        booking.getStartTime().isAfter(OPENING_TIME) ? booking.getStartTime() : OPENING_TIME,
                        booking.getEndTime().isBefore(CLOSING_TIME) ? booking.getEndTime() : CLOSING_TIME).toMinutes()))
                .sum();
        long availableMinutes = 0;
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            if (date.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) continue;
            LocalDate currentDate = date;
            boolean closed = closures.stream().anyMatch(closure ->
                    (closure.getFacility() == null || closure.getFacility().getId().equals(facility.getId()))
                            && !currentDate.isBefore(closure.getStartDate())
                            && !currentDate.isAfter(closure.getEndDate()));
            if (!closed) availableMinutes += java.time.Duration.between(OPENING_TIME, CLOSING_TIME).toMinutes();
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("facility", facility.getName());
        row.put("location", facility.getLocation());
        row.put("facility_type", facility.getFacilityType());
        row.put("bookings", roomBookings.size());
        row.put("occupied_minutes", bookedMinutes);
        row.put("available_minutes", availableMinutes);
        row.put("occupancy_rate", percentage(bookedMinutes, availableMinutes));
        return row;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> castFacilityRows(Object value) {
        return (List<Map<String, Object>>) value;
    }

    private static double percentage(long numerator, long denominator) {
        if (denominator == 0) return 0;
        return Math.round(numerator * 1000.0 / denominator) / 10.0;
    }

    private static String cell(String value) {
        if (value == null) return "";
        String safe = value.stripLeading();
        if (!safe.isEmpty() && "=+-@".indexOf(safe.charAt(0)) >= 0) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static String pdfSafe(String value, int maxLength) {
        Charset windows1252 = Charset.forName("windows-1252");
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < value.length() && safe.length() < maxLength; i++) {
            String character = value.substring(i, i + 1);
            safe.append(windows1252.newEncoder().canEncode(character) ? character : "?");
        }
        return safe.toString();
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from) || to.isAfter(from.plusYears(2))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La période doit être valide et ne pas dépasser deux ans");
        }
    }
}
