package ma.ensa.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Corps de PUT /api/auth/profile. Tous les champs sont optionnels :
 * seuls les champs fournis sont modifiés.
 * Pour changer de mot de passe, fournir current_password ET new_password.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProfileRequest {

    @Size(min = 2, max = 100, message = "Le nom doit contenir entre 2 et 100 caractères")
    private String name;

    @Size(max = 50, message = "Le matricule ne doit pas dépasser 50 caractères")
    private String studentId;

    @Size(max = 100, message = "Le département ne doit pas dépasser 100 caractères")
    private String department;

    @Size(max = 72, message = "Le mot de passe ne doit pas dépasser 72 caractères")
    private String currentPassword;

    @Size(min = 8, max = 72, message = "Le nouveau mot de passe doit contenir entre 8 et 72 caractères")
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
             message = "Le nouveau mot de passe doit contenir au moins une lettre et un chiffre")
    private String newPassword;

    private Boolean emailNotificationsEnabled;
}
