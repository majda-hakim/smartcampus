package ma.ensa.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensa.dto.request.LoginRequest;
import ma.ensa.dto.request.RegisterRequest;
import ma.ensa.dto.request.UpdateProfileRequest;
import ma.ensa.dto.response.AuthResponse;
import ma.ensa.dto.response.UserResponse;
import ma.ensa.entity.User;
import ma.ensa.entity.User.Role;
import ma.ensa.repository.UserRepository;
import ma.ensa.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuthenticationManager authenticationManager;

    /**
     * Secret exigé (en-tête x-admin-secret) pour créer un compte ADMIN.
     * Vide = création de comptes admin via l'API désactivée.
     */
    @Value("${app.admin.secret:${ADMIN_SECRET:}}")
    private String adminSecret;

    // ── Inscription ──────────────────────────────────────────────────────────
    @Transactional
    public AuthResponse register(RegisterRequest req, String adminSecretHeader) {
        String email = normalizeEmail(req.getEmail());

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet email est déjà utilisé");
        }

        Role role = parseRole(req.getRole());
        if (role == Role.ADMIN && !isValidAdminSecret(adminSecretHeader)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Création d'un compte administrateur non autorisée");
        }

        User user = User.builder()
                .name(req.getName().trim())
                .email(email)
                .password(passwordEncoder.encode(req.getPassword()))
                .role(role)
                .studentId(trimToNull(req.getStudentId()))
                .department(trimToNull(req.getDepartment()))
                .isActive(true)
                .build();

        try {
            user = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Inscription concurrente avec le même email (contrainte UNIQUE)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet email est déjà utilisé");
        }

        log.info("Nouvel utilisateur inscrit : id={}, rôle={}", user.getId(), role);
        return buildAuthResponse(user);
    }

    // ── Connexion ────────────────────────────────────────────────────────────
    /**
     * Délègue la vérification à l'AuthenticationManager (BCrypt).
     * Lève BadCredentialsException si l'email / le mot de passe est incorrect
     * ou si le compte est désactivé (message volontairement identique).
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizeEmail(req.getEmail()), req.getPassword()));

        User user = (User) authentication.getPrincipal();
        return buildAuthResponse(user);
    }

    // ── Profil ───────────────────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        return UserResponse.from(findActiveUser(userId));
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest req) {
        User user = findActiveUser(userId);

        if (StringUtils.hasText(req.getName()))  user.setName(req.getName().trim());
        if (req.getStudentId() != null)          user.setStudentId(trimToNull(req.getStudentId()));
        if (req.getDepartment() != null)         user.setDepartment(trimToNull(req.getDepartment()));

        if (StringUtils.hasText(req.getNewPassword())) {
            if (!StringUtils.hasText(req.getCurrentPassword())
                    || !passwordEncoder.matches(req.getCurrentPassword(), user.getPassword())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mot de passe actuel incorrect");
            }
            user.setPassword(passwordEncoder.encode(req.getNewPassword()));
        }

        return UserResponse.from(userRepository.save(user));
    }

    // ── Administration ───────────────────────────────────────────────────────
    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(UserResponse::from)
                .toList();
    }

    // ── Helpers ──────────────────────────────────────────────────────────────
    private AuthResponse buildAuthResponse(User user) {
        String token = jwtTokenProvider.generateToken(user.getId(), user.getEmail(), user.getRole().name());
        return AuthResponse.of(token, jwtTokenProvider.getExpirationMs(), UserResponse.from(user));
    }

    private User findActiveUser(Long userId) {
        return userRepository.findByIdAndIsActiveTrue(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable"));
    }

    private Role parseRole(String raw) {
        if (!StringUtils.hasText(raw)) return Role.STUDENT;
        try {
            return Role.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rôle invalide : " + raw);
        }
    }

    /** Comparaison en temps constant pour ne pas divulguer le secret par timing. */
    private boolean isValidAdminSecret(String provided) {
        if (!StringUtils.hasText(adminSecret) || provided == null) return false;
        return MessageDigest.isEqual(
                adminSecret.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }

    private static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
