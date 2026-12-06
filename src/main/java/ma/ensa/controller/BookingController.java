package ma.ensa.controller;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.JsonMappingException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensa.dto.request.BookingRequest;
import ma.ensa.dto.request.UpdateBookingRequest;
import ma.ensa.dto.response.BookingResponse;
import ma.ensa.entity.User;
import ma.ensa.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Réservations (JWT obligatoire sur toutes les routes, cf. SecurityConfig).
 *
 *  GET    /api/bookings        mes réservations (toutes pour un admin) -> 200 { data, stats }
 *  GET    /api/bookings/{id}   détail (propriétaire ou admin)           -> 200 { data }
 *  POST   /api/bookings        création                                 -> 201 { data }
 *  PUT    /api/bookings/{id}   modification ; statut et note : admin    -> 200 { data }
 *  DELETE /api/bookings/{id}   annulation (statut CANCELLED)            -> 200 { data }
 *
 * Erreurs : { status, error, message, details?, timestamp }, comme le module Salles.
 */
@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> getAll(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(bookingService.getAll(user));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, BookingResponse>> getById(@PathVariable Long id,
                                                                @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(Map.of("data", bookingService.getById(id, user)));
    }

    @PostMapping
    public ResponseEntity<Map<String, BookingResponse>> create(@Valid @RequestBody BookingRequest req,
                                                               @AuthenticationPrincipal User user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("data", bookingService.create(req, user)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Map<String, BookingResponse>> update(@PathVariable Long id,
                                                               @Valid @RequestBody UpdateBookingRequest req,
                                                               @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(Map.of("data", bookingService.update(id, req, user)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, BookingResponse>> cancel(@PathVariable Long id,
                                                               @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(Map.of("data", bookingService.cancel(id, user)));
    }

    // ── Gestion des erreurs propres à ce contrôleur ──────────────────────────

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fields = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        fe -> toSnakeCase(fe.getField()),
                        fe -> fe.getDefaultMessage() == null ? "Valeur invalide" : fe.getDefaultMessage(),
                        (first, second) -> first,
                        LinkedHashMap::new));
        String message = fields.values().stream().findFirst().orElse("Données invalides");
        return error(HttpStatus.BAD_REQUEST, message, fields);
    }

    /** JSON mal formé, ou valeur au mauvais format (ex. "date": "31/12/2026"). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof InvalidFormatException ife && !ife.getPath().isEmpty()) {
            String field = ife.getPath().stream()
                    .map(JsonMappingException.Reference::getFieldName)
                    .filter(name -> name != null)
                    .collect(Collectors.joining("."));
            String hint = "date".equals(field) ? " (format attendu : AAAA-MM-JJ)" : "";
            return error(HttpStatus.BAD_REQUEST, "Valeur invalide pour le champ " + field + hint,
                    Map.of(field, "Valeur invalide" + hint));
        }
        return error(HttpStatus.BAD_REQUEST, "Corps de requête JSON invalide", null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return error(HttpStatus.BAD_REQUEST, "Paramètre " + ex.getName() + " invalide", null);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException ex) {
        return error(ex.getStatusCode(), ex.getReason(), null);
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatusCode status, String message, Object details) {
        HttpStatus resolved = HttpStatus.resolve(status.value());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("error", resolved != null ? resolved.getReasonPhrase() : "Error");
        body.put("message", message);
        if (details != null) body.put("details", details);
        body.put("timestamp", LocalDateTime.now().toString());
        return ResponseEntity.status(status).body(body);
    }

    /** "facilityId" -> "facility_id" (mêmes noms que le JSON). */
    private static String toSnakeCase(String field) {
        return field.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase();
    }
}
