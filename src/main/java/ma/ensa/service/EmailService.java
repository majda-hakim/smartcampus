package ma.ensa.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import ma.ensa.entity.Booking;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Notifications par e-mail des réservations.
 *
 *  - BookingService publie une {@link BookingNotification} (copie des données,
 *    sans entité JPA) ; l'e-mail part seulement APRÈS le commit de la transaction,
 *    dans un autre thread (@Async) : une réservation refusée n'envoie rien, et
 *    l'envoi ne ralentit pas la réponse de l'API.
 *  - Désactivé par défaut (app.mail.enabled=false) : l'application démarre et
 *    fonctionne sans serveur SMTP. Une erreur d'envoi est journalisée, jamais propagée.
 */
@Service
@Slf4j
public class EmailService {

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    /** Le bean JavaMailSender n'existe que si spring.mail.host est configuré. */
    private final ObjectProvider<JavaMailSender> mailSender;

    @Value("${app.mail.enabled:false}")
    private boolean enabled;

    @Value("${app.mail.from:no-reply@smartcampus.local}")
    private String fromAddress;

    public EmailService(ObjectProvider<JavaMailSender> mailSender) {
        this.mailSender = mailSender;
    }

    // ── Événement publié par BookingService ──────────────────────────────────

    public enum Type { CREATED, STATUS_CHANGED, CANCELLED, MOVED }

    /** Données nécessaires à l'e-mail, copiées pendant la transaction. */
    public record BookingNotification(Type type, Long bookingId, Long userId, String userName, String userEmail,
                                      String facilityName, String facilityLocation, LocalDate date,
                                      LocalTime startTime, LocalTime endTime, Booking.Status status,
                                      String adminNotes, boolean emailNotificationsEnabled,
                                      boolean arbitrationRequired) {

        public BookingNotification(Type type, Long bookingId, Long userId, String userName, String userEmail,
                                   String facilityName, String facilityLocation, LocalDate date,
                                   LocalTime startTime, LocalTime endTime, Booking.Status status,
                                   String adminNotes, boolean emailNotificationsEnabled) {
            this(type, bookingId, userId, userName, userEmail, facilityName, facilityLocation, date,
                    startTime, endTime, status, adminNotes, emailNotificationsEnabled, false);
        }

        public static BookingNotification of(Type type, Booking b) {
            return new BookingNotification(type, b.getId(), b.getUser().getId(), b.getUser().getName(), b.getUser().getEmail(),
                    b.getFacility().getName(), b.getFacility().getLocation(), b.getDate(),
                    b.getStartTime(), b.getEndTime(), b.getStatus(), b.getAdminNotes(),
                    b.getUser().isEmailNotificationsEnabled(), b.isArbitrationRequired());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingEvent(BookingNotification n) {
        if (!enabled || !n.emailNotificationsEnabled()) {
            log.debug("E-mail désactivé (app.mail.enabled=false) : réservation #{} {}", n.bookingId(), n.type());
            return;
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            log.warn("app.mail.enabled=true mais spring.mail.host n'est pas configuré : e-mail non envoyé");
            return;
        }
        send(sender, n.userEmail(), subject(n), buildHtml(n));
    }

    // ── Contenu ──────────────────────────────────────────────────────────────

    static String subject(BookingNotification n) {
        String what = switch (n.type()) {
            case CREATED -> n.status() == Booking.Status.CONFIRMED
                    ? "confirmée" : "enregistrée (en attente de validation)";
            case STATUS_CHANGED -> "mise à jour : " + statusLabel(n.status()).toLowerCase(Locale.FRENCH);
            case CANCELLED -> "annulée";
            case MOVED -> "déplacée";
        };
        return "Réservation n°%d %s | %s".formatted(n.bookingId(), what, n.facilityName());
    }

    static String buildHtml(BookingNotification n) {
        String intro = switch (n.type()) {
            case CREATED -> n.arbitrationRequired()
                    ? "Votre demande prioritaire attend l'arbitrage d'un administrateur."
                    : n.status() == Booking.Status.CONFIRMED
                    ? "Votre réservation est confirmée."
                    : "Votre demande de réservation a bien été enregistrée. Elle sera examinée par un administrateur.";
            case STATUS_CHANGED -> "Le statut de votre réservation a été modifié.";
            case CANCELLED -> "Votre réservation a été annulée.";
            case MOVED -> "Votre réservation confirmée a été déplacée par un administrateur.";
        };

        String notesHtml = StringUtils.hasText(n.adminNotes())
                ? "<p><strong>Note de l'administrateur :</strong> " + esc(n.adminNotes()) + "</p>" : "";

        return """
            <!DOCTYPE html>
            <html lang="fr">
            <head><meta charset="UTF-8"></head>
            <body style="font-family:sans-serif;background:#f4f7fc;margin:0;padding:24px">
              <div style="max-width:560px;margin:auto;background:#fff;border-radius:10px;
                          padding:32px;box-shadow:0 2px 8px rgba(0,0,0,.08)">
                <h2 style="margin-top:0;color:#0b1f4b">SmartCampus</h2>
                <p>Bonjour %s,</p>
                <p>%s</p>
                <div style="background:#f8fafc;border-radius:8px;padding:16px;margin:16px 0">
                  <p style="margin:0 0 8px"><strong>Salle :</strong> %s – %s</p>
                  <p style="margin:0 0 8px"><strong>Date :</strong> %s</p>
                  <p style="margin:0 0 8px"><strong>Horaire :</strong> %s – %s</p>
                  <p style="margin:0"><strong>Statut :</strong>
                    <span style="background:%s;color:#fff;padding:2px 10px;border-radius:12px;font-size:12px">%s</span>
                  </p>
                </div>
                %s
                <p style="color:#64748b;font-size:12px">Réservation n°%d</p>
              </div>
            </body>
            </html>
            """.formatted(esc(n.userName()), intro, esc(n.facilityName()), esc(n.facilityLocation()),
                n.date().format(DATE_FMT), n.startTime().format(TIME_FMT), n.endTime().format(TIME_FMT),
                statusColor(n.status()), statusLabel(n.status()), notesHtml, n.bookingId());
    }

    static String statusLabel(Booking.Status status) {
        return switch (status) {
            case CONFIRMED -> "Confirmée";
            case PENDING -> "En attente";
            case CANCELLED -> "Annulée";
            case REJECTED -> "Refusée";
        };
    }

    private static String statusColor(Booking.Status status) {
        return switch (status) {
            case CONFIRMED -> "#16a34a";
            case PENDING -> "#d97706";
            case CANCELLED -> "#dc2626";
            case REJECTED -> "#7c3aed";
        };
    }

    /** Les textes saisis par les utilisateurs sont échappés avant d'être insérés dans le HTML. */
    private static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }

    // ── Envoi ────────────────────────────────────────────────────────────────

    private void send(JavaMailSender sender, String to, String subject, String html) {
        try {
            MimeMessage msg = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.send(msg);
            log.debug("E-mail envoyé à {} : {}", to, subject);
        } catch (MessagingException | MailException e) {
            log.warn("Échec de l'envoi de l'e-mail à {} : {}", to, e.getMessage());
        }
    }
}
