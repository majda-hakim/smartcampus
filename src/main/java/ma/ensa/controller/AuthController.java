package ma.ensa.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ma.ensa.dto.request.LoginRequest;
import ma.ensa.dto.request.RegisterRequest;
import ma.ensa.dto.request.UpdateProfileRequest;
import ma.ensa.dto.request.UpdateUserRequest;
import ma.ensa.dto.response.AuthResponse;
import ma.ensa.dto.response.UserResponse;
import ma.ensa.entity.User;
import ma.ensa.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Endpoints d'authentification et de profil.
 *
 *  POST /api/auth/register   inscription         -> 201 { data: AuthResponse }
 *  POST /api/auth/login      connexion           -> 200 { data: AuthResponse }
 *  POST /api/auth/logout     déconnexion         -> 200 { message }
 *  GET  /api/auth/me         profil courant      -> 200 { data: UserResponse }
 *  PUT  /api/auth/profile    mise à jour profil  -> 200 { data: UserResponse }
 *  GET  /api/auth/users      liste (ADMIN)       -> 200 { data: UserResponse[] }
 *
 * Erreurs : { status, error, message, details?, timestamp }
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<Map<String, AuthResponse>> register(
            @Valid @RequestBody RegisterRequest req,
            @RequestHeader(value = "x-admin-secret", required = false) String adminSecret) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("data", authService.register(req, adminSecret)));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, AuthResponse>> login(@Valid @RequestBody LoginRequest req) {
        return ResponseEntity.ok(Map.of("data", authService.login(req)));
    }

    /**
     * L'API est stateless : le JWT n'est pas conservé côté serveur.
     * La déconnexion consiste pour le client à supprimer son token ;
     * cet endpoint permet de le confirmer de façon uniforme.
     */
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout() {
        return ResponseEntity.ok(Map.of("message", "Déconnexion réussie"));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, UserResponse>> getProfile(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(Map.of("data", authService.getProfile(user.getId())));
    }

    @PutMapping("/profile")
    public ResponseEntity<Map<String, UserResponse>> updateProfile(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody UpdateProfileRequest req) {
        return ResponseEntity.ok(Map.of("data", authService.updateProfile(user.getId(), req)));
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, List<UserResponse>>> getAllUsers() {
        return ResponseEntity.ok(Map.of("data", authService.getAllUsers()));
    }

    @PatchMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, UserResponse>> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(Map.of("data", authService.updateUser(id, request, actor.getId())));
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

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
        return error(HttpStatus.BAD_REQUEST, "Corps de requête JSON invalide", null);
    }

    @ExceptionHandler({BadCredentialsException.class, DisabledException.class})
    public ResponseEntity<Map<String, Object>> handleBadCredentials(RuntimeException ex) {
        return error(HttpStatus.UNAUTHORIZED, "Email ou mot de passe incorrect", null);
    }

    @ExceptionHandler(LockedException.class)
    public ResponseEntity<Map<String, Object>> handleLockedAccount(LockedException ex) {
        return error(HttpStatus.LOCKED, "Compte temporairement verrouillé après plusieurs tentatives. Réessayez dans 15 minutes.", null);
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

    /** Les champs JSON sont en snake_case (spring.jackson.property-naming-strategy). */
    private static String toSnakeCase(String field) {
        return field.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase();
    }
}
