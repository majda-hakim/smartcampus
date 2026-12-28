package ma.ensa.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import ma.ensa.entity.Booking;
import ma.ensa.entity.User;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Locale;
import java.util.UUID;

/**
 * Réservation renvoyée par l'API. Le statut est en minuscules
 * (confirmed, pending, cancelled, rejected), comme dans la grille de disponibilités.
 *
 * À construire dans une transaction : user et facility sont chargés à la demande.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingResponse {

    private Long id;
    private Long userId;
    private String userName;
    private String userEmail;
    private String role;
    private Long facilityId;
    private String facilityName;
    private String facilityLocation;
    private String academicDepartment;
    private String academicGroup;
    private LocalDate date;

    @JsonFormat(pattern = "HH:mm")
    private LocalTime startTime;

    @JsonFormat(pattern = "HH:mm")
    private LocalTime endTime;

    private String status;
    private String purpose;
    private Integer attendees;
    private String adminNotes;
    private UUID seriesId;
    private int priorityLevel;
    private boolean arbitrationRequired;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static BookingResponse from(Booking b) {
        return BookingResponse.builder()
                .id(b.getId())
                .userId(b.getUser().getId())
                .userName(b.getUser().getName())
                .userEmail(b.getUser().getEmail())
                .role(b.getUser().getRole().name().toLowerCase(Locale.ROOT))
                .facilityId(b.getFacility().getId())
                .facilityName(b.getFacility().getName())
                .facilityLocation(b.getFacility().getLocation())
                .academicDepartment(b.getAcademicGroup() == null ? null
                        : b.getAcademicGroup().getDepartment().getName())
                .academicGroup(b.getAcademicGroup() == null ? null : b.getAcademicGroup().getGroupCode())
                .date(b.getDate())
                .startTime(b.getStartTime())
                .endTime(b.getEndTime())
                .status(b.getStatus().name().toLowerCase(Locale.ROOT))
                .purpose(b.getPurpose())
                .attendees(b.getAttendees())
                .adminNotes(b.getAdminNotes())
                .seriesId(b.getSeriesId())
                .priorityLevel(priorityLevel(b.getUser().getRole()))
                .arbitrationRequired(b.isArbitrationRequired())
                .createdAt(b.getCreatedAt())
                .updatedAt(b.getUpdatedAt())
                .build();
    }

    private static int priorityLevel(User.Role role) {
        if (role == User.Role.TEACHER) return 2;
        if (role == User.Role.STUDENT) return 1;
        return 0;
    }
}
