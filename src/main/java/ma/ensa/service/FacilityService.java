package ma.ensa.service;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.ensa.dto.request.FacilityRequest;
import ma.ensa.dto.response.FacilityResponse;
import ma.ensa.entity.Facility;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class FacilityService {

    private final FacilityRepository facilityRepository;

    // ── Consultation, recherche et filtres ───────────────────────────────────
    /**
     * @param type            type exact (room, lab, ...) ou null
     * @param search          texte recherché dans le nom, la localisation, la description
     * @param minCapacity     capacité minimale incluse
     * @param maxCapacity     capacité maximale incluse
     * @param includeInactive inclure les salles désactivées (réservé aux admins)
     */
    @Transactional(readOnly = true)
    public List<FacilityResponse> getAll(String type, String search, Integer minCapacity,
                                         Integer maxCapacity, boolean includeInactive) {
        if (minCapacity != null && maxCapacity != null && minCapacity > maxCapacity) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La capacité minimale doit être inférieure ou égale à la capacité maximale");
        }

        Specification<Facility> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (!includeInactive) predicates.add(cb.isTrue(root.get("isActive")));

            if (StringUtils.hasText(type)) {
                predicates.add(cb.equal(root.get("facilityType"), type.trim().toLowerCase(Locale.ROOT)));
            }

            if (StringUtils.hasText(search)) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("location")), pattern, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern, '\\')
                ));
            }

            if (minCapacity != null) predicates.add(cb.greaterThanOrEqualTo(root.get("capacity"), minCapacity));
            if (maxCapacity != null) predicates.add(cb.lessThanOrEqualTo(root.get("capacity"), maxCapacity));

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return facilityRepository.findAll(spec, Sort.by("name").ascending()).stream()
                .map(FacilityResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public FacilityResponse getById(Long id, boolean includeInactive) {
        Facility facility = includeInactive
                ? facilityRepository.findById(id).orElseThrow(() -> notFound(id))
                : findActive(id);
        return FacilityResponse.from(facility);
    }

    // ── Administration ───────────────────────────────────────────────────────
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

    @Transactional
    public FacilityResponse activate(Long id) {
        Facility facility = facilityRepository.findById(id).orElseThrow(() -> notFound(id));
        facility.setActive(true);
        log.info("Salle réactivée : id={}", id);
        return FacilityResponse.from(facilityRepository.save(facility));
    }

    // ── Helpers ──────────────────────────────────────────────────────────────
    Facility findActive(Long id) {
        return facilityRepository.findByIdAndIsActiveTrue(id).orElseThrow(() -> notFound(id));
    }

    private static ResponseStatusException notFound(Long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Salle introuvable : " + id);
    }

    private static List<String> cleanAmenities(List<String> amenities) {
        if (amenities == null) return new ArrayList<>();
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String a : amenities) {
            if (StringUtils.hasText(a)) unique.add(a.trim());
        }
        return new ArrayList<>(unique);
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
