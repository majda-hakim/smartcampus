package ma.ensa.repository;

import ma.ensa.entity.Booking;
import ma.ensa.entity.Facility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Accès aux salles. Les filtres dynamiques (type, recherche, capacité)
 * passent par JpaSpecificationExecutor (voir FacilityService).
 */
@Repository
public interface FacilityRepository extends JpaRepository<Facility, Long>, JpaSpecificationExecutor<Facility> {

    // Recherche une salle uniquement lorsqu'elle est actuellement active.
    Optional<Facility> findByIdAndIsActiveTrue(Long id);

    @Query("""
        SELECT f FROM Facility f
        WHERE f.isActive = true
          AND f.facilityType = :facilityType
          AND f.capacity >= :capacity
          AND f.id <> :excludedId
        ORDER BY f.name
        """)
    List<Facility> findAlternativeFacilities(@Param("facilityType") String facilityType,
                                             @Param("capacity") int capacity,
                                             @Param("excludedId") Long excludedId);

    long countByIsActiveTrue();

    /**
     * Créneaux occupés d'une salle sur une période, utilisés pour calculer
     * les disponibilités. Projection en lecture seule sur l'entité Booking :
     * la gestion des réservations elle-même relève du module Réservations.
     */
    @Query("""
        SELECT b.id AS id, b.date AS date, b.startTime AS startTime,
               b.endTime AS endTime, b.status AS status
        FROM Booking b
        WHERE b.facility.id = :facilityId
          AND b.date BETWEEN :from AND :to
          AND b.status IN :statuses
        ORDER BY b.date, b.startTime
        """)
    List<BookedSlot> findBookedSlots(@Param("facilityId") Long facilityId,
                                     @Param("from") LocalDate from,
                                     @Param("to") LocalDate to,
                                     @Param("statuses") Collection<Booking.Status> statuses);

    /** Vue minimale d'une réservation pour la grille de disponibilités. */
    interface BookedSlot {
        Long getId();
        LocalDate getDate();
        LocalTime getStartTime();
        LocalTime getEndTime();
        Booking.Status getStatus();
    }
}
