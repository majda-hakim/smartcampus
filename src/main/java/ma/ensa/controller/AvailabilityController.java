package ma.ensa.controller;

import lombok.RequiredArgsConstructor;
import ma.ensa.service.AvailabilityService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Disponibilités des salles (public, lecture seule).
 *
 *  GET /api/availability?facility_id=1&date=2026-12-07[&start_time=08:00&end_time=22:00]
 *  GET /api/availability/week?facility_id=1&start_date=2026-12-07
 */
@RestController
@RequestMapping("/api/availability")
@RequiredArgsConstructor
public class AvailabilityController {

    private final AvailabilityService availabilityService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> getSlots(
            @RequestParam("facility_id") Long facilityId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(value = "start_time", required = false) String startTime,
            @RequestParam(value = "end_time", required = false) String endTime) {
        return ResponseEntity.ok(Map.of("data", availabilityService.getSlots(facilityId, date, startTime, endTime)));
    }

    @GetMapping("/week")
    public ResponseEntity<Map<String, Object>> getWeekly(
            @RequestParam("facility_id") Long facilityId,
            @RequestParam("start_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate) {
        return ResponseEntity.ok(Map.of("data", availabilityService.getWeekly(facilityId, startDate)));
    }

    // ── Gestion des erreurs propres à ce contrôleur ──────────────────────────

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissing(MissingServletRequestParameterException ex) {
        return error(HttpStatus.BAD_REQUEST, "Paramètre obligatoire manquant : " + ex.getParameterName());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return error(HttpStatus.BAD_REQUEST, "Paramètre " + ex.getName() + " invalide");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException ex) {
        return error(ex.getStatusCode(), ex.getReason());
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatusCode status, String message) {
        HttpStatus resolved = HttpStatus.resolve(status.value());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("error", resolved != null ? resolved.getReasonPhrase() : "Error");
        body.put("message", message);
        body.put("timestamp", LocalDateTime.now().toString());
        return ResponseEntity.status(status).body(body);
    }
}
