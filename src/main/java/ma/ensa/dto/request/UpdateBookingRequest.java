package ma.ensa.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Corps de PUT /api/bookings/{id} : tous les champs sont facultatifs,
 * seuls ceux qui sont fournis sont modifiés.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateBookingRequest {

    private LocalDate date;

    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "L'heure de début doit être au format HH:mm")
    private String startTime;

    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "L'heure de fin doit être au format HH:mm")
    private String endTime;

    @Min(value = 1, message = "Le nombre de participants doit être au moins de 1")
    private Integer attendees;

    @Size(max = 500, message = "L'objet ne doit pas dépasser 500 caractères")
    private String purpose;

    /** Réservé aux admins : confirmed | pending | cancelled | rejected */
    private String status;

    /** Réservé aux admins : note visible par l'utilisateur */
    @Size(max = 2000, message = "La note ne doit pas dépasser 2000 caractères")
    private String adminNotes;
}
