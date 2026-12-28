package ma.ensa.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import ma.ensa.entity.Facility;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FacilityResponse {

    // Identifiant technique de la salle.
    private Long id;
    // Nom public de la salle.
    private String name;
    // Localisation physique de la salle.
    private String location;
    // Capacité maximale d'accueil.
    private int capacity;
    // Description détaillée de la salle.
    private String description;
    // Équipements et services disponibles.
    private List<String> amenities;
    // Catégorie fonctionnelle de la salle.
    private String facilityType;
    /** Compatibilité historique : premier département associé, trié par nom. */
    private String academicDepartment;
    private List<String> academicDepartments;
    private String academicGroup;
    // URL de l'image associée à la salle.
    private String imageUrl;
    // Indique si les réservations nécessitent une approbation administrative.
    private boolean requiresApproval;

    /** Champ nommé "active" pour que Jackson n'expose que "is_active". */
    @JsonProperty("is_active")
    private boolean active;

    // Horodatage de la création de la salle.
    private LocalDateTime createdAt;
    // Horodatage de la dernière modification de la salle.
    private LocalDateTime updatedAt;

    // Construit une réponse sûre à partir d'une entité, en gérant une liste d'équipements absente.
    public static FacilityResponse from(Facility f) {
        LinkedHashSet<String> departmentNames = new LinkedHashSet<>();
        if (f.getAcademicDepartment() != null) {
            departmentNames.add(f.getAcademicDepartment().getName());
        }
        if (f.getAcademicDepartments() != null) {
            f.getAcademicDepartments().stream()
                    .map(department -> department.getName())
                    .sorted()
                    .forEach(departmentNames::add);
        }
        List<String> sortedDepartments = departmentNames.stream().sorted().toList();
        return FacilityResponse.builder()
                .id(f.getId())
                .name(f.getName())
                .location(f.getLocation())
                .capacity(f.getCapacity())
                .description(f.getDescription())
                .amenities(f.getAmenities() != null ? new ArrayList<>(f.getAmenities()) : new ArrayList<>())
                .facilityType(f.getFacilityType())
                .academicDepartment(sortedDepartments.isEmpty() ? null : sortedDepartments.get(0))
                .academicDepartments(sortedDepartments)
                .academicGroup(f.getAcademicGroup() == null ? null : f.getAcademicGroup().getGroupCode())
                .imageUrl(f.getImageUrl())
                .requiresApproval(f.isRequiresApproval())
                .active(f.isActive())
                .createdAt(f.getCreatedAt())
                .updatedAt(f.getUpdatedAt())
                .build();
    }
}
