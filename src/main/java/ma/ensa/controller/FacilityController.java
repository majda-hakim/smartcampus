package ma.ensa.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensa.dto.request.FacilityRequest;
import ma.ensa.dto.response.FacilityResponse;
import ma.ensa.entity.User;
import ma.ensa.service.FacilityService;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Gestion des salles.
 *
 *  GET    /api/facilities                 liste (public) ; filtres : type, search, minCapacity,
 *                                         maxCapacity, includeInactive (admin uniquement)
 *  GET    /api/facilities/{id}            détail (public)
 *  POST   /api/facilities                 création            (ADMIN) -> 201 { data }
 *  PUT    /api/facilities/{id}            modification        (ADMIN) -> 200 { data }
 *  DELETE /api/facilities/{id}            désactivation       (ADMIN) -> 200 { data }
 *  PATCH  /api/facilities/{id}/activate   réactivation        (ADMIN) -> 200 { data }
 */
@RestController
@RequestMapping("/api/facilities")
@RequiredArgsConstructor
public class FacilityController {

    // Service contenant les règles métier de gestion du catalogue des salles.
    private final FacilityService facilityService;

    /**
     * Liste les salles avec les filtres facultatifs.
     * Les salles désactivées sont incluses uniquement pour un utilisateur administrateur.
     */
    @GetMapping
    public ResponseEntity<Map<String, List<FacilityResponse>>> getAll(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Integer minCapacity,
            @RequestParam(required = false) Integer maxCapacity,
            @RequestParam(required = false) String amenity,
            @RequestParam(required = false) LocalDate date,
            @RequestParam(value = "start_time", required = false) String startTime,
            @RequestParam(value = "end_time", required = false) String endTime,
            @RequestParam(required = false) Integer attendees,
            @RequestParam(defaultValue = "false") boolean includeInactive,
            @AuthenticationPrincipal User user) {
        boolean inactive = includeInactive && isAdmin(user);
        List<FacilityResponse> facilities = date != null || startTime != null || endTime != null || attendees != null
                ? facilityService.searchAvailable(type, search, minCapacity, maxCapacity, amenity,
                date, startTime, endTime, attendees)
                : facilityService.getAll(type, search, minCapacity, maxCapacity, inactive, amenity);
        return ResponseEntity.ok(Map.of("data", facilities));
    }

    /**
     * Retourne une salle à partir de son identifiant.
     * Les administrateurs peuvent consulter les détails des salles désactivées.
     */
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, FacilityResponse>> getById(@PathVariable Long id,
                                                                 @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(Map.of("data", facilityService.getById(id, isAdmin(user))));
    }

    /**
     * Crée une nouvelle salle.
     * L'accès à cette opération est réservé aux administrateurs.
     */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, FacilityResponse>> create(@Valid @RequestBody FacilityRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("data", facilityService.create(req)));
    }

    /**
     * Met à jour les informations d'une salle existante.
     * Cette opération est réservée aux administrateurs.
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, FacilityResponse>> update(@PathVariable Long id,
                                                                @Valid @RequestBody FacilityRequest req) {
        return ResponseEntity.ok(Map.of("data", facilityService.update(id, req)));
    }

    /**
     * Désactive une salle au lieu de supprimer définitivement ses données.
     * Cette opération est réservée aux administrateurs.
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, FacilityResponse>> deactivate(@PathVariable Long id) {
        return ResponseEntity.ok(Map.of("data", facilityService.deactivate(id)));
    }

    /**
     * Réactive une salle précédemment désactivée.
     * Cette opération est réservée aux administrateurs.
     */
    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, FacilityResponse>> activate(@PathVariable Long id) {
        return ResponseEntity.ok(Map.of("data", facilityService.activate(id)));
    }

    // Vérifie si l'utilisateur connecté possède le rôle administrateur.
    private static boolean isAdmin(User user) {
        return user != null && user.getRole() == User.Role.ADMIN;
    }

    // ── Gestion des erreurs propres à ce contrôleur ──────────────────────────

    // Transforme les erreurs Bean Validation en une réponse JSON indexée par champ.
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

    // Retourne une erreur lorsque le corps JSON ne peut pas être lu ou désérialisé.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
        return error(HttpStatus.BAD_REQUEST, "Corps de requête JSON invalide", null);
    }

    // Signale qu'un paramètre ne correspond pas au type Java attendu.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return error(HttpStatus.BAD_REQUEST, "Paramètre " + ex.getName() + " invalide", null);
    }

    // Conserve le statut HTTP et le message produits par une ResponseStatusException.
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException ex) {
        return error(ex.getStatusCode(), ex.getReason(), null);
    }

    // Construit une réponse d'erreur uniforme avec horodatage et détails facultatifs.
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

    /** "amenities[0]" et "facilityType" -> "amenities[0]" et "facility_type" */
    private static String toSnakeCase(String field) {
        return field.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase();
    }
}
