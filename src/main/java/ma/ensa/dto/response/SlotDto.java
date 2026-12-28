package ma.ensa.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Créneau de 30 minutes d'une grille de disponibilités.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SlotDto {

    public static final String AVAILABLE = "available";
    public static final String PAST = "past";
    public static final String CLOSED = "closed";

    /** Heure de début, format HH:mm */
    private String start;
    /** Heure de fin, format HH:mm */
    private String end;
    /** available | confirmed | pending | past */
    private String status;
    /** Réservation occupant le créneau (null si libre). */
    private Long bookingId;
}
