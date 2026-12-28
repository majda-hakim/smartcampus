package ma.ensa.dto.response;

import java.util.List;

public record BookingArbitrationOptionsResponse(
        Long bookingId,
        List<ConflictOption> conflicts
) {
    public record ConflictOption(BookingResponse booking, List<FacilityOption> alternatives) { }

    public record FacilityOption(Long id, String name, String location, int capacity) { }
}
