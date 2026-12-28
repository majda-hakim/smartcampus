package ma.ensa.dto.response;

import java.util.List;

public record BookingArbitrationResult(
        BookingResponse teacherBooking,
        List<BookingResponse> movedBookings,
        List<BookingResponse> series
) { }
