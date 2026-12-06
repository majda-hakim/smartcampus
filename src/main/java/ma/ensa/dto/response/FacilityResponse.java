package ma.ensa.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import ma.ensa.entity.Facility;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FacilityResponse {

    private Long id;
    private String name;
    private String location;
    private int capacity;
    private String description;
    private List<String> amenities;
    private String facilityType;
    private String imageUrl;
    private boolean requiresApproval;

    /** Champ nommé "active" pour que Jackson n'expose que "is_active". */
    @JsonProperty("is_active")
    private boolean active;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static FacilityResponse from(Facility f) {
        return FacilityResponse.builder()
                .id(f.getId())
                .name(f.getName())
                .location(f.getLocation())
                .capacity(f.getCapacity())
                .description(f.getDescription())
                .amenities(f.getAmenities() != null ? new ArrayList<>(f.getAmenities()) : new ArrayList<>())
                .facilityType(f.getFacilityType())
                .imageUrl(f.getImageUrl())
                .requiresApproval(f.isRequiresApproval())
                .active(f.isActive())
                .createdAt(f.getCreatedAt())
                .updatedAt(f.getUpdatedAt())
                .build();
    }
}
