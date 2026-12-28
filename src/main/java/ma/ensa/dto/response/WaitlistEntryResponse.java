package ma.ensa.dto.response;

import lombok.Builder;
import lombok.Value;
import ma.ensa.entity.WaitlistEntry;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Locale;

@Value
@Builder
public class WaitlistEntryResponse {
    Long id;
    Long facilityId;
    String facilityName;
    LocalDate date;
    LocalTime startTime;
    LocalTime endTime;
    String status;
    Instant offerExpiresAt;
    LocalDateTime createdAt;
    int priorityLevel;

    public static WaitlistEntryResponse from(WaitlistEntry entry) {
        int priority = switch (entry.getUser().getRole()) {
            case TEACHER -> 2;
            case STUDENT -> 1;
            case ADMIN -> 0;
        };
        return WaitlistEntryResponse.builder()
                .id(entry.getId())
                .facilityId(entry.getFacility().getId())
                .facilityName(entry.getFacility().getName())
                .date(entry.getDate())
                .startTime(entry.getStartTime())
                .endTime(entry.getEndTime())
                .status(entry.getStatus().name().toLowerCase(Locale.ROOT))
                .offerExpiresAt(entry.getOfferExpiresAt())
                .createdAt(entry.getCreatedAt())
                .priorityLevel(priority)
                .build();
    }
}
