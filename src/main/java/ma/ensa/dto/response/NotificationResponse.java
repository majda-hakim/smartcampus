package ma.ensa.dto.response;

import lombok.Builder;
import lombok.Data;
import ma.ensa.entity.UserNotification;

import java.time.LocalDateTime;

@Data
@Builder
public class NotificationResponse {
    private Long id;
    private Long bookingId;
    private String title;
    private String message;
    private LocalDateTime createdAt;
    private LocalDateTime readAt;

    public static NotificationResponse from(UserNotification notification) {
        return NotificationResponse.builder()
                .id(notification.getId())
                .bookingId(notification.getBookingId())
                .title(notification.getTitle())
                .message(notification.getMessage())
                .createdAt(notification.getCreatedAt())
                .readAt(notification.getReadAt())
                .build();
    }
}
