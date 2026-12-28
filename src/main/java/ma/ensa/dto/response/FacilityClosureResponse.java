package ma.ensa.dto.response;

import lombok.Builder;
import lombok.Data;
import ma.ensa.entity.FacilityClosure;

import java.time.LocalDate;

@Data
@Builder
public class FacilityClosureResponse {
    private Long id;
    private Long facilityId;
    private String facilityName;
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;

    public static FacilityClosureResponse from(FacilityClosure closure) {
        return FacilityClosureResponse.builder()
                .id(closure.getId())
                .facilityId(closure.getFacility() == null ? null : closure.getFacility().getId())
                .facilityName(closure.getFacility() == null ? "Campus entier" : closure.getFacility().getName())
                .startDate(closure.getStartDate())
                .endDate(closure.getEndDate())
                .reason(closure.getReason())
                .build();
    }
}
