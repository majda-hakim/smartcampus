package ma.ensa.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Corps de POST /api/facilities et PUT /api/facilities/{id}
 * (JSON en snake_case : facility_type, image_url, requires_approval).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FacilityRequest {

    @NotBlank(message = "Le nom de la salle est obligatoire")
    @Size(min = 2, max = 200, message = "Le nom doit contenir entre 2 et 200 caractères")
    private String name;

    @NotBlank(message = "La localisation est obligatoire")
    @Size(min = 2, max = 200, message = "La localisation doit contenir entre 2 et 200 caractères")
    private String location;

    @NotNull(message = "La capacité est obligatoire")
    @Min(value = 1, message = "La capacité doit être au moins de 1")
    @Max(value = 5000, message = "La capacité ne doit pas dépasser 5000")
    private Integer capacity;

    @Size(max = 2000, message = "La description ne doit pas dépasser 2000 caractères")
    private String description;

    @Size(max = 30, message = "30 équipements maximum")
    private List<@NotBlank(message = "Un équipement ne peut pas être vide")
                 @Size(max = 100, message = "Un équipement ne doit pas dépasser 100 caractères") String> amenities;

    /** room | lab | auditorium | study_room | sports | gym | other */
    @NotBlank(message = "Le type de salle est obligatoire")
    @Pattern(regexp = "^(room|lab|auditorium|study_room|sports|gym|other)$", message = "Type de salle invalide")
    private String facilityType;

    @Size(max = 255, message = "L'URL de l'image ne doit pas dépasser 255 caractères")
    @Pattern(regexp = "^(https?://\\S+)?$", message = "L'URL de l'image doit commencer par http:// ou https://")
    private String imageUrl;

    private boolean requiresApproval;
}
