package ma.ensa.service;

import ma.ensa.entity.Booking.Status;
import ma.ensa.service.EmailService.BookingNotification;
import ma.ensa.service.EmailService.Type;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class EmailServiceTest {

    private static BookingNotification notification(Type type, Status status, String userName, String notes) {
        return new BookingNotification(type, 42L, 7L, userName, "etudiant@ensa.ma", "Amphi A", "Bloc B",
                LocalDate.of(2030, 1, 16), LocalTime.of(9, 0), LocalTime.of(11, 0), status, notes, true);
    }

    @Test
    void sujet_selonLeTypeEtLeStatut() {
        assertThat(EmailService.subject(notification(Type.CREATED, Status.CONFIRMED, "Sara", null)))
                .isEqualTo("Réservation n°42 confirmée | Amphi A");
        assertThat(EmailService.subject(notification(Type.CREATED, Status.PENDING, "Sara", null)))
                .contains("en attente de validation");
        assertThat(EmailService.subject(notification(Type.STATUS_CHANGED, Status.REJECTED, "Sara", null)))
                .contains("refusée");
        assertThat(EmailService.subject(notification(Type.CANCELLED, Status.CANCELLED, "Sara", null)))
                .contains("annulée");
    }

    @Test
    void html_enFrancais_avecLesTextesUtilisateurEchappes() {
        String html = EmailService.buildHtml(notification(Type.STATUS_CHANGED, Status.REJECTED,
                "<script>alert(1)</script>", "Salle <b>indisponible</b>"));

        assertThat(html)
                .contains("mercredi 16 janvier 2030")   // date en français
                .contains("09:00 – 11:00")
                .contains("Refusée")
                .contains("&lt;script&gt;")
                .doesNotContain("<script>")
                .doesNotContain("<b>indisponible</b>");
    }

    @Test
    void desactive_parDefaut_aucunEnvoi() {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        EmailService service = new EmailService(provider);   // app.mail.enabled vaut false

        service.onBookingEvent(notification(Type.CREATED, Status.CONFIRMED, "Sara", null));

        verifyNoInteractions(provider);
    }
}
