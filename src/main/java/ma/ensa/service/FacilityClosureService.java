package ma.ensa.service;

import lombok.RequiredArgsConstructor;
import ma.ensa.dto.request.FacilityClosureRequest;
import ma.ensa.dto.response.FacilityClosureResponse;
import ma.ensa.entity.Facility;
import ma.ensa.entity.FacilityClosure;
import ma.ensa.entity.User;
import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.FacilityClosureRepository;
import ma.ensa.repository.FacilityRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class FacilityClosureService {

    private static final List<ma.ensa.entity.Booking.Status> BLOCKING_STATUSES =
            List.of(ma.ensa.entity.Booking.Status.CONFIRMED, ma.ensa.entity.Booking.Status.PENDING);

    private final FacilityClosureRepository closureRepository;
    private final FacilityRepository facilityRepository;
    private final BookingRepository bookingRepository;

    @Transactional(readOnly = true)
    public List<FacilityClosureResponse> list(Long facilityId) {
        LocalDate from = LocalDate.now();
        LocalDate to = from.plusYears(1);
        List<FacilityClosure> closures = facilityId == null
                ? closureRepository.findAllOverlapping(from, to)
                : closureRepository.findOverlapping(facilityId, from, to);
        return closures.stream().map(FacilityClosureResponse::from).toList();
    }

    @Transactional
    public FacilityClosureResponse create(FacilityClosureRequest request, User actor) {
        LocalDate from = request.getStartDate();
        LocalDate to = request.getEndDate();
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 90) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La période de fermeture doit être valide et ne pas dépasser 90 jours");
        }

        Facility facility = request.getFacilityId() == null ? null
                : facilityRepository.findByIdAndIsActiveTrue(request.getFacilityId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Salle introuvable"));
        Long facilityId = facility == null ? null : facility.getId();
        if (bookingRepository.existsBlockingBookings(facilityId, from, to, BLOCKING_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Des réservations confirmées ou en attente existent sur cette période");
        }

        FacilityClosure closure = FacilityClosure.builder()
                .facility(facility)
                .startDate(from)
                .endDate(to)
                .reason(request.getReason().trim())
                .createdBy(actor)
                .build();
        return FacilityClosureResponse.from(closureRepository.save(closure));
    }

    @Transactional
    public void delete(Long id) {
        if (!closureRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Fermeture introuvable");
        }
        closureRepository.deleteById(id);
    }
}
