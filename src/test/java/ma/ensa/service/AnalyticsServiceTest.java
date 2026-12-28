package ma.ensa.service;

import ma.ensa.entity.Facility;
import ma.ensa.entity.FacilityClosure;
import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.FacilityClosureRepository;
import ma.ensa.repository.FacilityRepository;
import ma.ensa.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private FacilityRepository facilityRepository;
    @Mock private FacilityClosureRepository closureRepository;
    @Mock private UserRepository userRepository;

    @Test
    void occupancyDenominatorExcludesSundaysAndCampusClosures() {
        AnalyticsService service = new AnalyticsService(bookingRepository, facilityRepository,
                closureRepository, userRepository);
        Facility facility = Facility.builder().id(3L).name("Salle 3").location("Bloc A")
                .facilityType("room").capacity(20).isActive(true).build();
        LocalDate monday = LocalDate.of(2030, 1, 14);
        FacilityClosure campusClosure = FacilityClosure.builder()
                .startDate(monday).endDate(monday).reason("Fermeture campus").build();
        when(bookingRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(facilityRepository.findAll()).thenReturn(List.of(facility));
        when(closureRepository.findAllOverlapping(monday, monday)).thenReturn(List.of(campusClosure));
        when(userRepository.countByIsActiveTrue()).thenReturn(1L);

        Map<String, Object> summary = service.summary(monday, monday);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rooms = (List<Map<String, Object>>) summary.get("by_facility");

        assertThat(rooms).singleElement().satisfies(room -> {
            assertThat(room.get("available_minutes")).isEqualTo(0L);
            assertThat(room.get("occupancy_rate")).isEqualTo(0.0);
        });
        assertThat(summary.get("occupancy_rate")).isEqualTo(0.0);
    }

    @Test
    void pdfExportProducesPdfDocumentBytes() {
        AnalyticsService service = new AnalyticsService(bookingRepository, facilityRepository,
                closureRepository, userRepository);
        when(bookingRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(facilityRepository.findAll()).thenReturn(List.of());
        when(closureRepository.findAllOverlapping(any(), any())).thenReturn(List.of());
        when(userRepository.countByIsActiveTrue()).thenReturn(0L);

        byte[] pdf = service.pdf(LocalDate.of(2030, 1, 14), LocalDate.of(2030, 1, 14), null, null);

        assertThat(new String(pdf, java.nio.charset.StandardCharsets.ISO_8859_1)).startsWith("%PDF-");
        assertThat(pdf).hasSizeGreaterThan(100);
    }
}
