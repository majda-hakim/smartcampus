package ma.ensa.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// Entité JPA représentant une salle ou une infrastructure disponible sur le campus.
@Entity
@Table(name = "facilities")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Facility {

    // Identifiant technique généré automatiquement lors de l'insertion en base.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Nom affiché de la salle.
    @Column(nullable = false, length = 200)
    private String name;

    // Emplacement ou localisation physique de la salle.
    @Column(nullable = false, length = 200)
    private String location;

    // Nombre maximal de personnes pouvant occuper la salle.
    @Column(nullable = false)
    private int capacity;

    // Description détaillée des usages et caractéristiques de la salle.
    @Column(columnDefinition = "TEXT")
    private String description;

    // Collection des équipements associés à la salle dans une table dédiée.
    @ElementCollection
    @CollectionTable(name = "facility_amenities", joinColumns = @JoinColumn(name = "facility_id"))
    @Column(name = "amenity")
    @Builder.Default
    private List<String> amenities = new ArrayList<>();

    // Catégorie de la salle : room, lab, auditorium, study_room, sports, gym ou other.
    @Column(name = "facility_type", length = 50)
    private String facilityType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "academic_department_id")
    private AcademicDepartment academicDepartment;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "facility_academic_departments",
            joinColumns = @JoinColumn(name = "facility_id"),
            inverseJoinColumns = @JoinColumn(name = "department_id"))
    @Builder.Default
    private Set<AcademicDepartment> academicDepartments = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "academic_group_id")
    private AcademicGroup academicGroup;

    // URL optionnelle de l'image illustrant la salle.
    @Column(name = "image_url")
    private String imageUrl;

    // Indique si une réservation doit être approuvée par un administrateur.
    @Column(name = "requires_approval", nullable = false)
    private boolean requiresApproval = false;

    // Indique si la salle est actuellement disponible à la réservation.
    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;

    // Date de création initiale, conservée sans modification ultérieure.
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    // Date de la dernière modification de la salle.
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // Initialise les horodatages avant la première insertion en base.
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt  = LocalDateTime.now();
    }

    // Actualise la date de modification avant chaque mise à jour.
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
