package ma.ensa.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Corps de POST /api/bookings
 * (JSON en snake_case : facility_id, start_time, end_time).
 *
 * Seul le format est validé ici. Les règles métier (salle active, durée,
 * passé, capacité, chevauchement) sont vérifiées dans BookingService.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingRequest {

    @NotNull(message = "La salle est obligatoire")
    private Long facilityId;

    @NotNull(message = "La date est obligatoire")
    private LocalDate date;

    private LocalDate recurrenceEndDate;

    @NotBlank(message = "L'heure de début est obligatoire")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "L'heure de début doit être au format HH:mm")
    private String startTime;

    @NotBlank(message = "L'heure de fin est obligatoire")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "L'heure de fin doit être au format HH:mm")
    private String endTime;

    @Min(value = 1, message = "Le nombre de participants doit être au moins de 1")
    private Integer attendees;

    @Size(max = 500, message = "L'objet ne doit pas dépasser 500 caractères")
    private String purpose;
}
