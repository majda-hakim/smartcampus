package ma.ensa.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Réponse de connexion / inscription : le JWT et le profil de l'utilisateur.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {

    private String token;
    private String type;
    /** Durée de validité du token, en millisecondes. */
    private long expiresIn;
    private UserResponse user;

    public static AuthResponse of(String token, long expiresIn, UserResponse user) {
        return AuthResponse.builder()
                .token(token)
                .type("Bearer")
                .expiresIn(expiresIn)
                .user(user)
                .build();
    }
}
