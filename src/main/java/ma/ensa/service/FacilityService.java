package ma.ensa.service;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensa.dto.request.FacilityRequest;
import ma.ensa.dto.response.FacilityResponse;
import ma.ensa.entity.Facility;
import ma.ensa.entity.Booking;
import ma.ensa.repository.BookingRepository;
import ma.ensa.repository.FacilityClosureRepository;
import ma.ensa.repository.FacilityRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class FacilityService {

    // Repository utilisé pour toutes les opérations JPA sur les salles.
    private final FacilityRepository facilityRepository;
    private final BookingRepository bookingRepository;
    private final FacilityClosureRepository closureRepository;
    private final BookingService bookingService;

    private static final List<Booking.Status> BLOCKING_STATUSES =
            List.of(Booking.Status.CONFIRMED, Booking.Status.PENDING);

    // ── Consultation, recherche et filtres ───────────────────────────────────
    /**
     * Récupère les salles correspondant aux critères de recherche et de filtrage.
     * @param type            type exact (room, lab, ...) ou null
     * @param search          texte recherché dans le nom, la localisation, la description
     * @param minCapacity     capacité minimale incluse
     * @param maxCapacity     capacité maximale incluse
     * @param includeInactive inclure les salles désactivées (réservé aux admins)
     */
    @Transactional(readOnly = true)
    public List<FacilityResponse> getAll(String type, String search, Integer minCapacity,
                                         Integer maxCapacity, boolean includeInactive) {
        return getAll(type, search, minCapacity, maxCapacity, includeInactive, null);
    }

    @Transactional(readOnly = true)
    public List<FacilityResponse> getAll(String type, String search, Integer minCapacity,
                                         Integer maxCapacity, boolean includeInactive, String amenity) {
        // Refuse une plage de capacité incohérente avant toute requête en base.
        if (minCapacity != null && maxCapacity != null && minCapacity > maxCapacity) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La capacité minimale doit être inférieure ou égale à la capacité maximale");
        }

        // Construction dynamique des filtres JPA selon les paramètres réellement fournis.
        Specification<Facility> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            query.distinct(true);

            // Les visiteurs ne voient pas les salles désactivées.
            if (!includeInactive) predicates.add(cb.isTrue(root.get("isActive")));

            // Normalise le type pour retrouver uniquement les valeurs prises en charge.
            if (StringUtils.hasText(type)) {
                predicates.add(cb.equal(root.get("facilityType"), type.trim().toLowerCase(Locale.ROOT)));
            }

            // Recherche insensible à la casse dans le nom, la localisation et la description.
            if (StringUtils.hasText(search)) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("location")), pattern, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern, '\\')
                ));
            }

            // Applique les bornes de capacité lorsque celles-ci sont présentes.
            if (minCapacity != null) predicates.add(cb.greaterThanOrEqualTo(root.get("capacity"), minCapacity));
            if (maxCapacity != null) predicates.add(cb.lessThanOrEqualTo(root.get("capacity"), maxCapacity));
            if (StringUtils.hasText(amenity)) {
                predicates.add(cb.equal(cb.lower(root.join("amenities")), amenity.trim().toLowerCase(Locale.ROOT)));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        // Trie les résultats par nom croissant et convertit chaque entité en DTO.
        return facilityRepository.findAll(spec, Sort.by("name").ascending()).stream()
                .map(FacilityResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FacilityResponse> searchAvailable(String type, String search, Integer minCapacity,
                                                  Integer maxCapacity, String amenity, LocalDate date,
                                                  String startTime, String endTime, Integer attendees) {
        if (date == null || !StringUtils.hasText(startTime) || !StringUtils.hasText(endTime)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La date, l'heure de début et l'heure de fin sont nécessaires pour filtrer la disponibilité");
        }
        LocalTime start = parseSearchTime(startTime, "start_time");
        LocalTime end = parseSearchTime(endTime, "end_time");
        bookingService.validateSearchWindow(date, start, end);
        if (attendees != null && attendees < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le nombre de participants doit être positif");
        }
        int requiredCapacity = Math.max(minCapacity == null ? 1 : minCapacity, attendees == null ? 1 : attendees);
        return getAll(type, search, requiredCapacity, maxCapacity, false, amenity).stream()
                .filter(facility -> !closureRepository.isClosed(facility.getId(), date))
                .filter(facility -> bookingRepository.findConflicts(facility.getId(), date, start, end,
                        BLOCKING_STATUSES, null).isEmpty())
                .toList();
    }

    /**
     * Recherche une salle par son identifiant, avec ou sans accès aux salles désactivées.
     */
    @Transactional(readOnly = true)
    public FacilityResponse getById(Long id, boolean includeInactive) {
        Facility facility = includeInactive
                ? facilityRepository.findById(id).orElseThrow(() -> notFound(id))
                : findActive(id);
        return FacilityResponse.from(facility);
    }

    // ── Administration ───────────────────────────────────────────────────────
    // Crée une nouvelle salle active et normalise les champs textuels reçus.
    @Transactional
    public FacilityResponse create(FacilityRequest req) {
        Facility facility = Facility.builder()
                .name(req.getName().trim())
                .location(req.getLocation().trim())
                .capacity(req.getCapacity())
                .description(trimToNull(req.getDescription()))
                .amenities(cleanAmenities(req.getAmenities()))
                .facilityType(req.getFacilityType())
                .imageUrl(trimToNull(req.getImageUrl()))
                .requiresApproval(req.isRequiresApproval())
                .isActive(true)
                .build();

        facility = facilityRepository.save(facility);
        log.info("Salle créée : id={}, nom={}", facility.getId(), facility.getName());
        return FacilityResponse.from(facility);
    }

    /** Remplace toutes les informations modifiables de la salle (les salles désactivées incluses). */
    @Transactional
    public FacilityResponse update(Long id, FacilityRequest req) {
        Facility facility = facilityRepository.findById(id).orElseThrow(() -> notFound(id));

        // Remplace les champs modifiables tout en conservant les données techniques de l'entité.
        facility.setName(req.getName().trim());
        facility.setLocation(req.getLocation().trim());
        facility.setCapacity(req.getCapacity());
        facility.setDescription(trimToNull(req.getDescription()));
        facility.getAmenities().clear();
        facility.getAmenities().addAll(cleanAmenities(req.getAmenities()));
        facility.setFacilityType(req.getFacilityType());
        facility.setImageUrl(trimToNull(req.getImageUrl()));
        facility.setRequiresApproval(req.isRequiresApproval());

        return FacilityResponse.from(facilityRepository.save(facility));
    }

    /** Désactivation logique : la salle et son historique de réservations sont conservés. */
    @Transactional
    public FacilityResponse deactivate(Long id) {
        Facility facility = findActive(id);
        facility.setActive(false);
        log.info("Salle désactivée : id={}", id);
        return FacilityResponse.from(facilityRepository.save(facility));
    }

    // Réactive une salle existante, sans recréer son historique ni ses données.
    @Transactional
    public FacilityResponse activate(Long id) {
        Facility facility = facilityRepository.findById(id).orElseThrow(() -> notFound(id));
        facility.setActive(true);
        log.info("Salle réactivée : id={}", id);
        return FacilityResponse.from(facilityRepository.save(facility));
    }

    // ── Helpers ──────────────────────────────────────────────────────────────
    // Recherche uniquement les salles actuellement actives.
    Facility findActive(Long id) {
        return facilityRepository.findByIdAndIsActiveTrue(id).orElseThrow(() -> notFound(id));
    }

    // Construit une exception HTTP standardisée pour les identifiants introuvables.
    private static ResponseStatusException notFound(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Salle introuvable : " + id);
    }

    // Supprime les équipements vides et les doublons tout en conservant leur ordre.
    private static List<String> cleanAmenities(List<String> amenities) {
        if (amenities == null) return new ArrayList<>();
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String a : amenities) {
            if (StringUtils.hasText(a)) unique.add(a.trim());
        }
        return new ArrayList<>(unique);
    }

    // Neutralise les caractères spéciaux utilisés par les requêtes SQL LIKE.
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    // Transforme une chaîne vide ou composée d'espaces en valeur null.
    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static LocalTime parseSearchTime(String value, String parameter) {
        try {
            return LocalTime.parse(value.trim(), DateTimeFormatter.ofPattern("HH:mm"));
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Paramètre " + parameter + " invalide (format attendu HH:mm)");
        }
    }
}
