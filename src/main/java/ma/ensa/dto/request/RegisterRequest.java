package ma.ensa.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Corps de POST /api/auth/register (JSON en snake_case : student_id, ...).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest {

    @NotBlank(message = "Le nom complet est obligatoire")
    @Size(min = 2, max = 100, message = "Le nom doit contenir entre 2 et 100 caractères")
    private String name;

    @NotBlank(message = "L'email est obligatoire")
    @Email(message = "Format d'email invalide")
    @Size(max = 200, message = "L'email ne doit pas dépasser 200 caractères")
    private String email;

    /** BCrypt ignore tout ce qui dépasse 72 octets : on borne donc la taille. */
    @NotBlank(message = "Le mot de passe est obligatoire")
    @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caractères")
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
             message = "Le mot de passe doit contenir au moins une lettre et un chiffre")
    private String password;

    /** Le rôle enseignant est attribué par un administrateur, jamais par inscription publique. */
    @Pattern(regexp = "^(?i)(student|admin)?$", message = "Rôle invalide")
    private String role;

    @Size(max = 50, message = "Le matricule ne doit pas dépasser 50 caractères")
    private String studentId;

    @Size(max = 100, message = "Le département ne doit pas dépasser 100 caractères")
    private String department;

    @Positive(message = "Le groupe académique doit être valide")
    private Long academicGroupId;

    /** Supprime les espaces autour de l'email avant la validation @Email. */
    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
    }
}
