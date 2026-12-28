package ma.ensa.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class BookingArbitrationRequest {

    @NotBlank
    @Size(min = 10, max = 500)
    private String justification;

    @NotEmpty
    @Valid
    private List<Displacement> displacements;

    @Data
    public static class Displacement {
        @NotNull
        private Long studentBookingId;

        @NotNull
        private Long alternativeFacilityId;
    }
}
