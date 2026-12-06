package ma.ensa.repository;

import jakarta.persistence.LockModeType;
import ma.ensa.entity.Booking;
import ma.ensa.entity.Facility;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Accès aux réservations.
 * Les statuts sont toujours passés en paramètre (enum) : le convertisseur
 * BookingStatusConverter se charge de leur forme en base.
 */
@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    // ── Lecture (user et facility chargés en une seule requête) ──────────────

    @EntityGraph(attributePaths = {"user", "facility"})
    Optional<Booking> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"user", "facility"})
    List<Booking> findByUser_IdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"user", "facility"})
    List<Booking> findAllByOrderByCreatedAtDesc();

    // ── Chevauchement ────────────────────────────────────────────────────────

    /**
     * Réservations de la salle qui chevauchent [startTime, endTime[ ce jour-là.
     * Deux créneaux se chevauchent si : début existant < fin demandée ET fin existante > début demandé
     * (un créneau 10:00-12:00 ne chevauche donc pas 12:00-14:00).
     *
     * @param statuses  statuts qui bloquent la salle (CONFIRMED, PENDING)
     * @param excludeId réservation à ignorer (celle qu'on modifie), ou null
     */
    @Query("""
        SELECT b FROM Booking b
        WHERE b.facility.id = :facilityId
          AND b.date = :date
          AND b.status IN :statuses
          AND b.startTime < :endTime
          AND b.endTime > :startTime
          AND (:excludeId IS NULL OR b.id <> :excludeId)
        """)
    List<Booking> findConflicts(@Param("facilityId") Long facilityId,
                                @Param("date") LocalDate date,
                                @Param("startTime") LocalTime startTime,
                                @Param("endTime") LocalTime endTime,
                                @Param("statuses") Collection<Booking.Status> statuses,
                                @Param("excludeId") Long excludeId);

    /**
     * Charge la salle en la verrouillant jusqu'à la fin de la transaction.
     * Deux demandes simultanées sur la même salle sont ainsi traitées l'une
     * après l'autre : la seconde voit la réservation de la première et le
     * contrôle de chevauchement la refuse.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM Facility f WHERE f.id = :id")
    Optional<Facility> findFacilityForUpdate(@Param("id") Long id);

    // ── Statistiques ─────────────────────────────────────────────────────────

    /** Nombre de réservations par statut, pour un utilisateur ou pour tous (userId null). */
    @Query("""
        SELECT b.status AS status, COUNT(b) AS total
        FROM Booking b
        WHERE (:userId IS NULL OR b.user.id = :userId)
        GROUP BY b.status
        """)
    List<StatusCount> countByStatus(@Param("userId") Long userId);

    /** Réservations à venir (à partir de today) ayant un des statuts donnés. */
    @Query("""
        SELECT COUNT(b) FROM Booking b
        WHERE (:userId IS NULL OR b.user.id = :userId)
          AND b.date >= :today
          AND b.status IN :statuses
        """)
    long countUpcoming(@Param("userId") Long userId,
                       @Param("today") LocalDate today,
                       @Param("statuses") Collection<Booking.Status> statuses);

    interface StatusCount {
        Booking.Status getStatus();
        Long getTotal();
    }
}
