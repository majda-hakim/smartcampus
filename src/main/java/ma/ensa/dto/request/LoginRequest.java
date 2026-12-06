package ma.ensa.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequest {

    @NotBlank(message = "L'email est obligatoire")
    @Email(message = "Format d'email invalide")
    @Size(max = 200, message = "L'email ne doit pas dépasser 200 caractères")
    private String email;

    @NotBlank(message = "Le mot de passe est obligatoire")
    @Size(max = 72, message = "Le mot de passe ne doit pas dépasser 72 caractères")
    private String password;

    /** Supprime les espaces autour de l'email avant la validation @Email. */
    public void setEmail(String email) {
        this.email = email == null ? null : email.trim();
    }
}
