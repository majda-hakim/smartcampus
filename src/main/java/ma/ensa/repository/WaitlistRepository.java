package ma.ensa.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import ma.ensa.entity.WaitlistEntry;
import ma.ensa.entity.WaitlistEntry.Status;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WaitlistRepository extends JpaRepository<WaitlistEntry, Long> {

    @EntityGraph(attributePaths = {"user", "facility"})
    List<WaitlistEntry> findByUser_IdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"user", "facility"})
    List<WaitlistEntry> findByStatusAndDateGreaterThanEqualOrderByFacility_IdAscDateAscStartTimeAsc(
            Status status, LocalDate date);

    @EntityGraph(attributePaths = {"user", "facility"})
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM WaitlistEntry w WHERE w.id = :id")
    Optional<WaitlistEntry> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"user", "facility"})
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM WaitlistEntry w WHERE w.status = :status AND w.offerExpiresAt <= :now")
    List<WaitlistEntry> findExpiredOffersForUpdate(@Param("status") Status status,
                                                   @Param("now") Instant now);

    boolean existsByUser_IdAndFacility_IdAndDateAndStartTimeAndEndTimeAndStatusIn(
            Long userId, Long facilityId, LocalDate date, LocalTime startTime, LocalTime endTime,
            Collection<Status> statuses);

    long countByUser_IdAndStatusAndOfferExpiresAtAfter(Long userId, Status status, Instant now);

    @Query("""
        SELECT COUNT(w) > 0 FROM WaitlistEntry w
        WHERE w.facility.id = :facilityId
          AND w.date = :date
          AND w.status = :status
          AND w.offerExpiresAt > :now
          AND w.startTime < :endTime
          AND w.endTime > :startTime
        """)
    boolean existsActiveOfferConflict(@Param("facilityId") Long facilityId,
                                      @Param("date") LocalDate date,
                                      @Param("startTime") LocalTime startTime,
                                      @Param("endTime") LocalTime endTime,
                                      @Param("status") Status status,
                                      @Param("now") Instant now);

    @EntityGraph(attributePaths = {"user", "facility"})
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<WaitlistEntry> findByFacility_IdAndDateAndStartTimeAndEndTimeAndStatus(
            Long facilityId, LocalDate date, LocalTime startTime, LocalTime endTime, Status status);
}
