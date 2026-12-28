package ma.ensa.service;

import lombok.RequiredArgsConstructor;
import ma.ensa.dto.response.NotificationResponse;
import ma.ensa.entity.Booking;
import ma.ensa.entity.User;
import ma.ensa.entity.UserNotification;
import ma.ensa.repository.UserNotificationRepository;
import ma.ensa.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final UserNotificationRepository notificationRepository;
    private final UserRepository userRepository;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingEvent(EmailService.BookingNotification event) {
        User owner = userRepository.findById(event.userId()).orElse(null);
        if (owner != null) {
            notificationRepository.save(notification(owner, event, ownerMessage(event)));
        }
        if (event.type() == EmailService.Type.CREATED && event.status() == Booking.Status.PENDING) {
            userRepository.findByRoleAndIsActiveTrue(User.Role.ADMIN).stream()
                    .filter(admin -> !admin.getId().equals(event.userId()))
                    .forEach(admin -> notificationRepository.save(notification(admin, event,
                            event.arbitrationRequired()
                                    ? "Une demande enseignante prioritaire nécessite votre arbitrage : " + event.facilityName() + "."
                                    : "Une réservation attend votre validation : " + event.facilityName() + ".")));
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list(Long userId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("data", notificationRepository.findTop50ByUser_IdOrderByCreatedAtDesc(userId)
                .stream().map(NotificationResponse::from).toList());
        result.put("unread_count", notificationRepository.countByUser_IdAndReadAtIsNull(userId));
        return result;
    }

    @Transactional
    public void markRead(Long notificationId, Long userId) {
        UserNotification notification = notificationRepository.findByIdAndUser_Id(notificationId, userId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Notification introuvable"));
        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now());
            notificationRepository.save(notification);
        }
    }

    private static UserNotification notification(User user, EmailService.BookingNotification event, String message) {
        return UserNotification.builder()
                .user(user)
                .bookingId(event.bookingId())
                .title(title(event))
                .message(message)
                .build();
    }

    private static String title(EmailService.BookingNotification event) {
        return switch (event.type()) {
            case CREATED -> event.status() == Booking.Status.PENDING
                    ? "Demande envoyée" : "Réservation confirmée";
            case STATUS_CHANGED -> "Mise à jour de réservation";
            case CANCELLED -> "Réservation annulée";
            case MOVED -> "Réservation déplacée";
        };
    }

    private static String ownerMessage(EmailService.BookingNotification event) {
        return switch (event.type()) {
            case CREATED -> event.arbitrationRequired()
                    ? "Votre demande prioritaire pour " + event.facilityName()
                    + " attend l'arbitrage d'un administrateur."
                    : event.status() == Booking.Status.PENDING
                    ? "Votre demande pour " + event.facilityName() + " est en attente de validation."
                    : "Votre réservation pour " + event.facilityName() + " est confirmée.";
            case STATUS_CHANGED -> "Le statut de votre réservation pour " + event.facilityName() + " a changé."
                    + notes(event.adminNotes());
            case CANCELLED -> "Votre réservation pour " + event.facilityName() + " a été annulée.";
            case MOVED -> "Votre réservation a été déplacée vers " + event.facilityName() + "."
                    + notes(event.adminNotes());
        };
    }

    private static String notes(String notes) {
        return notes == null || notes.isBlank() ? "" : " Motif : " + notes;
    }
}
